import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from sqlalchemy.orm import Session

from .db import Base, engine
from .models import Store
from .providers.registry import get_registry
from .routers import admin, api
from .stores import STORES

logging.basicConfig(level=logging.INFO, format='{"time":"%(asctime)s","level":"%(levelname)s","logger":"%(name)s","msg":"%(message)s"}')



def seed_stores(db: Session) -> None:
    reg = get_registry()
    for s in STORES:
        p = reg.get(s.id)
        row = db.get(Store, s.id) or Store(id=s.id)
        row.name, row.domain, row.provider_type = s.name, s.domain, p.provider_type
        row.status = "active" if p.is_configured() else "manual_only"
        db.merge(row)
    db.commit()


@asynccontextmanager
async def lifespan(_app: FastAPI):
    # Tables come from Alembic migrations in production; create_all keeps local/dev runs simple.
    Base.metadata.create_all(engine)
    with Session(engine) as db:
        seed_stores(db)
    yield


app = FastAPI(title="PriceRaahi API", version="1.1.0", lifespan=lifespan,
              description="Verified Indian e-commerce prices from authorised sources only. See docs/API.md.")
app.include_router(api.router)
app.include_router(admin.router)


@app.get("/healthz")
def healthz():
    return {"ok": True}
