# PriceRaahi API (v1)

Base URL: your server, e.g. `https://priceraahi.example.com`. Interactive docs: `/docs` (OpenAPI at `/openapi.json`).

All endpoints except `/api/v1/auth/device`, `/api/v1/stores` and `/healthz` need `Authorization: Bearer <token>`.
Money is in rupees (INR). Times are ISO 8601 with time zone.

## Price status
Every price response has `status`:
- `live`: fetched from the store's authorised API during this request.
- `cached`: an earlier verified price, always with `fetched_at` and a `reason` (checked recently, live check failed, or the store has no API and this is your own saved price).
- `unavailable`: no verified price; `reason` explains why. `selling_price` is `null`. Nothing is estimated.

`verification`: `api_verified` (authorised API), `user_confirmed` (read from the user's screen, confirmed by them), `user_entered` (typed by the user).
Prices a user confirms or enters are visible only to that user and only alert that user.

## Endpoints
| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/v1/auth/device` | `{device_name}` | `{token, user_id}` |
| POST | `/api/v1/user/fcm-token` | `{token}` | 204 |
| GET | `/api/v1/stores` | | stores with `automated` and `reason` |
| POST | `/api/v1/products/identify` | `{url}` | store, product id, canonical URL, `automated`, `reason` (short links are resolved) |
| POST | `/api/v1/products/track` | `{url, title?}` | product, with `latest_price` if one is known |
| GET | `/api/v1/user/tracked-products` | | products |
| DELETE | `/api/v1/products/{id}/track` | | 204 |
| GET | `/api/v1/products/{id}` | | product |
| GET | `/api/v1/products/{id}/price` | | price (cached for `PRICE_CACHE_SECONDS`, labelled) |
| POST | `/api/v1/products/{id}/refresh` | | price, forcing a live check (once per minute per user) |
| GET | `/api/v1/products/{id}/history?period=7d\|30d\|90d\|6m\|1y\|all` | | records, `stats` (lowest, highest, average, current, previous, movement %, changes, lowest date), `deal` |
| POST | `/api/v1/products/{id}/observations` | `{selling_price, mrp?, availability, source: screen\|manual, observed_at?}` | record |
| GET | `/api/v1/products/{id}/compare` | | exact-variant `offers` from other stores' APIs, and `unavailable` stores with reasons |
| POST | `/api/v1/alerts` | `{store_product_id, target_price}` | alert |
| GET | `/api/v1/alerts` | | alerts |
| DELETE | `/api/v1/alerts/{id}` | | 204 |
| GET | `/api/v1/notifications` | | alert history |
| DELETE | `/api/v1/user` | | 204: deletes the account, tracking, alerts, notifications and prices the user entered |
| GET | `/admin/health`, `/admin` | header `X-Admin-Token` | provider configuration and health, counts |

Notification types: `target_reached`, `price_dropped` (≥1%), `new_lowest`, `back_in_stock`, `price_increase` (≥10%), `unavailable`. The same type at the same price is not repeated within 12 hours.

## Deal labels
Computed only from recorded prices, never from the store's advertised discount:
- Fewer than 3 prices on 3 different days: **Not enough history yet**
- At or below the lowest recorded price, with 14+ days of history: **Excellent Deal**
- 5% or more below the recorded average: **Good Deal**
- Within 3% of the average: **Average Price**
- More than 3% above: **Expensive Right Now**
- No verified price or out of stock: **Price Unavailable**
