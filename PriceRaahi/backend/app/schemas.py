from datetime import datetime
from decimal import Decimal
from typing import Literal

from pydantic import BaseModel, Field, HttpUrl, field_validator


class DeviceAuthIn(BaseModel):
    device_name: str = Field(default="Android device", max_length=120)


class DeviceAuthOut(BaseModel):
    token: str
    user_id: int


class FcmTokenIn(BaseModel):
    token: str = Field(min_length=10, max_length=4096)


class UrlIn(BaseModel):
    url: str = Field(min_length=10, max_length=2048)

    @field_validator("url")
    @classmethod
    def must_have_link(cls, v: str) -> str:
        if "http://" not in v and "https://" not in v:
            raise ValueError("must contain an http(s) link")
        return v


class TrackIn(UrlIn):
    title: str | None = Field(default=None, max_length=500)
    variant: str | None = Field(default=None, max_length=120)


class StoreOut(BaseModel):
    id: str
    name: str
    domain: str
    provider_type: str
    status: str
    automated: bool
    reason: str | None = None


class IdentifyOut(BaseModel):
    store_id: str | None
    store_name: str | None
    external_id: str | None
    canonical_url: str | None
    supported: bool
    automated: bool
    reason: str | None = None


class PriceOut(BaseModel):
    store_product_id: int
    status: Literal["live", "cached", "unavailable"]
    selling_price: float | None = None
    mrp: float | None = None
    discount_amount: float | None = None
    discount_percent: float | None = None
    currency: str = "INR"
    availability: str = "unknown"
    delivery_charge: float | None = None
    source: str | None = None
    verification: str | None = None
    fetched_at: str | None = None
    reason: str | None = None


class ProductOut(BaseModel):
    id: int
    store_id: str
    store_name: str
    external_id: str | None
    product_url: str
    title: str
    brand: str | None
    model: str | None
    image_url: str | None
    variant: str | None = None
    automated: bool
    latest_price: PriceOut | None = None


class RecordOut(BaseModel):
    selling_price: float | None
    mrp: float | None
    availability: str
    source: str
    verification: str
    recorded_at: str


class DealOut(BaseModel):
    label: str
    reason: str


class HistoryOut(BaseModel):
    store_product_id: int
    period: str
    records: list[RecordOut]
    stats: dict | None
    deal: DealOut


class ObservationIn(BaseModel):
    selling_price: Decimal = Field(gt=0, max_digits=12, decimal_places=2)
    mrp: Decimal | None = Field(default=None, gt=0, max_digits=12, decimal_places=2)
    availability: Literal["in_stock", "out_of_stock", "unknown"] = "unknown"
    source: Literal["screen", "manual"]
    observed_at: datetime | None = None


class OfferOut(BaseModel):
    store_id: str
    store_name: str
    title: str
    product_url: str
    selling_price: float | None
    mrp: float | None
    availability: str
    delivery_charge: float | None
    fetched_at: str
    source: str
    match_reason: str


class StoreGap(BaseModel):
    store_id: str
    store_name: str
    reason: str


class CompareOut(BaseModel):
    product_id: int
    offers: list[OfferOut]
    unavailable: list[StoreGap]


class AlertIn(BaseModel):
    store_product_id: int
    target_price: Decimal = Field(gt=0, max_digits=12, decimal_places=2)


class AlertOut(BaseModel):
    id: int
    store_product_id: int
    target_price: float
    is_active: bool


class NotificationOut(BaseModel):
    id: int
    store_product_id: int | None
    notification_type: str
    message: str
    price: float | None
    delivered: bool
    created_at: str
