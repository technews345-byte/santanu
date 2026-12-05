AMZ = "https://www.amazon.in/Samsung-Galaxy-M35/dp/B0CS5XW6TN/ref=sr_1_1?keywords=m35"
MYNTRA = "https://www.myntra.com/tshirts/roadster/roadster-men-tshirt/24719448/buy"


def test_stores_report_their_real_capability(client):
    stores = {s["id"]: s for s in client.get("/api/v1/stores").json()}
    assert stores["amazon"]["automated"] and stores["flipkart"]["automated"]
    assert not stores["myntra"]["automated"] and "public price API" in stores["myntra"]["reason"]
    assert len(stores) == 10


def test_track_refresh_history_alerts_and_compare(client, auth, stores):
    h = auth()
    p = client.post("/api/v1/products/track", json={"url": AMZ}, headers=h).json()
    assert p["title"].startswith("Samsung Galaxy M35") and p["brand"] == "Samsung" and p["automated"]
    assert p["latest_price"]["selling_price"] == 14999.0 and p["latest_price"]["mrp"] == 20499.0
    assert p["latest_price"]["verification"] == "api_verified" and p["latest_price"]["source"] == "amazon_paapi"
    pid = p["id"]

    cached = client.get(f"/api/v1/products/{pid}/price", headers=h).json()
    assert cached["status"] == "cached" and cached["fetched_at"]                 # checked moments ago: labelled, with time
    live = client.post(f"/api/v1/products/{pid}/refresh", headers=h).json()
    assert live["status"] == "live" and live["discount_amount"] == 5500.0 and live["discount_percent"] == 26.83
    assert client.post(f"/api/v1/products/{pid}/refresh", headers=h).json()["status"] == "cached"  # cooldown

    client.post("/api/v1/alerts", json={"store_product_id": pid, "target_price": 13999}, headers=h)
    stores.amazon["B0CS5XW6TN"]["price"] = 13499.0
    client.pricing.cache.clear()
    drop = client.post(f"/api/v1/products/{pid}/refresh", headers=h).json()
    assert drop["status"] == "live" and drop["selling_price"] == 13499.0
    kinds = {n["notification_type"] for n in client.get("/api/v1/notifications", headers=h).json()}
    assert {"target_reached", "price_dropped", "new_lowest"} <= kinds

    hist = client.get(f"/api/v1/products/{pid}/history?period=30d", headers=h).json()
    assert [r["selling_price"] for r in hist["records"]] == [14999.0, 13499.0]
    assert hist["stats"]["lowest"] == 13499.0 and hist["deal"]["label"] == "Not enough history yet"

    cmp = client.get(f"/api/v1/products/{pid}/compare", headers=h).json()
    assert [o["store_id"] for o in cmp["offers"]] == ["flipkart"]
    offer = cmp["offers"][0]
    assert offer["selling_price"] == 14499.0 and "128gb" in offer["match_reason"]   # the 256 GB listing was rejected
    gaps = {g["store_id"] for g in cmp["unavailable"]}
    assert {"myntra", "meesho", "ajio"} <= gaps


def test_api_failure_falls_back_to_labelled_last_price(client, auth, stores):
    h = auth()
    pid = client.post("/api/v1/products/track", json={"url": AMZ}, headers=h).json()["id"]
    stores.amazon_status = 503
    client.pricing.cache.clear()
    r = client.post(f"/api/v1/products/{pid}/refresh", headers=h).json()
    assert r["status"] == "cached" and "Live check failed" in r["reason"] and r["selling_price"] is not None


def test_store_without_api_never_gets_a_made_up_price(client, auth):
    h1, h2 = auth(), auth()
    p = client.post("/api/v1/products/track", json={"url": MYNTRA, "title": "Roadster Men Cotton T-shirt"}, headers=h1).json()
    assert p["latest_price"] is None and not p["automated"]
    price = client.get(f"/api/v1/products/{p['id']}/price", headers=h1).json()
    assert price["status"] == "unavailable" and price["selling_price"] is None and "public price API" in price["reason"]

    obs = client.post(f"/api/v1/products/{p['id']}/observations", json={"selling_price": 599, "mrp": 1299, "availability": "in_stock", "source": "screen"}, headers=h1)
    assert obs.status_code == 200 and obs.json()["verification"] == "user_confirmed"
    assert client.post(f"/api/v1/products/{p['id']}/observations", json={"selling_price": 599, "mrp": 100, "source": "manual"}, headers=h1).status_code == 422
    assert client.get(f"/api/v1/products/{p['id']}/price", headers=h1).json()["status"] == "cached"

    # A second user tracking the same product does not see the first user's entered prices.
    p2 = client.post("/api/v1/products/track", json={"url": MYNTRA}, headers=h2).json()
    assert p2["id"] == p["id"] and p2["latest_price"] is None
    assert client.get(f"/api/v1/products/{p['id']}/history", headers=h2).json()["records"] == []


def test_short_link_is_resolved(client, auth):
    p = client.post("/api/v1/products/track", json={"url": "Check https://amzn.in/d/xyz"}, headers=auth()).json()
    assert p["external_id"] == "B0CS5XW6TN"


def test_auth_ownership_admin_and_account_deletion(client, auth):
    assert client.get("/api/v1/user/tracked-products").status_code == 401
    h1, h2 = auth(), auth()
    pid = client.post("/api/v1/products/track", json={"url": AMZ}, headers=h1).json()["id"]
    assert client.get(f"/api/v1/products/{pid}", headers=h2).status_code == 404      # not tracked by user 2
    assert client.get("/admin/health").status_code == 403
    adm = client.get("/admin/health", headers={"X-Admin-Token": "admin-test"}).json()
    assert {p["store_id"] for p in adm["providers"] if p["configured"]} == {"amazon", "flipkart"}
    assert client.delete("/api/v1/user", headers=h1).status_code == 204
    assert client.get("/api/v1/user/tracked-products", headers=h1).status_code == 401
    assert client.post("/api/v1/products/track", json={"url": "https://example.com/p/1"}, headers=h2).status_code == 422
