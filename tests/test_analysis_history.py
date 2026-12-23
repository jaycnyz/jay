from datetime import datetime, timedelta, timezone

from price_scout.analysis import annotate_items
from price_scout.cleaning import clean_records
from price_scout.history import HistoryStore
from price_scout.models import RawItem


def _products(rows):
    items, _ = clean_records([RawItem(**row) for row in rows], source_mode="live")
    return items


def test_value_score_prefers_lower_price_when_other_features_equal():
    items = _products([
        {"platform": "jd", "title": "商品低价", "price": 100, "sales": 1000, "shop_rating": 4.8, "item_id": "1"},
        {"platform": "jd", "title": "商品价格高", "price": 200, "sales": 1000, "shop_rating": 4.8, "item_id": "2"},
    ])
    result = annotate_items(items)
    assert items[0].value_score > items[1].value_score
    assert result["recommendations"][0].price == 100
    assert "当前最低价" in items[0].badges
    assert abs(sum(result["score_model"]["active_weights"].values()) - 1.0) < 0.002


def test_missing_dimensions_imputed_for_scoring_not_display():
    items = _products([
        {"platform": "jd", "title": "商品一", "price": 100, "sales": 1000, "shop_rating": 4.9, "item_id": "1"},
        {"platform": "jd", "title": "商品二", "price": 150, "sales": 2000, "shop_rating": None, "item_id": "2"},
        {"platform": "jd", "title": "商品三", "price": 200, "sales": 500, "shop_rating": 4.6, "item_id": "3"},
    ])
    result = annotate_items(items)
    missing = [p for p in items if p.shop_rating is None][0]
    assert missing.shop_rating is None  # 展示字段不伪造
    assert "shop_rating" in missing.imputed_fields
    assert result["score_model"]["imputed_count"] == 1
    assert len(result["default_compare_keys"]) == 1  # 同平台只取一个默认最低价


def test_missing_whole_column_removes_weight_and_equal_prices_safe():
    items = _products([
        {"platform": "pdd", "title": "商品一", "price": 99, "sales": 10, "shop_rating": None, "item_id": "1"},
        {"platform": "pdd", "title": "商品二", "price": 99, "sales": 20, "shop_rating": None, "item_id": "2"},
    ])
    result = annotate_items(items)
    assert "shop_rating" not in result["score_model"]["active_weights"]
    assert all(0 <= p.value_score <= 100 for p in items)


def test_history_mode_isolation_and_daily_latest_observation():
    store = HistoryStore(":memory:")
    try:
        today = datetime.now(timezone.utc).date().isoformat()
        raw = [RawItem("jd", "同款商品", 100, "100", 4.8, item_id="same-1")]
        items, _ = clean_records(raw, "live")
        store.record_run("live-old", "测试关键词", "live", items, f"{today}T00:00:00+00:00")
        items[0].price = 88
        store.record_run("live-new", "测试关键词", "live", items, f"{today}T23:59:00+00:00")
        demo_items, _ = clean_records([RawItem("jd", "同款商品", 30, "100", 4.8, item_id="same-1")], "demo")
        store.record_run("demo-run", "测试关键词", "demo", demo_items, f"{today}T12:00:00+00:00")

        live_trend = store.build_trend("测试关键词", "live", ["jd"], days=14)
        demo_trend = store.build_trend("测试关键词", "demo", ["jd"], days=14)
        assert live_trend["overall_min"] == [88.0]
        assert not live_trend["contains_simulated_history"]
        assert demo_trend["overall_min"] == [30.0]
        assert demo_trend["contains_simulated_history"]
    finally:
        store.close()


def test_demo_seed_history_produces_14_day_series_and_is_idempotent():
    store = HistoryStore(":memory:")
    try:
        items, _ = clean_records([
            RawItem("jd", "耳机一", 100, "100", 4.8, item_id="1"),
            RawItem("taobao", "耳机二", 120, "200", 4.7, item_id="2"),
        ], "demo")
        assert store.seed_demo_history("种子词", items, days=14)
        assert not store.seed_demo_history("种子词", items, days=14)
        today = datetime.now(timezone.utc).isoformat(timespec="seconds")
        store.record_run("today-run", "种子词", "demo", items, today)
        trend = store.build_trend("种子词", "demo", ["jd", "taobao"], days=14)
        assert len(trend["dates"]) == 14
        assert trend["point_days"] == 14
        assert all(value is not None for value in trend["series"][0]["data"])
        assert trend["contains_simulated_history"]
    finally:
        store.close()
