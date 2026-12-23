from price_scout.cleaning import (
    canonicalize_url,
    clean_records,
    normalize_text,
    parse_price,
    parse_rating,
    parse_sales,
)
from price_scout.models import RawItem


def test_parse_price_formats_and_rejections():
    assert parse_price("¥1,299.00")[0] == 1299.0
    assert parse_price("券后 ¥169.50 原价 ¥299")[0] == 169.5
    price, note = parse_price("199-299")
    assert price == 199 and "区间" in note
    assert parse_price(0.1)[0] == 0.1
    for bad in (None, True, "", "¥--", "0", -1, float("nan"), float("inf"), 20_000_000):
        assert parse_price(bad)[0] is None


def test_parse_sales_units_and_metrics():
    assert parse_sales("2.5万+人付款") == 25000
    assert parse_sales("已拼 1.2万件") == 12000
    assert parse_sales("3千+") == 3000
    assert parse_sales("8,600") == 8600
    assert parse_sales(0) == 0
    assert parse_sales(None) is None
    assert parse_sales("暂无") is None


def test_parse_rating_never_confuses_good_rate_percentage():
    assert parse_rating("4.9分") == 4.9
    assert parse_rating(5) == 5.0
    assert parse_rating("98%") is None
    assert parse_rating("好评率 99%") is None
    assert parse_rating("5.6") is None
    assert parse_rating(0) is None
    assert parse_rating("无评分") is None


def test_normalize_and_canonical_url_tracking_removed():
    assert normalize_text("<span>索尼&nbsp;WH</span>\u200b 1000") == "索尼 WH 1000"
    url = canonicalize_url("//item.jd.com/123456789012.html?spm=a&utm_source=b#frag", "jd", "123456789012")
    assert url == "https://item.jd.com/123456789012.html"
    assert canonicalize_url("", "pdd", "987654") == "https://mobile.yangkeduo.com/goods.html?goods_id=987654"
    assert canonicalize_url("javascript:alert(1)", "jd", "") == ""
    assert canonicalize_url("https://item.taobao.com/item.htm?id=42&spm=x&foo=1", "taobao", "") == "https://item.taobao.com/item.htm?id=42"


def test_clean_dedupe_preserves_cross_platform_offers_and_sorts():
    raw = [
        RawItem("jd", "测试耳机 A", "¥399.00", "1.2万+", None, "店A", "https://item.jd.com/10000001.html?spm=1", "10000001", source_page=1, sales_metric="累计评价"),
        RawItem("jd", "测试耳机 A 活动装", "¥379.00", "1.2万+", "4.8", "店A", "https://item.jd.com/10000001.html", "10000001", source_page=2, sales_metric="累计评价"),
        RawItem("taobao", "测试耳机 A", "券后¥389", "9000人付款", "4.9", "旗舰店B", "https://item.taobao.com/item.htm?id=20000002", "20000002", sales_metric="付款人数"),
        RawItem("pdd", "测试耳机 C", "299", "已拼 3千件", "4.7", "店C", "", "30000003", sales_metric="已拼件数"),
        RawItem("jd", "坏价格", "0", "99", 4.9),
        RawItem("pdd", "推广商品", "9.9", "10万+", 4.9, is_ad=True),
    ]
    products, stats = clean_records(raw, source_mode="demo", collected_at="2026-12-23T10:00:00+00:00")
    assert [p.price for p in products] == [299.0, 379.0, 389.0]
    jd = [p for p in products if p.platform == "jd"][0]
    assert jd.merged_duplicates == 1
    assert jd.shop_rating == 4.8
    assert jd.sales == 12000 and jd.sales_metric == "累计评价"
    assert any("较低值" in note for note in jd.quality_notes)
    assert stats["raw_count"] == 6
    assert stats["duplicate_count"] == 1
    assert stats["invalid_count"] == 1
    assert stats["filtered_count"] == 1
    assert stats["final_count"] == 3
    assert len(stats["removed_examples"]) == 2


def test_invalid_rating_degrades_field_without_dropping_item():
    products, stats = clean_records([
        RawItem("jd", "完整商品标题 1", "100", "50", "5.9", "店铺", item_id="11111"),
        RawItem("jd", "完整商品标题 2", "200", "50", None, "店铺", item_id="22222"),
    ])
    assert stats["final_count"] == 2
    bad_rating = [p for p in products if p.price == 100][0]
    assert bad_rating.shop_rating is None
    assert bad_rating.quality_notes


def test_dedupe_fallback_without_item_id():
    products, stats = clean_records([
        {"platform": "taobao", "title": "无编号商品 标准版", "price": "199", "shop_name": "演示店"},
        {"platform": "taobao", "title": "无编号商品 标准版", "price": "198", "shop_name": "演示店"},
    ])
    assert len(products) == 1 and products[0].price == 198 and stats["duplicate_count"] == 1
