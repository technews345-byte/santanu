"""Turns a newly recorded verified price into notifications for everyone tracking the product."""
from datetime import datetime, timedelta, timezone
from decimal import Decimal

from sqlalchemy import select
from sqlalchemy.orm import Session

from ..models import Notification, PriceAlert, PriceRecord, StoreProduct, TrackedProduct, User
from .notify import send_push

DROP_MIN_PERCENT = 1.0
INCREASE_MIN_PERCENT = 10.0


def _rs(v: Decimal | float) -> str:
    return f"₹{float(v):,.2f}".replace(".00", "")


def evaluate(previous: PriceRecord | None, new: PriceRecord, previous_lowest: Decimal | None, target: Decimal | None) -> list[tuple[str, str]]:
    out: list[tuple[str, str]] = []
    p, old = new.selling_price, previous.selling_price if previous else None
    was_avail = previous is not None and previous.availability != "out_of_stock"
    now_avail = new.availability != "out_of_stock"
    if previous is not None and was_avail and not now_avail:
        out.append(("unavailable", "No longer available."))
    if previous is not None and not was_avail and now_avail:
        out.append(("back_in_stock", f"Available again{f' at {_rs(p)}' if p is not None else ''}."))
    if p is None or not now_avail:
        return out
    if target is not None and p <= target and (old is None or old > target):
        out.append(("target_reached", f"Now {_rs(p)}, at or below your target of {_rs(target)}."))
    if old is not None and old > 0:
        change = float((p - old) / old * 100)
        if change <= -DROP_MIN_PERCENT:
            out.append(("price_dropped", f"Down from {_rs(old)} to {_rs(p)} ({-change:.1f}% less)."))
        if change >= INCREASE_MIN_PERCENT:
            out.append(("price_increase", f"Up from {_rs(old)} to {_rs(p)} ({change:.0f}% more)."))
    if previous_lowest is not None and p < previous_lowest:
        out.append(("new_lowest", f"{_rs(p)} is the lowest price recorded (was {_rs(previous_lowest)})."))
    return out


def process_new_record(db: Session, sp: StoreProduct, previous: PriceRecord | None, new: PriceRecord, previous_lowest: Decimal | None,
                       only_user_id: int | None = None) -> list[Notification]:
    """API prices alert every tracker; a user's own observation only alerts that user."""
    created: list[Notification] = []
    q = select(TrackedProduct).where(TrackedProduct.store_product_id == sp.id)
    if only_user_id is not None:
        q = q.where(TrackedProduct.user_id == only_user_id)
    trackers = db.scalars(q).all()
    alerts = {a.user_id: a for a in db.scalars(select(PriceAlert).where(PriceAlert.store_product_id == sp.id, PriceAlert.is_active)).all()}
    for t in trackers:
        alert = alerts.get(t.user_id)
        for kind, message in evaluate(previous, new, previous_lowest, alert.target_price if alert else None):
            recent = db.scalar(select(Notification).where(
                Notification.user_id == t.user_id, Notification.store_product_id == sp.id, Notification.notification_type == kind,
                Notification.price == new.selling_price, Notification.created_at >= datetime.now(timezone.utc) - timedelta(hours=12)))
            if recent:
                continue  # duplicate prevention
            n = Notification(user_id=t.user_id, alert_id=alert.id if alert and kind == "target_reached" else None, store_product_id=sp.id,
                             notification_type=kind, message=message, price=new.selling_price)
            db.add(n)
            db.flush()
            user = db.get(User, t.user_id)
            n.delivered = send_push(user.fcm_token if user else None, f"{kind.replace('_', ' ').capitalize()}: {sp.product.title[:60]}", message,
                                    {"store_product_id": str(sp.id), "type": kind})
            created.append(n)
    return created
