from html import escape

from fastapi import APIRouter, Depends
from fastapi.responses import HTMLResponse
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from ..auth import require_admin
from ..db import get_db
from ..models import Notification, PriceRecord, StoreProduct, TrackedProduct, User
from ..deps import get_pricing
from ..services import health

router = APIRouter(prefix="/admin", dependencies=[Depends(require_admin)])


def _status(db: Session, pricing) -> dict:
    reg = pricing.registry
    h = health.snapshot()
    return {
        "providers": [{"store_id": p.store_id, "configured": p.is_configured(), "api": p.api_name, "reason": p.unavailable_reason(),
                       "health": h.get(p.store_id, {"status": "idle"})} for p in reg.all()],
        "counts": {name: db.scalar(select(func.count()).select_from(m)) for name, m in
                   (("users", User), ("store_products", StoreProduct), ("tracked", TrackedProduct), ("price_records", PriceRecord), ("notifications", Notification))},
    }


@router.get("/health")
def admin_health(db: Session = Depends(get_db), pricing=Depends(get_pricing)):
    return _status(db, pricing)


@router.get("", response_class=HTMLResponse)
def dashboard(db: Session = Depends(get_db), pricing=Depends(get_pricing)):
    s = _status(db, pricing)
    rows = "".join(
        f"<tr><td>{escape(p['store_id'])}</td><td>{'yes' if p['configured'] else 'no'}</td><td>{escape(p['health'].get('status', ''))}</td>"
        f"<td>{p['health'].get('successes', 0)}/{p['health'].get('calls', 0)}</td><td>{escape(str(p['health'].get('last_error') or p['reason'] or ''))}</td></tr>"
        for p in s["providers"])
    counts = " · ".join(f"{k}: {v}" for k, v in s["counts"].items())
    return f"""<!doctype html><meta charset=utf-8><title>PriceRaahi admin</title>
<style>body{{font:14px system-ui;background:#050B2E;color:#e6ecff;padding:24px}}table{{border-collapse:collapse}}td,th{{border:1px solid #2a3a7a;padding:6px 10px;text-align:left}}</style>
<h1>PriceRaahi monitoring</h1><p>{escape(counts)}</p>
<table><tr><th>Store</th><th>Configured</th><th>Health</th><th>OK/calls</th><th>Last error / reason</th></tr>{rows}</table>"""
