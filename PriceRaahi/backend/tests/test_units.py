from datetime import datetime, timedelta, timezone

from app.providers.amazon import sigv4_headers, signing_key
from app.services import analytics
from app.services.matching import is_same_product, signature
from app.stores import parse_link


def test_links_match_android_parser():
    a = parse_link("Look https://www.amazon.in/Samsung-Galaxy/dp/B0CS5XW6TN/ref=sr_1_3?th=1 now")
    assert (a.store_id, a.external_id, a.canonical_url) == ("amazon", "B0CS5XW6TN", "https://www.amazon.in/dp/B0CS5XW6TN")
    f = parse_link("https://www.flipkart.com/apple-iphone-15/p/itm6ac6485515ae4?pid=MOBGTAGPTB3VS24W&lid=x")
    assert f.external_id == "MOBGTAGPTB3VS24W"
    assert parse_link("https://www.myntra.com/tshirts/x/24719448/buy").canonical_url == "https://www.myntra.com/24719448"
    assert parse_link("https://amzn.in/d/abc").needs_resolution
    assert parse_link("https://example.com/x").store_id is None
    assert parse_link("no link") is None


def test_sigv4_matches_aws_documented_example():
    # AWS Signature Version 4 example from the AWS General Reference (IAM ListUsers, 2015-08-30).
    secret = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY"
    assert signing_key(secret, "20150830", "us-east-1", "iam").hex() == "c4afb1cc5771d871763a393e44b703571b55cc28424d1a5e86da6ed3c154a4b9"
    h = sigv4_headers(method="GET", host="iam.amazonaws.com", path="/", query="Action=ListUsers&Version=2010-05-08",
                      headers={"content-type": "application/x-www-form-urlencoded; charset=utf-8"}, payload=b"",
                      access_key="AKIDEXAMPLE", secret_key=secret, region="us-east-1", service="iam",
                      now=datetime(2015, 8, 30, 12, 36, tzinfo=timezone.utc))
    assert h["Authorization"].endswith("Signature=5d672d79c15b13162d9279b0855cfba6789a8edb4c82c400e06b5924a6f2b5d7")
    assert "SignedHeaders=content-type;host;x-amz-date" in h["Authorization"]


def test_matching_is_variant_strict():
    base = signature("Samsung Galaxy M35 5G (Daybreak Blue, 6GB RAM, 128GB Storage)", "Samsung", "SM-M356B")
    same = signature("SAMSUNG Galaxy M35 5G (Daybreak Blue, 128 GB) (6 GB RAM)", "SAMSUNG")
    other_storage = signature("SAMSUNG Galaxy M35 5G (Daybreak Blue, 256 GB) (8 GB RAM)", "SAMSUNG")
    other_colour = signature("SAMSUNG Galaxy M35 5G (Moonlight Black, 128 GB) (6 GB RAM)", "SAMSUNG")
    other_model = signature("SAMSUNG Galaxy M15 5G (Daybreak Blue, 128 GB) (6 GB RAM)", "SAMSUNG")
    assert is_same_product(base, same)[0]
    assert is_same_product(base, other_storage) == (False, "different storage/RAM")
    assert is_same_product(base, other_colour) == (False, "different colour")
    assert not is_same_product(base, other_model)[0]
    assert not is_same_product(base, signature("Redmi Note 13 5G (6GB RAM, 128GB)", "Redmi"))[0]


def test_deal_rules_use_recorded_history_only():
    t0 = datetime(2026, 1, 1, tzinfo=timezone.utc)
    pts = lambda prices: [analytics.Point(t0 + timedelta(days=i), p) for i, p in enumerate(prices)]
    assert analytics.deal(None, True, None)["label"] == "Price Unavailable"
    assert analytics.deal(100, True, analytics.stats(pts([100, 100])))["label"] == "Not enough history yet"
    long = pts([1000] * 19 + [800])
    assert analytics.deal(800, True, analytics.stats(long))["label"] == "Excellent Deal"
    assert analytics.deal(1200, True, analytics.stats(pts([1000, 1000, 1000, 1200])))["label"] == "Expensive Right Now"
    s = analytics.stats(pts([1000, 900, 900, 950, 850]))
    assert (s["lowest"], s["highest"], s["average"], s["changes"]) == (850, 1000, 920, 3)
    assert round(s["movement_percent"], 2) == -10.53
