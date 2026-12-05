"""Test setup. External store APIs are replaced by httpx.MockTransport handlers that return the
documented response shapes. These fixtures exist only in tests; the app never serves sample prices."""
import json
import os
import tempfile
from urllib.parse import parse_qs, urlparse

_tmp = tempfile.mkdtemp()
os.environ.update({
    "DATABASE_URL": os.environ.get("TEST_DATABASE_URL", f"sqlite:///{_tmp}/test.db"), "SECRET_KEY": "test-secret-key-that-is-long-enough-123456",
    "ADMIN_TOKEN": "admin-test", "AMAZON_ACCESS_KEY": "AKIDEXAMPLE", "AMAZON_SECRET_KEY": "test-secret", "AMAZON_PARTNER_TAG": "priceraahi-21",
    "FLIPKART_AFFILIATE_ID": "testaff", "FLIPKART_AFFILIATE_TOKEN": "testtoken", "HTTP_RETRIES": "1",
})

import httpx  # noqa: E402
import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from app.deps import get_pricing  # noqa: E402
from app.main import app  # noqa: E402
from app.providers.registry import build_registry  # noqa: E402
from app.services.cache import Cache  # noqa: E402
from app.services.pricing import PricingService  # noqa: E402


class FakeStores:
    """Mutable state behind the mock store APIs."""

    def __init__(self):
        self.amazon = {"B0CS5XW6TN": {"title": "Samsung Galaxy M35 5G (Daybreak Blue, 6GB RAM, 128GB Storage)", "brand": "Samsung",
                                      "model": "SM-M356B", "price": 14999.0, "basis": 20499.0, "available": True}}
        self.flipkart = [
            {"pid": "MOBH2Z6GHQ5RXJ8B", "title": "SAMSUNG Galaxy M35 5G (Daybreak Blue, 128 GB) (6 GB RAM)", "brand": "SAMSUNG", "price": 14499.0, "mrp": 20499.0},
            {"pid": "MOBH2Z6GZZZZZZZZ", "title": "SAMSUNG Galaxy M35 5G (Daybreak Blue, 256 GB) (8 GB RAM)", "brand": "SAMSUNG", "price": 17999.0, "mrp": 24999.0},
        ]
        self.amazon_status = 200
        self.calls: list[str] = []

    def handler(self, request: httpx.Request) -> httpx.Response:
        u = urlparse(str(request.url))
        self.calls.append(f"{request.method} {u.netloc}{u.path}")
        if u.netloc == "webservices.amazon.in":
            assert request.headers["authorization"].startswith("AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/")
            assert request.headers["x-amz-target"].startswith("com.amazon.paapi5.v1.ProductAdvertisingAPIv1.")
            if self.amazon_status != 200:
                return httpx.Response(self.amazon_status, json={"Errors": [{"Message": "Service unavailable"}]})
            body = json.loads(request.content)
            assert body["PartnerTag"] == "priceraahi-21" and body["Marketplace"] == "www.amazon.in"
            asins = body.get("ItemIds") or list(self.amazon)
            items = [self._amazon_item(a) for a in asins if a in self.amazon]
            key = "ItemsResult" if u.path.endswith("getitems") else "SearchResult"
            return httpx.Response(200, json={key: {"Items": items}})
        if u.netloc == "affiliate-api.flipkart.net":
            assert request.headers["fk-affiliate-id"] == "testaff"
            q = {k: v[0] for k, v in parse_qs(u.query).items()}
            if u.path.endswith("product.json"):
                item = next((p for p in self.flipkart if p["pid"] == q["id"]), None)
                return httpx.Response(200, json=self._fk_item(item)) if item else httpx.Response(404)
            return httpx.Response(200, json={"products": [self._fk_item(p) for p in self.flipkart]})
        if u.netloc == "amzn.in":
            return httpx.Response(301, headers={"location": "https://www.amazon.in/Samsung-Galaxy/dp/B0CS5XW6TN?ref=share"})
        if u.netloc == "www.amazon.in":
            return httpx.Response(200, text="ok")
        return httpx.Response(599, text=f"unexpected request {request.url}")

    def _amazon_item(self, asin):
        a = self.amazon[asin]
        listing = {"Price": {"Amount": a["price"], "Currency": "INR"}, "SavingBasis": {"Amount": a["basis"]},
                   "Availability": {"Type": "Now" if a["available"] else "OutOfStock"}, "DeliveryInfo": {"IsFreeShippingEligible": True}}
        return {"ASIN": asin, "DetailPageURL": f"https://www.amazon.in/dp/{asin}?tag=priceraahi-21",
                "ItemInfo": {"Title": {"DisplayValue": a["title"]}, "ByLineInfo": {"Brand": {"DisplayValue": a["brand"]}},
                             "ManufactureInfo": {"Model": {"DisplayValue": a["model"]}}},
                "Images": {"Primary": {"Large": {"URL": "https://m.media-amazon.com/images/I/test.jpg"}}},
                "Offers": {"Listings": [listing]}}

    def _fk_item(self, p):
        return {"productBaseInfoV1": {"productId": p["pid"], "title": p["title"], "productBrand": p["brand"],
                                      "flipkartSellingPrice": {"amount": p["price"], "currency": "INR"}, "maximumRetailPrice": {"amount": p["mrp"]},
                                      "inStock": True, "productUrl": f"https://www.flipkart.com/x/p/itm?pid={p['pid']}", "imageUrls": {"400x400": "https://img/x.jpg"}},
                "productShippingInfoV1": {"shippingCharges": {"amount": 0}}}


@pytest.fixture
def stores():
    return FakeStores()


@pytest.fixture
def client(stores):
    transport = httpx.MockTransport(stores.handler)
    pricing = PricingService(build_registry(transport), Cache(os.environ.get("TEST_REDIS_URL")), transport)
    app.dependency_overrides[get_pricing] = lambda: pricing
    with TestClient(app) as c:
        c.pricing = pricing
        yield c
    app.dependency_overrides.clear()


@pytest.fixture
def auth(client):
    def make():
        tok = client.post("/api/v1/auth/device", json={"device_name": "Pixel test"}).json()["token"]
        return {"Authorization": f"Bearer {tok}"}
    return make
