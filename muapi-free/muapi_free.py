#!/usr/bin/env python3
"""Free-only MuAPI client.

Every job is priced by MuAPI's own estimate-cost endpoint with the exact
inputs it will be sent with. Anything that is not priced at exactly $0, or
that MuAPI cannot price, is refused before it is submitted.

Standard library only. The key is read from MUAPI_API_KEY and sent in the
x-api-key header.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE_URL = os.environ.get("MUAPI_BASE_URL", "https://api.muapi.ai")

# Checked against MuAPI's estimate-cost on 2026-12-03 across the 630 models in
# Open Generative AI's catalogue. Prices change: `run` always re-checks live.
KNOWN_FREE = {
    "add-image-watermark": "Put a watermark image on an image "
    "(image_url, watermark_image_url, position, opacity, scale)",
    "gemini-omni-character": "Gemini Omni Character (priced $0 without inputs; re-checked live)",
    "suno-voice-clone": "Suno Voice Cloning (priced $0 without inputs; re-checked live)",
}


class NotFree(Exception):
    """The job would cost money, or its price could not be confirmed."""


def _key() -> str:
    key = os.environ.get("MUAPI_API_KEY")
    if not key:
        sys.exit("Set MUAPI_API_KEY to your MuAPI key.")
    return key


def http(method: str, path: str, body: dict | None = None, timeout: int = 60):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(
        BASE_URL + path,
        data=data,
        method=method,
        headers={"Content-Type": "application/json", "x-api-key": _key()},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as err:
        raw = err.read()
        try:
            return err.code, json.loads(raw)
        except ValueError:
            return err.code, {"raw": raw.decode(errors="replace")[:300]}


def estimate(endpoint: str, inputs: dict) -> float:
    """Return MuAPI's price in USD for these exact inputs, or raise NotFree."""
    status, data = http(
        "POST", f"/api/v1/models/{urllib.parse.quote(endpoint)}/estimate-cost", inputs
    )
    cost = data.get("cost") if isinstance(data, dict) else None
    if status != 200 or isinstance(cost, bool) or not isinstance(cost, (int, float)):
        raise NotFree(f"MuAPI could not price {endpoint} (HTTP {status}): {json.dumps(data)[:200]}")
    return float(cost)


def ensure_free(endpoint: str, inputs: dict) -> None:
    cost = estimate(endpoint, inputs)
    if cost != 0:
        raise NotFree(f"{endpoint} costs ${cost:g} for these inputs. Only $0 jobs are allowed.")


def submit(endpoint: str, inputs: dict) -> dict:
    ensure_free(endpoint, inputs)
    status, data = http("POST", f"/api/v1/{urllib.parse.quote(endpoint)}", inputs)
    if status != 200 or not isinstance(data, dict):
        raise RuntimeError(f"Submit failed (HTTP {status}): {json.dumps(data)[:300]}")
    charged = (data.get("cost") or {}).get("amount_usd") if isinstance(data.get("cost"), dict) else None
    if charged:
        print(f"WARNING: MuAPI reports a charge of ${charged:g} for this job.", file=sys.stderr)
    return data


def wait(request_id: str, interval: float = 3, max_wait: float = 900) -> dict:
    deadline = time.monotonic() + max_wait
    while time.monotonic() < deadline:
        status, data = http("GET", f"/api/v1/predictions/{request_id}/result")
        state = (data or {}).get("status") if isinstance(data, dict) else None
        if state in ("completed", "succeeded", "success"):
            return data
        if state in ("failed", "error", "cancelled") or status in (401, 403, 404):
            raise RuntimeError(f"Job {request_id} ended: {json.dumps(data)[:300]}")
        time.sleep(interval)
    raise TimeoutError(f"Job {request_id} still running after {max_wait:.0f}s")


def download(urls: list[str], out_dir: Path) -> list[Path]:
    out_dir.mkdir(parents=True, exist_ok=True)
    saved = []
    for url in urls:
        name = Path(urllib.parse.urlparse(url).path).name or "output"
        dest = out_dir / name
        try:
            with urllib.request.urlopen(url, timeout=120) as resp:
                dest.write_bytes(resp.read())
        except (urllib.error.URLError, OSError) as err:
            print(f"Could not download {url}: {err}. Open the link instead.", file=sys.stderr)
            continue
        saved.append(dest)
    return saved


def parse_inputs(pairs: list[str]) -> dict:
    inputs = {}
    for pair in pairs:
        if "=" not in pair:
            raise SystemExit(f"Inputs are key=value, got: {pair}")
        key, value = pair.split("=", 1)
        try:
            inputs[key] = json.loads(value)
        except ValueError:
            inputs[key] = value
    return inputs


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Run MuAPI jobs only when they cost $0.")
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("free", help="list the models found free on 2026-12-03")
    sub.add_parser("balance", help="show the account balance")
    for name, text in (("price", "show the live price of a job"), ("run", "run a job if it is free")):
        p = sub.add_parser(name, help=text)
        p.add_argument("endpoint")
        p.add_argument("inputs", nargs="*", help="key=value; values are parsed as JSON when they can be")
        if name == "run":
            p.add_argument("--out", default="outputs", help="folder for downloaded results")
            p.add_argument("--no-download", action="store_true")
    args = ap.parse_args(argv)

    if args.cmd == "free":
        for endpoint, text in KNOWN_FREE.items():
            print(f"{endpoint:24} {text}")
        return 0
    if args.cmd == "balance":
        status, data = http("GET", "/api/v1/account/balance")
        print(f"${data.get('balance')} {data.get('currency', '')}" if status == 200 else data)
        return 0 if status == 200 else 1

    inputs = parse_inputs(args.inputs)
    try:
        if args.cmd == "price":
            print(f"${estimate(args.endpoint, inputs):g}")
            return 0
        job = submit(args.endpoint, inputs)
    except NotFree as err:
        print(f"Refused: {err}", file=sys.stderr)
        return 2
    request_id = job.get("request_id") or job.get("id")
    print(f"Submitted {args.endpoint}: {request_id} ($0)")
    result = wait(request_id) if request_id and not job.get("outputs") else job
    outputs = result.get("outputs") or []
    for url in outputs:
        print(url)
    if outputs and not args.no_download:
        for path in download(outputs, Path(args.out)):
            print(f"saved {path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
