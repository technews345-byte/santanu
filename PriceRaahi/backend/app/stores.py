"""Store registry and product-link parsing (mirrors the Android ProductLinkParser)."""
import re
from dataclasses import dataclass
from urllib.parse import parse_qs, urlparse


@dataclass(frozen=True)
class StoreInfo:
    id: str
    name: str
    domain: str
    domains: tuple[str, ...]
    priority: int


STORES: tuple[StoreInfo, ...] = (
    StoreInfo("amazon", "Amazon India", "amazon.in", ("amazon.in", "amzn.in", "amzn.to", "a.co"), 1),
    StoreInfo("flipkart", "Flipkart", "flipkart.com", ("flipkart.com", "fkrt.it", "fkrt.co"), 1),
    StoreInfo("myntra", "Myntra", "myntra.com", ("myntra.com", "myntr.it"), 1),
    StoreInfo("meesho", "Meesho", "meesho.com", ("meesho.com", "msho.in"), 1),
    StoreInfo("ajio", "AJIO", "ajio.com", ("ajio.com", "ajiio.in"), 2),
    StoreInfo("tatacliq", "Tata CLiQ", "tatacliq.com", ("tatacliq.com",), 2),
    StoreInfo("nykaa", "Nykaa", "nykaa.com", ("nykaa.com", "nykaafashion.com"), 2),
    StoreInfo("croma", "Croma", "croma.com", ("croma.com",), 2),
    StoreInfo("reliancedigital", "Reliance Digital", "reliancedigital.in", ("reliancedigital.in",), 2),
    StoreInfo("vijaysales", "Vijay Sales", "vijaysales.com", ("vijaysales.com",), 2),
)
BY_ID = {s.id: s for s in STORES}
SHORT_HOSTS = {"amzn.in", "amzn.to", "a.co", "fkrt.it", "fkrt.co", "myntr.it", "msho.in", "ajiio.in"}
URL_RX = re.compile(r"https?://[^\s<>\"']+", re.I)


@dataclass(frozen=True)
class LinkInfo:
    store_id: str | None
    original_url: str
    canonical_url: str
    external_id: str | None
    needs_resolution: bool


def store_for_host(host: str | None) -> StoreInfo | None:
    h = (host or "").lower().rstrip(".")
    for s in STORES:
        if any(h == d or h.endswith("." + d) for d in s.domains):
            return s
    return None


def extract_url(text: str) -> str | None:
    m = URL_RX.search(text or "")
    return m.group(0).rstrip(".,)]!?;") if m else None


_ID_RULES: dict[str, list[re.Pattern]] = {
    "amazon": [re.compile(r"/(?:dp|gp/product|gp/aw/d|product|o/ASIN)/([A-Z0-9]{10})(?:[/?]|$)", re.I)],
    "myntra": [re.compile(r"/(\d{5,})(?:/buy)?/?$")],
    "meesho": [re.compile(r"/p/([a-z0-9]+)/?$", re.I)],
    "ajio": [re.compile(r"/p/([a-z0-9_]+)/?$", re.I)],
    "tatacliq": [re.compile(r"/p-(mp\d+)", re.I)],
    "nykaa": [re.compile(r"/p/(\d+)")],
    "croma": [re.compile(r"/p/(\d+)")],
    "reliancedigital": [re.compile(r"/p/(\d+)"), re.compile(r"-(\d{6,})/?$")],
    "vijaysales": [re.compile(r"/p/(\d+)"), re.compile(r"/(\d{4,})/?$")],
}


def parse_link(text: str) -> LinkInfo | None:
    raw = extract_url(text)
    if not raw:
        return None
    u = urlparse(raw)
    host = (u.hostname or "").lower()
    bare = host.removeprefix("www.").removeprefix("m.")
    store = store_for_host(bare)
    if store is None:
        return LinkInfo(None, raw, raw, None, False)
    if bare in SHORT_HOSTS or (store.id == "flipkart" and bare.startswith("dl.") and u.path.startswith("/s/")):
        return LinkInfo(store.id, raw, raw, None, True)
    query = {k: v[0] for k, v in parse_qs(u.query).items()}
    ext: str | None = None
    if store.id == "flipkart":
        pid = query.get("pid")
        if pid and re.fullmatch(r"[A-Za-z0-9]{8,20}", pid):
            ext = pid.upper()
        else:
            m = re.search(r"/p/(itm[a-z0-9]+)", u.path, re.I)
            ext = m.group(1).lower() if m else None
    else:
        for rx in _ID_RULES.get(store.id, []):
            m = rx.search(u.path)
            if m:
                ext = m.group(1)
                break
        if ext and store.id in ("amazon", "tatacliq"):
            ext = ext.upper()
        elif ext and store.id in ("meesho", "ajio"):
            ext = ext.lower()
    if store.id == "amazon" and ext:
        canonical = f"https://www.amazon.in/dp/{ext}"
    elif store.id == "myntra" and ext:
        canonical = f"https://www.myntra.com/{ext}"
    elif store.id == "flipkart" and query.get("pid"):
        canonical = f"https://www.flipkart.com{u.path}?pid={query['pid']}"
    else:
        canonical = f"https://{host}{u.path}"
    return LinkInfo(store.id, raw, canonical, ext, False)
