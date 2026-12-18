"""History statistics and deal labels. Same rules as the Android app (core/PriceAnalytics.kt)."""
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

PERIODS = {"7d": 7, "30d": 30, "90d": 90, "6m": 182, "1y": 365, "all": None}


@dataclass
class Point:
    at: datetime
    price: float
    available: bool = True


def filter_period(points: list[Point], period: str, now: datetime | None = None) -> list[Point]:
    days = PERIODS.get(period, None)
    pts = sorted(points, key=lambda p: p.at)
    if days is None:
        return pts
    since = (now or datetime.now(timezone.utc)) - timedelta(days=days)
    return [p for p in pts if p.at >= since]


def stats(points: list[Point]) -> dict | None:
    p = sorted(points, key=lambda x: x.at)
    if not p:
        return None
    prices = [x.price for x in p]
    lo, hi, cur = min(prices), max(prices), prices[-1]
    prev = next((x for x in reversed(prices[:-1]) if x != cur), None)
    return {
        "current": cur, "previous": prev,
        "lowest": lo, "lowest_at": max(x.at for x in p if x.price == lo).isoformat(),
        "highest": hi, "highest_at": max(x.at for x in p if x.price == hi).isoformat(),
        "average": round(sum(prices) / len(prices), 2),
        "movement_percent": round((cur - prev) / prev * 100, 2) if prev else None,
        "changes": sum(1 for a, b in zip(prices, prices[1:]) if abs(a - b) > 0.009),
        "observations": len(p),
        "distinct_days": len({x.at.date() for x in p}),
        "first_at": p[0].at.isoformat(), "last_at": p[-1].at.isoformat(),
        "span_days": (p[-1].at - p[0].at).days,
    }


def deal(current: float | None, available: bool, s: dict | None) -> dict:
    if current is None:
        return {"label": "Price Unavailable", "reason": "No verified current price."}
    if not available:
        return {"label": "Price Unavailable", "reason": "Product is not available right now."}
    if not s or s["observations"] < 3 or s["distinct_days"] < 3:
        return {"label": "Not enough history yet", "reason": f"Needs prices recorded on at least 3 different days (has {s['distinct_days'] if s else 0})."}
    vs_avg = (current - s["average"]) / s["average"] * 100
    if current <= s["lowest"] and s["span_days"] >= 14:
        return {"label": "Excellent Deal", "reason": f"Lowest price recorded in {s['span_days']} days of tracking."}
    if vs_avg <= -5:
        return {"label": "Good Deal", "reason": f"{-vs_avg:.0f}% below the recorded average."}
    if vs_avg <= 3:
        return {"label": "Average Price", "reason": "Within 3% of the recorded average."}
    return {"label": "Expensive Right Now", "reason": f"{vs_avg:.0f}% above the recorded average."}
