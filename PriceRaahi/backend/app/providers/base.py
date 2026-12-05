"""StoreProvider contract. Each store is an independent module; a provider either has an
authorised data source configured, or says plainly why it cannot supply prices."""
from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from datetime import datetime
from decimal import Decimal

from ..stores import LinkInfo, parse_link


class ProviderUnavailable(Exception):
    """No authorised source for this store/product. The message is shown to the user."""


class ProviderError(Exception):
    """The authorised source failed (network, quota, bad response). Retried, then reported."""

    def __init__(self, message: str, retryable: bool = True):
        super().__init__(message)
        self.retryable = retryable


@dataclass
class ProductIdentity:
    store_id: str
    external_id: str
    canonical_url: str


@dataclass
class ProductDetails:
    title: str
    brand: str | None = None
    model: str | None = None
    image_url: str | None = None
    category: str | None = None
    product_url: str | None = None
    variant: dict[str, str] = field(default_factory=dict)


@dataclass
class PriceQuote:
    selling_price: Decimal | None
    mrp: Decimal | None
    availability: str               # in_stock | out_of_stock | unknown
    source: str
    fetched_at: datetime
    delivery_charge: Decimal | None = None
    currency: str = "INR"
    source_timestamp: datetime | None = None


@dataclass
class ProductSnapshot:
    identity: ProductIdentity
    details: ProductDetails
    quote: PriceQuote


class StoreProvider(ABC):
    store_id: str
    source: str = ""
    provider_type: str = "user_observed"
    api_name: str | None = None

    def is_configured(self) -> bool:
        return False

    def unavailable_reason(self) -> str | None:
        return None if self.is_configured() else f"No authorised price source configured for {self.store_id}."

    @property
    def automated(self) -> bool:
        return self.is_configured()

    def validate_url(self, url: str) -> bool:
        info = parse_link(url)
        return info is not None and info.store_id == self.store_id

    def identify_product(self, link: LinkInfo) -> ProductIdentity | None:
        if link.store_id != self.store_id or not link.external_id:
            return None
        return ProductIdentity(self.store_id, link.external_id, link.canonical_url)

    @abstractmethod
    async def fetch(self, identity: ProductIdentity) -> ProductSnapshot:
        """One authorised call returning details and price together."""

    async def fetch_product_details(self, identity: ProductIdentity) -> ProductDetails:
        return (await self.fetch(identity)).details

    async def fetch_current_price(self, identity: ProductIdentity) -> PriceQuote:
        return (await self.fetch(identity)).quote

    async def fetch_availability(self, identity: ProductIdentity) -> str:
        return (await self.fetch(identity)).quote.availability

    def get_source_timestamp(self, quote: PriceQuote) -> datetime:
        return quote.source_timestamp or quote.fetched_at

    async def search(self, query: str, limit: int = 10) -> list[ProductSnapshot]:
        """Keyword search used by cross-store comparison. Empty when the source has no search."""
        return []


class NoAuthorisedSourceProvider(StoreProvider):
    """For stores without a public or affiliate price API (Myntra, Meesho, AJIO, ...).
    Prices for these come only from the user: on-screen readings they confirm, or manual entry."""

    def __init__(self, store_id: str, store_name: str):
        self.store_id = store_id
        self.store_name = store_name

    def unavailable_reason(self) -> str:
        return (f"{self.store_name} does not offer a public price API, so PriceRaahi cannot fetch its prices automatically. "
                "Tap the PriceRaahi bubble on the product page to save the price you see, or enter it yourself.")

    async def fetch(self, identity: ProductIdentity) -> ProductSnapshot:
        raise ProviderUnavailable(self.unavailable_reason())
