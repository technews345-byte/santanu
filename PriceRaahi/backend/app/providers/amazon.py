"""Amazon India through the Product Advertising API 5.0 (requires an approved Amazon Associates
account: access key, secret key and partner tag). Requests are signed with AWS Signature V4.

Check Amazon Associates Central for the current API status and access requirements before
deploying; Amazon grants and keeps PA-API access based on account activity."""
import hashlib
import hmac
import json
from datetime import datetime, timezone
from decimal import Decimal

import httpx

from ..config import get_settings
from .base import ProductDetails, ProductIdentity, ProductSnapshot, PriceQuote, ProviderError, ProviderUnavailable, StoreProvider
from .http import RateLimiter, make_client

RESOURCES = [
    "ItemInfo.Title", "ItemInfo.ByLineInfo", "ItemInfo.ManufactureInfo", "ItemInfo.Classifications",
    "Images.Primary.Large", "Offers.Listings.Price", "Offers.Listings.SavingBasis",
    "Offers.Listings.Availability.Type", "Offers.Listings.DeliveryInfo.IsFreeShippingEligible",
]


def _hmac(key: bytes, msg: str) -> bytes:
    return hmac.new(key, msg.encode(), hashlib.sha256).digest()


def signing_key(secret: str, date: str, region: str, service: str) -> bytes:
    return _hmac(_hmac(_hmac(_hmac(("AWS4" + secret).encode(), date), region), service), "aws4_request")


def sigv4_headers(*, method: str, host: str, path: str, query: str, headers: dict[str, str], payload: bytes,
                  access_key: str, secret_key: str, region: str, service: str, now: datetime) -> dict[str, str]:
    """Returns the headers to send, including Authorization (AWS Signature Version 4)."""
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    date = amz_date[:8]
    all_headers = {**{k.lower(): v.strip() for k, v in headers.items()}, "host": host, "x-amz-date": amz_date}
    signed = ";".join(sorted(all_headers))
    canonical = "\n".join([
        method, path, query,
        "".join(f"{k}:{all_headers[k]}\n" for k in sorted(all_headers)),
        signed, hashlib.sha256(payload).hexdigest(),
    ])
    scope = f"{date}/{region}/{service}/aws4_request"
    to_sign = "\n".join(["AWS4-HMAC-SHA256", amz_date, scope, hashlib.sha256(canonical.encode()).hexdigest()])
    signature = hmac.new(signing_key(secret_key, date, region, service), to_sign.encode(), hashlib.sha256).hexdigest()
    out = {k: v for k, v in all_headers.items() if k != "host"}
    out["Authorization"] = f"AWS4-HMAC-SHA256 Credential={access_key}/{scope}, SignedHeaders={signed}, Signature={signature}"
    return out


def _dec(v) -> Decimal | None:
    return None if v is None else Decimal(str(v)).quantize(Decimal("0.01"))


class AmazonProvider(StoreProvider):
    store_id = "amazon"
    source = "amazon_paapi"
    provider_type = "affiliate_api"
    api_name = "Amazon Product Advertising API 5.0"

    def __init__(self, transport: httpx.AsyncBaseTransport | None = None):
        self.s = get_settings()
        self.transport = transport
        self.limiter = RateLimiter(self.s.amazon_requests_per_second)

    def is_configured(self) -> bool:
        return bool(self.s.amazon_access_key and self.s.amazon_secret_key and self.s.amazon_partner_tag)

    def unavailable_reason(self) -> str | None:
        if self.is_configured():
            return None
        return ("Amazon prices need the Amazon Product Advertising API keys (AMAZON_ACCESS_KEY, AMAZON_SECRET_KEY, "
                "AMAZON_PARTNER_TAG) on the PriceRaahi server. They are not set.")

    async def _call(self, operation: str, body: dict) -> dict:
        if not self.is_configured():
            raise ProviderUnavailable(self.unavailable_reason())
        body = {**body, "PartnerTag": self.s.amazon_partner_tag, "PartnerType": "Associates", "Marketplace": self.s.amazon_marketplace}
        payload = json.dumps(body, separators=(",", ":")).encode()
        path = f"/paapi5/{operation.lower()}"
        headers = sigv4_headers(
            method="POST", host=self.s.amazon_host, path=path, query="",
            headers={"content-encoding": "amz-1.0", "content-type": "application/json; charset=utf-8",
                     "x-amz-target": f"com.amazon.paapi5.v1.ProductAdvertisingAPIv1.{operation}"},
            payload=payload, access_key=self.s.amazon_access_key, secret_key=self.s.amazon_secret_key,
            region=self.s.amazon_region, service="ProductAdvertisingAPI", now=datetime.now(timezone.utc))
        await self.limiter.wait()
        async with make_client(self.transport) as client:
            try:
                r = await client.post(f"https://{self.s.amazon_host}{path}", content=payload, headers=headers)
            except httpx.HTTPError as e:
                raise ProviderError(f"Amazon API unreachable: {e}")
        if r.status_code == 429 or r.status_code >= 500:
            raise ProviderError(f"Amazon API returned {r.status_code}")
        data = r.json() if r.content else {}
        if r.status_code >= 400:
            msg = "; ".join(e.get("Message", "") for e in data.get("Errors", [])) or f"HTTP {r.status_code}"
            raise ProviderError(f"Amazon API error: {msg}", retryable=False)
        return data

    def _snapshot(self, item: dict) -> ProductSnapshot:
        info = item.get("ItemInfo", {})
        listing = (item.get("Offers", {}).get("Listings") or [{}])[0]
        price = _dec(listing.get("Price", {}).get("Amount"))
        basis = _dec(listing.get("SavingBasis", {}).get("Amount"))
        avail_type = (listing.get("Availability", {}).get("Type") or "").lower()
        availability = "in_stock" if price is not None and avail_type in ("now", "") else ("out_of_stock" if not listing else "unknown")
        if avail_type in ("now",):
            availability = "in_stock"
        free = listing.get("DeliveryInfo", {}).get("IsFreeShippingEligible")
        asin = item["ASIN"]
        details = ProductDetails(
            title=info.get("Title", {}).get("DisplayValue") or f"Amazon product {asin}",
            brand=info.get("ByLineInfo", {}).get("Brand", {}).get("DisplayValue"),
            model=info.get("ManufactureInfo", {}).get("Model", {}).get("DisplayValue"),
            image_url=item.get("Images", {}).get("Primary", {}).get("Large", {}).get("URL"),
            category=info.get("Classifications", {}).get("ProductGroup", {}).get("DisplayValue"),
            product_url=item.get("DetailPageURL") or f"https://www.amazon.in/dp/{asin}",
        )
        quote = PriceQuote(selling_price=price, mrp=basis if basis and price and basis >= price else None, availability=availability,
                           source=self.source, fetched_at=datetime.now(timezone.utc), delivery_charge=Decimal("0.00") if free else None)
        return ProductSnapshot(ProductIdentity("amazon", asin, f"https://www.amazon.in/dp/{asin}"), details, quote)

    async def fetch(self, identity: ProductIdentity) -> ProductSnapshot:
        data = await self._call("GetItems", {"ItemIds": [identity.external_id], "ItemIdType": "ASIN", "Resources": RESOURCES})
        items = data.get("ItemsResult", {}).get("Items") or []
        if not items:
            errors = "; ".join(e.get("Message", "") for e in data.get("Errors", []))
            raise ProviderError(f"Amazon returned no item for {identity.external_id}. {errors}".strip(), retryable=False)
        return self._snapshot(items[0])

    async def search(self, query: str, limit: int = 10) -> list[ProductSnapshot]:
        data = await self._call("SearchItems", {"Keywords": query, "SearchIndex": "All", "ItemCount": min(limit, 10), "Resources": RESOURCES})
        return [self._snapshot(i) for i in data.get("SearchResult", {}).get("Items") or []]
