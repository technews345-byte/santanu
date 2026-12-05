import asyncio
import time

import httpx

from ..config import get_settings


class RateLimiter:
    """Token bucket per provider, so authorised APIs are never called above their quota."""

    def __init__(self, per_second: float):
        self.interval = 1.0 / per_second if per_second > 0 else 0
        self._next = 0.0
        self._lock = asyncio.Lock()

    async def wait(self) -> None:
        async with self._lock:
            now = time.monotonic()
            delay = self._next - now
            if delay > 0:
                await asyncio.sleep(delay)
            self._next = max(now, self._next) + self.interval


def make_client(transport: httpx.AsyncBaseTransport | None = None) -> httpx.AsyncClient:
    return httpx.AsyncClient(timeout=get_settings().http_timeout_seconds, transport=transport,
                             headers={"User-Agent": "PriceRaahi/1.1 (+price tracker; authorised API client)"})
