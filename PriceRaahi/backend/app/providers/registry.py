from functools import lru_cache

from ..stores import STORES
from .amazon import AmazonProvider
from .base import NoAuthorisedSourceProvider, StoreProvider
from .flipkart import FlipkartProvider


class ProviderRegistry:
    def __init__(self, providers: dict[str, StoreProvider]):
        self.providers = providers

    def get(self, store_id: str) -> StoreProvider:
        return self.providers[store_id]

    def all(self) -> list[StoreProvider]:
        return list(self.providers.values())


def build_registry(transport=None) -> ProviderRegistry:
    providers: dict[str, StoreProvider] = {s.id: NoAuthorisedSourceProvider(s.id, s.name) for s in STORES}
    providers["amazon"] = AmazonProvider(transport)
    providers["flipkart"] = FlipkartProvider(transport)
    return ProviderRegistry(providers)


@lru_cache
def get_registry() -> ProviderRegistry:
    return build_registry()
