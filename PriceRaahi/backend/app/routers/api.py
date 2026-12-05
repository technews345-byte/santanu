from datetime import timezone

from fastapi import APIRouter, Depends, HTTPException, Query
from sqlalchemy import delete, select
from sqlalchemy.orm import Session

from .. import schemas
from ..auth import current_user, issue_token
from ..config import get_settings
from ..db import get_db
from ..deps import get_pricing, tracked_store_product
from ..models import Notification, PriceAlert, PriceRecord, StoreProduct, TrackedProduct, User
from ..services import analytics
from ..services.cache import get_cache
from ..services.pricing import PricingService, TrackError, price_payload, visible_records_filter
from ..stores import BY_ID, STORES

router = APIRouter(prefix="/api/v1")


def _product_out(db: Session, sp: StoreProduct, pricing: PricingService, user: User) -> schemas.ProductOut:
    provider = pricing.registry.get(sp.store_id)
    latest = pricing.latest_record(db, sp.id, user.id)
    p = sp.product
    return schemas.ProductOut(
        id=sp.id, store_id=sp.store_id, store_name=BY_ID[sp.store_id].name, external_id=sp.external_product_id, product_url=sp.product_url,
        title=p.title, brand=p.brand, model=p.model, image_url=p.image_url, automated=provider.is_configured() and bool(sp.external_product_id),
        latest_price=schemas.PriceOut(**price_payload(sp.id, "cached", latest)) if latest else None)


@router.post("/auth/device", response_model=schemas.DeviceAuthOut)
def register_device(body: schemas.DeviceAuthIn, db: Session = Depends(get_db)):
    user = User(device_name=body.device_name)
    db.add(user)
    db.commit()
    return schemas.DeviceAuthOut(token=issue_token(user.id), user_id=user.id)


@router.post("/user/fcm-token", status_code=204)
def set_fcm_token(body: schemas.FcmTokenIn, user: User = Depends(current_user), db: Session = Depends(get_db)):
    user.fcm_token = body.token
    db.merge(user)
    db.commit()


@router.get("/stores", response_model=list[schemas.StoreOut])
def stores(pricing: PricingService = Depends(get_pricing)):
    reg = pricing.registry
    return [schemas.StoreOut(id=s.id, name=s.name, domain=s.domain, provider_type=reg.get(s.id).provider_type,
                             status="active" if reg.get(s.id).is_configured() else "manual_only",
                             automated=reg.get(s.id).is_configured(), reason=reg.get(s.id).unavailable_reason()) for s in STORES]


@router.post("/products/identify", response_model=schemas.IdentifyOut)
async def identify(body: schemas.UrlIn, user: User = Depends(current_user), pricing: PricingService = Depends(get_pricing)):
    try:
        i = await pricing.identify(body.url)
    except TrackError as e:
        raise HTTPException(422, str(e))
    sid = i.link.store_id
    return schemas.IdentifyOut(store_id=sid, store_name=BY_ID[sid].name if sid else None, external_id=i.link.external_id,
                               canonical_url=i.link.canonical_url, supported=sid is not None,
                               automated=bool(i.identity and i.provider and i.provider.is_configured()), reason=i.reason)


@router.post("/products/track", response_model=schemas.ProductOut)
async def track(body: schemas.TrackIn, user: User = Depends(current_user), db: Session = Depends(get_db), pricing: PricingService = Depends(get_pricing)):
    try:
        sp = await pricing.track(db, user, body.url, body.title)
    except TrackError as e:
        raise HTTPException(422, str(e))
    return _product_out(db, sp, pricing, user)


@router.get("/user/tracked-products", response_model=list[schemas.ProductOut])
def tracked_products(user: User = Depends(current_user), db: Session = Depends(get_db), pricing: PricingService = Depends(get_pricing)):
    sps = db.scalars(select(StoreProduct).join(TrackedProduct, TrackedProduct.store_product_id == StoreProduct.id)
                     .where(TrackedProduct.user_id == user.id).order_by(TrackedProduct.created_at.desc())).unique().all()
    return [_product_out(db, sp, pricing, user) for sp in sps]


@router.delete("/products/{id}/track", status_code=204)
def untrack(sp: StoreProduct = Depends(tracked_store_product), user: User = Depends(current_user), db: Session = Depends(get_db)):
    db.execute(delete(TrackedProduct).where(TrackedProduct.user_id == user.id, TrackedProduct.store_product_id == sp.id))
    db.execute(delete(PriceAlert).where(PriceAlert.user_id == user.id, PriceAlert.store_product_id == sp.id))
    db.commit()


@router.get("/products/{id}", response_model=schemas.ProductOut)
def product(sp: StoreProduct = Depends(tracked_store_product), user: User = Depends(current_user), db: Session = Depends(get_db),
            pricing: PricingService = Depends(get_pricing)):
    return _product_out(db, sp, pricing, user)


@router.get("/products/{id}/price", response_model=schemas.PriceOut)
async def price(sp: StoreProduct = Depends(tracked_store_product), user: User = Depends(current_user), db: Session = Depends(get_db),
                pricing: PricingService = Depends(get_pricing)):
    return await pricing.get_price(db, sp, user.id)


@router.post("/products/{id}/refresh", response_model=schemas.PriceOut)
async def refresh(sp: StoreProduct = Depends(tracked_store_product), user: User = Depends(current_user), db: Session = Depends(get_db),
                  pricing: PricingService = Depends(get_pricing)):
    if not get_cache().add_once(f"refresh:{user.id}:{sp.id}", get_settings().manual_refresh_cooldown_seconds):
        return await pricing.get_price(db, sp, user.id, force=False)
    return await pricing.get_price(db, sp, user.id, force=True)


@router.get("/products/{id}/history", response_model=schemas.HistoryOut)
def history(period: str = Query("all", pattern="^(7d|30d|90d|6m|1y|all)$"), sp: StoreProduct = Depends(tracked_store_product),
            user: User = Depends(current_user), db: Session = Depends(get_db)):
    recs = db.scalars(select(PriceRecord).where(PriceRecord.store_product_id == sp.id, visible_records_filter(user.id))
                      .order_by(PriceRecord.recorded_at)).all()
    def at(r):
        t = r.source_timestamp or r.recorded_at
        return t if t.tzinfo else t.replace(tzinfo=timezone.utc)
    all_points = [analytics.Point(at(r), float(r.selling_price), r.availability != "out_of_stock") for r in recs if r.selling_price is not None]
    shown = analytics.filter_period(all_points, period)
    full = analytics.stats(all_points)
    latest = recs[-1] if recs else None
    deal = analytics.deal(float(latest.selling_price) if latest and latest.selling_price is not None else None,
                          bool(latest and latest.availability != "out_of_stock"), full)
    in_period = {p.at for p in shown}
    return schemas.HistoryOut(
        store_product_id=sp.id, period=period,
        records=[schemas.RecordOut(selling_price=float(r.selling_price) if r.selling_price is not None else None, mrp=float(r.mrp) if r.mrp else None,
                                   availability=r.availability, source=r.source, verification=r.verification, recorded_at=at(r).isoformat())
                 for r in recs if period == "all" or at(r) in in_period],
        stats=analytics.stats(shown), deal=schemas.DealOut(**deal))


@router.post("/products/{id}/observations", response_model=schemas.RecordOut)
def observe(body: schemas.ObservationIn, sp: StoreProduct = Depends(tracked_store_product), user: User = Depends(current_user),
            db: Session = Depends(get_db), pricing: PricingService = Depends(get_pricing)):
    if body.mrp is not None and body.mrp < body.selling_price:
        raise HTTPException(422, "MRP cannot be lower than the selling price")
    r = pricing.add_observation(db, sp, user, body.selling_price, body.mrp, body.availability, body.source, body.observed_at)
    t = r.source_timestamp or r.recorded_at
    return schemas.RecordOut(selling_price=float(r.selling_price), mrp=float(r.mrp) if r.mrp else None, availability=r.availability,
                             source=r.source, verification=r.verification, recorded_at=t.isoformat())


@router.get("/products/{id}/compare", response_model=schemas.CompareOut)
async def compare(sp: StoreProduct = Depends(tracked_store_product), db: Session = Depends(get_db), pricing: PricingService = Depends(get_pricing)):
    return await pricing.compare(db, sp)


@router.post("/alerts", response_model=schemas.AlertOut)
def create_alert(body: schemas.AlertIn, user: User = Depends(current_user), db: Session = Depends(get_db)):
    tracked_store_product(body.store_product_id, user, db)
    alert = db.scalar(select(PriceAlert).where(PriceAlert.user_id == user.id, PriceAlert.store_product_id == body.store_product_id))
    if alert is None:
        alert = PriceAlert(user_id=user.id, store_product_id=body.store_product_id, target_price=body.target_price)
        db.add(alert)
    alert.target_price, alert.is_active = body.target_price, True
    db.commit()
    return schemas.AlertOut(id=alert.id, store_product_id=alert.store_product_id, target_price=float(alert.target_price), is_active=alert.is_active)


@router.get("/alerts", response_model=list[schemas.AlertOut])
def list_alerts(user: User = Depends(current_user), db: Session = Depends(get_db)):
    return [schemas.AlertOut(id=a.id, store_product_id=a.store_product_id, target_price=float(a.target_price), is_active=a.is_active)
            for a in db.scalars(select(PriceAlert).where(PriceAlert.user_id == user.id)).all()]


@router.delete("/alerts/{alert_id}", status_code=204)
def delete_alert(alert_id: int, user: User = Depends(current_user), db: Session = Depends(get_db)):
    db.execute(delete(PriceAlert).where(PriceAlert.id == alert_id, PriceAlert.user_id == user.id))
    db.commit()


@router.get("/notifications", response_model=list[schemas.NotificationOut])
def notifications(user: User = Depends(current_user), db: Session = Depends(get_db)):
    rows = db.scalars(select(Notification).where(Notification.user_id == user.id).order_by(Notification.created_at.desc()).limit(200)).all()
    return [schemas.NotificationOut(id=n.id, store_product_id=n.store_product_id, notification_type=n.notification_type, message=n.message,
                                    price=float(n.price) if n.price is not None else None, delivered=n.delivered, created_at=n.created_at.isoformat())
            for n in rows]


@router.delete("/user", status_code=204)
def delete_account(user: User = Depends(current_user), db: Session = Depends(get_db)):
    """Account deletion: removes the user, their tracking, alerts, notifications and every price they entered."""
    db.execute(delete(PriceRecord).where(PriceRecord.recorded_by_user_id == user.id))
    for model in (Notification, PriceAlert, TrackedProduct):
        db.execute(delete(model).where(model.user_id == user.id))
    db.execute(delete(User).where(User.id == user.id))
    db.commit()
