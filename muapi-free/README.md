# muapi-free

A small command-line client for [MuAPI](https://muapi.ai) that only runs **free** jobs.

Before every job it asks MuAPI's `estimate-cost` endpoint for the price of those exact inputs. The job is sent only if the price is exactly $0. A paid model, or one MuAPI can't price, is refused and nothing is submitted. Python 3.10+, standard library only.

## What is free (checked 2026-12-03)

All 630 models in [Open Generative AI](https://github.com/Anil-matcha/Open-Generative-AI)'s catalogue were priced. Only three came back at $0:

| Model | What it does |
|---|---|
| `add-image-watermark` | Puts a watermark image on an image. Tested: runs with a $0 balance. |
| `gemini-omni-character` | Gemini Omni Character. $0 without inputs; the live check decides. |
| `suno-voice-clone` | Suno voice cloning. $0 without inputs; the live check decides. |

**No text-to-video, image-to-video or text-to-image model is free.** The cheapest video models were Wan 2.2 Fast (`wan2.2-5b-fast-t2v`, about $0.02 per clip) and Hunyuan Fast (about $0.05). This tool will refuse them. Prices change, so `run` always re-checks live.

## Use

```bash
export MUAPI_API_KEY=your-key            # from your MuAPI dashboard
python3 muapi_free.py free               # list the models found free
python3 muapi_free.py balance            # account balance
python3 muapi_free.py price wan2.2-5b-fast-t2v prompt="a boat" resolution=480p   # price only
python3 muapi_free.py run add-image-watermark \
  image_url=https://example.com/photo.jpg \
  watermark_image_url=https://example.com/logo.png \
  position=bottom-right opacity=0.7 scale=0.2 --out outputs
```

Inputs are `key=value`. Values that parse as JSON (`0.7`, `true`, `[...]`) are sent as JSON; anything else is sent as text. Results are saved to `--out` (default `outputs/`, ignored by git).

Exit codes: `0` done, `2` refused because it isn't free, `1` any other error.

## Second safety net

Keep the MuAPI balance at $0. Then even if MuAPI's price estimate were wrong, a paid job would fail with `INSUFFICIENT_CREDITS` instead of charging you.

## Tests

```bash
python3 -m unittest tests/test_guard.py
```
