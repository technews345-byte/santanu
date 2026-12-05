from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone


@dataclass
class ProviderHealth:
    calls: int = 0
    successes: int = 0
    failures: int = 0
    last_success: str | None = None
    last_error: str | None = None
    last_error_at: str | None = None
    recent: list[bool] = field(default_factory=list)

    @property
    def status(self) -> str:
        if not self.recent:
            return "idle"
        ok = sum(self.recent) / len(self.recent)
        return "healthy" if ok >= 0.9 else "degraded" if ok >= 0.5 else "failing"


_health: dict[str, ProviderHealth] = {}


def record(store_id: str, ok: bool, error: str | None = None) -> None:
    h = _health.setdefault(store_id, ProviderHealth())
    now = datetime.now(timezone.utc).isoformat()
    h.calls += 1
    h.recent = (h.recent + [ok])[-50:]
    if ok:
        h.successes += 1
        h.last_success = now
    else:
        h.failures += 1
        h.last_error, h.last_error_at = error, now


def snapshot() -> dict[str, dict]:
    return {k: {**asdict(v), "status": v.status} for k, v in _health.items()}
