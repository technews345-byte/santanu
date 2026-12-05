"""Exact-product matching for cross-store comparison. Two listings match only when brand, model
tokens and every variant attribute present on both sides (storage, RAM, colour, size) agree.
When in doubt, they do not match: showing a different variant's price would mislead."""
import re
from dataclasses import dataclass

COLOURS = {"black", "white", "blue", "red", "green", "yellow", "pink", "purple", "grey", "gray", "silver", "gold", "orange",
           "brown", "beige", "navy", "maroon", "violet", "cream", "teal", "lavender", "mint", "titanium", "graphite", "midnight", "starlight"}
STOPWORDS = {"with", "and", "for", "the", "new", "pack", "of", "in", "by", "edition"}
SIZE_RX = re.compile(r"\b(xxs|xs|s|m|l|xl|xxl|xxxl|\d{2}(?:\s?(?:inch|in|cm))|uk\s?\d{1,2}|size\s?\d{1,2})\b", re.I)
MEM_RX = re.compile(r"(\d+)\s?(gb|tb)\b(?:\s?(ram|rom|storage))?", re.I)


def _norm(s: str | None) -> str:
    return re.sub(r"\s+", " ", re.sub(r"[^a-z0-9 ]", " ", (s or "").lower())).strip()


@dataclass
class Signature:
    brand: str
    model_tokens: set[str]
    memory: set[str]
    colours: set[str]
    sizes: set[str]


def signature(title: str, brand: str | None = None, model: str | None = None) -> Signature:
    t = _norm(title)
    b = _norm(brand) or (t.split(" ")[0] if t else "")
    tokens = set(_norm(f"{model or ''} {title}").split())
    model_tokens = {w for w in tokens if any(c.isdigit() for c in w) and any(c.isalpha() for c in w)
                    and not MEM_RX.fullmatch(w) and w not in STOPWORDS and len(w) >= 2}
    memory = {f"{m.group(1)}{m.group(2).lower()}" for m in MEM_RX.finditer(title or "")}
    colours = {w for w in t.split() if w in COLOURS}
    sizes = {m.group(1).lower().replace(" ", "") for m in SIZE_RX.finditer(title or "")}
    return Signature(b, model_tokens, memory, colours, sizes)


def is_same_product(a: Signature, b: Signature) -> tuple[bool, str]:
    if not a.brand or a.brand != b.brand:
        return False, "different brand"
    if not a.model_tokens or not b.model_tokens:
        return False, "model number not identifiable"
    if not (a.model_tokens <= b.model_tokens or b.model_tokens <= a.model_tokens):
        return False, "different model"
    for name, x, y in (("storage/RAM", a.memory, b.memory), ("colour", a.colours, b.colours), ("size", a.sizes, b.sizes)):
        if x and y and x != y:
            return False, f"different {name}"
        if bool(x) != bool(y) and name == "storage/RAM":
            return False, "storage/RAM not stated on both listings"
    parts = [f"brand {a.brand}", "model " + " ".join(sorted(a.model_tokens & b.model_tokens or a.model_tokens))]
    if a.memory:
        parts.append("/".join(sorted(a.memory)))
    if a.colours and b.colours:
        parts.append("/".join(sorted(a.colours)))
    return True, ", ".join(parts)


def search_query(title: str, brand: str | None, model: str | None) -> str:
    sig = signature(title, brand, model)
    core = " ".join(sorted(sig.model_tokens))
    q = " ".join(x for x in [brand or sig.brand, model or core, " ".join(sorted(sig.memory))] if x)
    return q.strip() or title[:80]
