from functools import lru_cache

from fastapi import Depends, HTTPException
from sqlalchemy import select
from sqlalchemy.orm import Session

from .auth import current_user
from .db import get_db
from .models import StoreProduct, TrackedProduct, User
from .providers.registry import get_registry
from .services.cache import get_cache
from .services.pricing import PricingService


@lru_cache
def _pricing() -> PricingService:
    return PricingService(get_registry(), get_cache())


def get_pricing() -> PricingService:
    return _pricing()


def tracked_store_product(id: int, user: User = Depends(current_user), db: Session = Depends(get_db)) -> StoreProduct:
    sp = db.get(StoreProduct, id)
    if sp is None or not db.scalar(select(TrackedProduct).where(TrackedProduct.user_id == user.id, TrackedProduct.store_product_id == id)):
        raise HTTPException(404, "You are not tracking this product")
    return sp
