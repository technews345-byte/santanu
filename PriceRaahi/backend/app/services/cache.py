"""Small cache: Redis when REDIS_URL is set, otherwise in-process memory (fine for one instance)."""
import json
import time
from typing import Any

from ..config import get_settings


class Cache:
    def __init__(self, url: str | None):
        self._mem: dict[str, tuple[float, str]] = {}
        self._redis = None
        if url:
            import redis
            self._redis = redis.Redis.from_url(url, decode_responses=True, socket_timeout=2)

    def get(self, key: str) -> Any | None:
        try:
            if self._redis is not None:
                raw = self._redis.get(key)
            else:
                exp, raw = self._mem.get(key, (0.0, None))
                if raw is not None and exp < time.time():
                    self._mem.pop(key, None)
                    raw = None
            return json.loads(raw) if raw else None
        except Exception:
            return None  # a cache problem must never break price checks

    def set(self, key: str, value: Any, ttl: int) -> None:
        raw = json.dumps(value, default=str)
        try:
            if self._redis is not None:
                self._redis.setex(key, ttl, raw)
            else:
                self._mem[key] = (time.time() + ttl, raw)
        except Exception:
            pass

    def add_once(self, key: str, ttl: int) -> bool:
        """True the first time within ttl (used for refresh cooldowns)."""
        if self.get(key):
            return False
        self.set(key, 1, ttl)
        return True

    def clear(self) -> None:
        self._mem.clear()
        if self._redis is not None:
            for key in self._redis.scan_iter(match="quote:*"):
                self._redis.delete(key)
            for key in self._redis.scan_iter(match="refresh:*"):
                self._redis.delete(key)


_cache: Cache | None = None


def get_cache() -> Cache:
    global _cache
    if _cache is None:
        _cache = Cache(get_settings().redis_url)
    return _cache
