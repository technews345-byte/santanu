"""Scheduled price checks: every REFRESH_INTERVAL_MINUTES, refresh every tracked product whose store
has an authorised API configured, record changes and send alerts. Run: python -m app.worker"""
import asyncio
import logging

from sqlalchemy import select

from .config import get_settings
from .db import SessionLocal
from .deps import get_pricing
from .models import StoreProduct, TrackedProduct

log = logging.getLogger("priceraahi.worker")


async def run_once() -> int:
    pricing = get_pricing()
    checked = 0
    with SessionLocal() as db:
        ids = db.scalars(select(StoreProduct.id).join(TrackedProduct, TrackedProduct.store_product_id == StoreProduct.id).distinct()).all()
        for sp_id in ids:
            sp = db.get(StoreProduct, sp_id)
            if sp is None or not pricing.registry.get(sp.store_id).is_configured() or not sp.external_product_id:
                continue
            try:
                await pricing.get_price(db, sp, None, force=True)
                checked += 1
            except Exception as e:  # one bad product must not stop the run
                log.warning("refresh failed for %s: %s", sp_id, e)
                db.rollback()
    return checked


async def main() -> None:
    interval = get_settings().refresh_interval_minutes * 60
    while True:
        n = await run_once()
        log.info("refreshed %d products", n)
        await asyncio.sleep(interval)


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO)
    asyncio.run(main())
