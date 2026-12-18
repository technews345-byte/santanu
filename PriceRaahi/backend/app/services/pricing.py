"""Product identification, authorised price fetching, recording and comparison."""
import asyncio
import logging
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from decimal import Decimal
from urllib.parse import urlparse

import httpx
from sqlalchemy import or_, select
from sqlalchemy.orm import Session

from ..config import get_settings
from ..models import PriceRecord, Product, StoreProduct, TrackedProduct, User
from ..providers.base import ProductIdentity, ProductSnapshot, ProviderError, ProviderUnavailable, StoreProvider
from ..providers.http import make_client
from ..providers.registry import ProviderRegistry
from ..stores import BY_ID, LinkInfo, parse_link, store_for_host
from . import health
from .alerts import process_new_record
from .cache import Cache
from .matching import is_same_product, search_query, signature

log = logging.getLogger("priceraahi.pricing")


class TrackError(Exception):
    pass


@dataclass
class Identified:
    link: LinkInfo
    provider: StoreProvider | None
    identity: ProductIdentity | None
    reason: str | None


def _f(v: Decimal | None) -> float | None:
    return None if v is None else float(v)


def _aware(dt: datetime | None) -> datetime | None:
    if dt is None:
        return None
    return dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)


def visible_records_filter(user_id: int):
    """API-verified prices are shared; prices a user entered or confirmed stay private to that user."""
    return or_(PriceRecord.verification == "api_verified", PriceRecord.recorded_by_user_id == user_id)


def price_payload(sp_id: int, status: str, rec: PriceRecord | None = None, *, reason: str | None = None) -> dict:
    out = {"store_product_id": sp_id, "status": status, "reason": reason, "currency": "INR", "availability": "unknown"}
    if rec is not None:
        price, mrp = rec.selling_price, rec.mrp
        out.update({
            "selling_price": _f(price), "mrp": _f(mrp), "availability": rec.availability, "delivery_charge": _f(rec.delivery_charge),
            "source": rec.source, "verification": rec.verification,
            "fetched_at": (_aware(rec.source_timestamp) or _aware(rec.recorded_at)).isoformat(),
        })
        if price is not None and mrp is not None and mrp > 0 and mrp >= price:
            out["discount_amount"] = float(mrp - price)
            out["discount_percent"] = round(float((mrp - price) / mrp * 100), 2)
    return out


class PricingService:
    def __init__(self, registry: ProviderRegistry, cache: Cache, transport: httpx.AsyncBaseTransport | None = None):
        self.registry = registry
        self.cache = cache
        self.transport = transport
        self.s = get_settings()

    # ---- identification ----------------------------------------------------------------

    async def resolve_short_link(self, url: str) -> str:
        """Follows a store's own short-link redirect (amzn.in, fkrt.it, ...) to the product URL."""
        async with make_client(self.transport) as client:
            try:
                r = await client.get(url, follow_redirects=True)
            except httpx.HTTPError as e:
                raise TrackError(f"Could not open the short link: {e}")
        final = str(r.url)
        if store_for_host(urlparse(final).hostname or "") is None:
            raise TrackError("The short link did not lead to a supported store.")
        return final

    async def identify(self, url: str) -> Identified:
        link = parse_link(url)
        if link is None:
            raise TrackError("No product link found.")
        if link.store_id is None:
            return Identified(link, None, None, "This store is not supported yet.")
        if link.needs_resolution:
            link = parse_link(await self.resolve_short_link(link.original_url)) or link
        provider = self.registry.get(link.store_id)
        identity = provider.identify_product(link)
        reason = None
        if not link.external_id:
            reason = "This link is not a product page. Open the product itself and share its link."
        elif identity is None and provider.is_configured():
            reason = "This link format can't be looked up through the store's API. Share the link from the product page."
        elif not provider.is_configured():
            reason = provider.unavailable_reason()
        return Identified(link, provider, identity, reason)

    # ---- tracking ------------------------------------------------------------------------

    async def track(self, db: Session, user: User, url: str, title: str | None = None) -> StoreProduct:
        ident = await self.identify(url)
        link = ident.link
        if link.store_id is None:
            raise TrackError(ident.reason or "Unsupported store.")
        sp = None
        if link.external_id:
            sp = db.scalar(select(StoreProduct).where(StoreProduct.store_id == link.store_id, StoreProduct.external_product_id == link.external_id))
        if sp is None:
            sp = db.scalar(select(StoreProduct).where(StoreProduct.store_id == link.store_id, StoreProduct.product_url == link.canonical_url))
        if sp is None:
            snapshot: ProductSnapshot | None = None
            if ident.identity and ident.provider and ident.provider.is_configured():
                try:
                    snapshot = await self._fetch_with_retries(ident.provider, ident.identity)
                except (ProviderError, ProviderUnavailable) as e:
                    log.info("details fetch failed for %s: %s", link.canonical_url, e)
            d = snapshot.details if snapshot else None
            product = Product(
                title=(d.title if d else None) or (title or "").strip()[:500] or f"{BY_ID[link.store_id].name} product {link.external_id or ''}".strip(),
                brand=d.brand if d else None, model=d.model if d else None, image_url=d.image_url if d else None, category=d.category if d else None)
            db.add(product)
            db.flush()
            sp = StoreProduct(product_id=product.id, store_id=link.store_id, external_product_id=link.external_id,
                              product_url=(d.product_url if d and d.product_url else link.canonical_url))
            db.add(sp)
            db.flush()
            if snapshot:
                self._record(db, sp, snapshot.quote, force=True)
                self.cache.set(f"quote:{sp.id}", {"fetched_at": snapshot.quote.fetched_at.isoformat()}, self.s.price_cache_seconds)
        if not db.scalar(select(TrackedProduct).where(TrackedProduct.user_id == user.id, TrackedProduct.store_product_id == sp.id)):
            db.add(TrackedProduct(user_id=user.id, store_product_id=sp.id))
        db.commit()
        return sp

    # ---- prices --------------------------------------------------------------------------

    async def _fetch_with_retries(self, provider: StoreProvider, identity: ProductIdentity) -> ProductSnapshot:
        last: Exception | None = None
        for attempt in range(1 + self.s.http_retries):
            try:
                snap = await provider.fetch(identity)
                health.record(provider.store_id, True)
                return snap
            except ProviderUnavailable:
                raise
            except ProviderError as e:
                last = e
                health.record(provider.store_id, False, str(e))
                if not e.retryable:
                    break
                await asyncio.sleep(0.5 * (2 ** attempt))
        raise last or ProviderError("Unknown provider failure")

    def latest_record(self, db: Session, sp_id: int, user_id: int | None = None) -> PriceRecord | None:
        q = select(PriceRecord).where(PriceRecord.store_product_id == sp_id)
        q = q.where(visible_records_filter(user_id)) if user_id is not None else q.where(PriceRecord.verification == "api_verified")
        return db.scalar(q.order_by(PriceRecord.recorded_at.desc(), PriceRecord.id.desc()).limit(1))

    async def get_price(self, db: Session, sp: StoreProduct, user_id: int | None, force: bool = False) -> dict:
        provider = self.registry.get(sp.store_id)
        latest = self.latest_record(db, sp.id, user_id)
        if not provider.is_configured() or not sp.external_product_id:
            reason = provider.unavailable_reason() or "This product has no store product id for the API."
            if latest is not None:
                return price_payload(sp.id, "cached", latest, reason=reason)
            return price_payload(sp.id, "unavailable", reason=reason)
        cached = self.cache.get(f"quote:{sp.id}")
        api_latest = self.latest_record(db, sp.id, None)
        if cached and not force and api_latest is not None:
            return price_payload(sp.id, "cached", api_latest, reason="Checked recently; showing that verified price with its time.")
        identity = ProductIdentity(sp.store_id, sp.external_product_id, sp.product_url)
        try:
            snap = await self._fetch_with_retries(provider, identity)
        except (ProviderError, ProviderUnavailable) as e:
            if api_latest is not None:
                return price_payload(sp.id, "cached", api_latest, reason=f"Live check failed ({e}). Showing the last verified price.")
            return price_payload(sp.id, "unavailable", reason=f"Live check failed: {e}")
        rec = self._record(db, sp, snap.quote)
        self._refresh_details(sp, snap)
        db.commit()
        self.cache.set(f"quote:{sp.id}", {"fetched_at": snap.quote.fetched_at.isoformat()}, self.s.price_cache_seconds)
        shown = rec or self.latest_record(db, sp.id, None)
        payload = price_payload(sp.id, "live", shown)
        payload["fetched_at"] = snap.quote.fetched_at.isoformat()
        if snap.quote.selling_price is None and snap.quote.availability != "out_of_stock":
            payload.update(status="unavailable", reason="The store API returned no current offer price for this product.")
        return payload

    def _refresh_details(self, sp: StoreProduct, snap: ProductSnapshot) -> None:
        d, p = snap.details, sp.product
        if d.title and (p.title.endswith(sp.external_product_id or "~") or p.title.startswith(BY_ID[sp.store_id].name + " product")):
            p.title = d.title
        p.brand = p.brand or d.brand
        p.model = p.model or d.model
        p.image_url = d.image_url or p.image_url
        p.category = p.category or d.category

    def _record(self, db: Session, sp: StoreProduct, quote, force: bool = False) -> PriceRecord | None:
        """Stores an API observation when it differs from the last one, or periodically when unchanged."""
        prev = self.latest_record(db, sp.id, None)
        if not force and prev is not None:
            same = prev.selling_price == quote.selling_price and prev.mrp == quote.mrp and prev.availability == quote.availability
            fresh = _aware(prev.recorded_at) > datetime.now(timezone.utc) - timedelta(hours=self.s.record_unchanged_every_hours)
            if same and fresh:
                return None
        prev_lowest = db.scalar(select(PriceRecord.selling_price).where(PriceRecord.store_product_id == sp.id, PriceRecord.verification == "api_verified",
                                                                        PriceRecord.selling_price.is_not(None)).order_by(PriceRecord.selling_price).limit(1))
        rec = PriceRecord(store_product_id=sp.id, selling_price=quote.selling_price, mrp=quote.mrp, availability=quote.availability,
                          delivery_charge=quote.delivery_charge, source=quote.source, verification="api_verified",
                          source_timestamp=quote.source_timestamp or quote.fetched_at)
        db.add(rec)
        db.flush()
        process_new_record(db, sp, prev, rec, prev_lowest)
        return rec

    def add_observation(self, db: Session, sp: StoreProduct, user: User, price: Decimal, mrp: Decimal | None, availability: str,
                        source: str, observed_at: datetime | None) -> PriceRecord:
        prev = self.latest_record(db, sp.id, user.id)
        prev_lowest = db.scalar(select(PriceRecord.selling_price).where(PriceRecord.store_product_id == sp.id, visible_records_filter(user.id),
                                                                        PriceRecord.selling_price.is_not(None)).order_by(PriceRecord.selling_price).limit(1))
        rec = PriceRecord(store_product_id=sp.id, selling_price=price, mrp=mrp, availability=availability, source=source,
                          verification="user_confirmed" if source == "screen" else "user_entered", recorded_by_user_id=user.id,
                          source_timestamp=observed_at or datetime.now(timezone.utc))
        db.add(rec)
        db.flush()
        process_new_record(db, sp, prev, rec, prev_lowest, only_user_id=user.id)
        db.commit()
        return rec

    # ---- comparison ----------------------------------------------------------------------

    async def compare(self, db: Session, sp: StoreProduct) -> dict:
        base = sp.product
        base_sig = signature(base.title, base.brand, base.model)
        query = search_query(base.title, base.brand, base.model)
        offers, gaps = [], []
        for provider in self.registry.all():
            if provider.store_id == sp.store_id:
                continue
            name = BY_ID[provider.store_id].name
            if not provider.is_configured():
                gaps.append({"store_id": provider.store_id, "store_name": name, "reason": provider.unavailable_reason()})
                continue
            try:
                results = await provider.search(query)
                health.record(provider.store_id, True)
            except (ProviderError, ProviderUnavailable) as e:
                health.record(provider.store_id, False, str(e))
                gaps.append({"store_id": provider.store_id, "store_name": name, "reason": f"Search failed: {e}"})
                continue
            matched = []
            for r in results:
                ok, why = is_same_product(base_sig, signature(r.details.title, r.details.brand, r.details.model))
                if ok and r.quote.selling_price is not None:
                    matched.append((r, why))
            if not matched:
                gaps.append({"store_id": provider.store_id, "store_name": name, "reason": "No listing with the same model and variant was found."})
                continue
            r, why = min(matched, key=lambda m: m[0].quote.selling_price)
            offers.append({"store_id": provider.store_id, "store_name": name, "title": r.details.title,
                           "product_url": r.details.product_url or r.identity.canonical_url, "selling_price": _f(r.quote.selling_price),
                           "mrp": _f(r.quote.mrp), "availability": r.quote.availability, "delivery_charge": _f(r.quote.delivery_charge),
                           "fetched_at": r.quote.fetched_at.isoformat(), "source": r.quote.source, "match_reason": why})
        offers.sort(key=lambda o: (o["selling_price"] or 0) + (o["delivery_charge"] or 0))
        return {"product_id": sp.id, "offers": offers, "unavailable": gaps}
