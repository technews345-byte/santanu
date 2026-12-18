"""Flipkart through the Flipkart Affiliate API (requires an approved affiliate ID and token)."""
from datetime import datetime, timezone
from decimal import Decimal

import httpx

from ..config import get_settings
from .base import ProductDetails, ProductIdentity, ProductSnapshot, PriceQuote, ProviderError, ProviderUnavailable, StoreProvider
from .http import RateLimiter, make_client

API = "https://affiliate-api.flipkart.net/affiliate/1.0"


def _amount(obj) -> Decimal | None:
    if not isinstance(obj, dict) or obj.get("amount") is None:
        return None
    return Decimal(str(obj["amount"])).quantize(Decimal("0.01"))


class FlipkartProvider(StoreProvider):
    store_id = "flipkart"
    source = "flipkart_affiliate"
    provider_type = "affiliate_api"
    api_name = "Flipkart Affiliate API"

    def __init__(self, transport: httpx.AsyncBaseTransport | None = None):
        self.s = get_settings()
        self.transport = transport
        self.limiter = RateLimiter(self.s.flipkart_requests_per_second)

    def is_configured(self) -> bool:
        return bool(self.s.flipkart_affiliate_id and self.s.flipkart_affiliate_token)

    def unavailable_reason(self) -> str | None:
        if self.is_configured():
            return None
        return "Flipkart prices need the Flipkart Affiliate API credentials (FLIPKART_AFFILIATE_ID, FLIPKART_AFFILIATE_TOKEN) on the PriceRaahi server. They are not set."

    def identify_product(self, link):
        ident = super().identify_product(link)
        # The affiliate API looks products up by pid; "itm…" listing ids are not accepted.
        if ident and ident.external_id.lower().startswith("itm"):
            return None
        return ident

    async def _get(self, path: str, params: dict) -> dict:
        if not self.is_configured():
            raise ProviderUnavailable(self.unavailable_reason())
        await self.limiter.wait()
        headers = {"Fk-Affiliate-Id": self.s.flipkart_affiliate_id, "Fk-Affiliate-Token": self.s.flipkart_affiliate_token}
        async with make_client(self.transport) as client:
            try:
                r = await client.get(f"{API}/{path}", params=params, headers=headers)
            except httpx.HTTPError as e:
                raise ProviderError(f"Flipkart API unreachable: {e}")
        if r.status_code == 429 or r.status_code >= 500:
            raise ProviderError(f"Flipkart API returned {r.status_code}")
        if r.status_code == 404:
            raise ProviderError("Flipkart has no product with this id.", retryable=False)
        if r.status_code >= 400:
            raise ProviderError(f"Flipkart API error HTTP {r.status_code}", retryable=False)
        return r.json()

    def _snapshot(self, item: dict) -> ProductSnapshot:
        base = item.get("productBaseInfoV1") or {}
        ship = item.get("productShippingInfoV1") or {}
        pid = base.get("productId")
        special, selling = _amount(base.get("flipkartSpecialPrice")), _amount(base.get("flipkartSellingPrice"))
        price = special or selling
        mrp = _amount(base.get("maximumRetailPrice"))
        images = base.get("imageUrls") or {}
        in_stock = base.get("inStock")
        url = base.get("productUrl") or f"https://www.flipkart.com/product/p/itme?pid={pid}"
        details = ProductDetails(
            title=base.get("title") or f"Flipkart product {pid}", brand=base.get("productBrand"),
            image_url=images.get("400x400") or next(iter(images.values()), None), category=base.get("categoryPath"), product_url=url,
            variant={k: str(v) for k, v in (base.get("attributes") or {}).items() if v and k in ("color", "size", "storage", "displaySize")},
        )
        quote = PriceQuote(selling_price=price, mrp=mrp if mrp and price and mrp >= price else None,
                           availability="in_stock" if in_stock else ("out_of_stock" if in_stock is False else "unknown"),
                           source=self.source, fetched_at=datetime.now(timezone.utc), delivery_charge=_amount(ship.get("shippingCharges")))
        return ProductSnapshot(ProductIdentity("flipkart", pid, url), details, quote)

    async def fetch(self, identity: ProductIdentity) -> ProductSnapshot:
        return self._snapshot(await self._get("product.json", {"id": identity.external_id}))

    async def search(self, query: str, limit: int = 10) -> list[ProductSnapshot]:
        data = await self._get("search.json", {"query": query, "resultCount": min(limit, 10)})
        return [self._snapshot(p) for p in data.get("products") or [] if (p.get("productBaseInfoV1") or {}).get("productId")]
