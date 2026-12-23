from __future__ import annotations

import hashlib
import html
import math
import re
import unicodedata
from dataclasses import asdict
from typing import Any
from urllib.parse import parse_qs, urlencode, urljoin, urlparse, urlunparse

from .models import PLATFORMS, Product, RawItem

ZERO_WIDTH_RE = re.compile(r"[\u200b-\u200d\ufeff]")
TAG_RE = re.compile(r"<[^>]+>")
NUMBER_RE = re.compile(r"(?<![\d.])(\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?)(?![\d.])")
RATING_RE = re.compile(r"(?<!\d)([1-9](?:\.\d+)?|0\.\d+)(?!\d)")
TRACKING_QUERY_KEYS = {
    "spm", "scm", "pvid", "from", "source", "src", "ref", "ref_", "clickid", "cu",
    "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "_request_from",
}


def normalize_text(value: Any) -> str:
    if value is None:
        return ""
    text = html.unescape(str(value))
    text = TAG_RE.sub(" ", text)
    text = unicodedata.normalize("NFKC", text)
    text = ZERO_WIDTH_RE.sub("", text)
    return re.sub(r"\s+", " ", text).strip()


def comparable_text(value: Any) -> str:
    return re.sub(r"[\s\-_·|，,。.:：;；!！?？【】\[\]()（）()]+", "", normalize_text(value).lower())


def raw_display(value: Any) -> str | int | float | None:
    if value is None or isinstance(value, (int, float, str)):
        return value
    return str(value)


def parse_price(value: Any) -> tuple[float | None, str | None]:
    if value is None or isinstance(value, bool):
        return None, "价格缺失或不是有效数值"
    if isinstance(value, (int, float)):
        number = float(value)
        note = None
    else:
        text = normalize_text(value).replace("￥", "").replace("¥", "")
        if not text or text.lower() in {"none", "null", "nan", "-", "--"}:
            return None, "价格缺失"
        if re.search(r"(\d+(?:\.\d+)?)\s*[-~～至]\s*(\d+(?:\.\d+)?)", text):
            preferred = re.search(r"(?:券后|到手价?|活动价|拼单价|预估到手)\D{0,6}(\d+(?:\.\d+)?)", text)
            match = preferred or NUMBER_RE.search(text)
            note = "展示价为区间起售价"
        else:
            preferred = re.search(r"(?:券后|到手价?|活动价|拼单价|预估到手)\D{0,6}(\d[\d,]*(?:\.\d+)?)", text)
            match = preferred or NUMBER_RE.search(text)
            note = None
        if not match:
            return None, f"无法解析价格：{text[:30]}"
        token = match.group(1) if preferred and match.lastindex else match.group(0)
        try:
            number = float(str(token).replace(",", ""))
        except ValueError:
            return None, "价格数值转换失败"
    if not math.isfinite(number) or number <= 0:
        return None, f"价格超出合理范围：{number:g}"
    if number > 10_000_000:
        return None, f"价格异常偏高：{number:g}"
    return round(number + 1e-9, 2), note


def parse_sales(value: Any) -> int | None:
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, (int, float)):
        number = float(value)
        return int(number) if math.isfinite(number) and 0 <= number <= 10_000_000_000 else None
    text = normalize_text(value).replace(",", "").lower()
    if not text or text in {"-", "--", "暂无", "none", "null"}:
        return None
    match = re.search(r"(\d+(?:\.\d+)?)\s*(万|w|千|k)?", text)
    if not match:
        return None
    multiplier = {"万": 10_000, "w": 10_000, "千": 1_000, "k": 1_000, None: 1}[match.group(2)]
    number = float(match.group(1)) * multiplier
    if number > 10_000_000_000:
        return None
    return int(number)


def format_compact_number(value: int | None) -> str:
    if value is None:
        return "暂无公开数据"
    if value >= 100_000_000:
        return f"{value / 100_000_000:.1f}亿".replace(".0亿", "亿")
    if value >= 10_000:
        return f"{value / 10_000:.1f}万".replace(".0万", "万") + "+"
    if value >= 1_000:
        return f"{value:,}+"
    return str(value)


def parse_rating(value: Any) -> float | None:
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, str):
        text = normalize_text(value)
        if "%" in text or "好评率" in text or not text:
            return None
        match = RATING_RE.search(text)
        if not match:
            return None
        number = float(match.group(1))
    elif isinstance(value, (int, float)):
        number = float(value)
    else:
        return None
    if not math.isfinite(number) or number <= 0 or number > 5.0:
        return None
    return round(number, 2)


def extract_item_id(url: str, platform: str) -> str:
    if not url:
        return ""
    parsed = urlparse(url)
    query = parse_qs(parsed.query)
    keys = {"jd": ("skuId", "wareId"), "taobao": ("id", "itemId"), "pdd": ("goods_id", "goodsId")}.get(platform, ("id",))
    for key in keys:
        if query.get(key) and query[key][0].isdigit():
            return query[key][0]
    if platform == "jd":
        match = re.search(r"/(\d{5,})(?:\.html)?(?:$|/)", parsed.path)
    elif platform == "pdd":
        match = re.search(r"/goods(?:2)?[/_-]?(\d+)(?:\.html)?", parsed.path)
    else:
        match = re.search(r"/(?:item|auction)[/_-]?(\d+)", parsed.path)
    return match.group(1) if match else ""


def canonicalize_url(raw_url: Any, platform: str, item_id: str = "") -> str:
    base_url = PLATFORMS.get(platform, PLATFORMS["jd"])["base_url"]
    text = html.unescape(str(raw_url or "")).strip()
    if text.startswith("//"):
        text = "https:" + text
    if text.startswith("/"):
        text = urljoin(base_url, text)
    item_id = str(item_id or extract_item_id(text, platform) or "").strip()

    if item_id.isdigit():
        if platform == "jd":
            return f"https://item.jd.com/{item_id}.html"
        if platform == "pdd":
            return f"https://mobile.yangkeduo.com/goods.html?goods_id={item_id}"
        if platform == "taobao":
            host = urlparse(text).netloc.lower()
            target_host = "detail.tmall.com" if "tmall" in host else "item.taobao.com"
            return f"https://{target_host}/item.htm?id={item_id}"

    if not text:
        return ""
    try:
        parsed = urlparse(text)
    except ValueError:
        return ""
    if parsed.scheme not in {"http", "https"} or not parsed.netloc:
        return ""
    clean_query = []
    for key, values in parse_qs(parsed.query, keep_blank_values=False).items():
        lower = key.lower()
        if lower in TRACKING_QUERY_KEYS or lower.startswith("utm_"):
            continue
        for value in values:
            clean_query.append((key, value))
    return urlunparse((parsed.scheme.lower(), parsed.netloc.lower(), parsed.path, "", urlencode(sorted(clean_query)), ""))


def _coerce_raw(item: RawItem | dict[str, Any]) -> RawItem:
    if isinstance(item, RawItem):
        return item
    known = {field for field in RawItem.__dataclass_fields__}
    return RawItem(**{key: value for key, value in item.items() if key in known})


def _original_price(item: RawItem) -> float | None:
    value = item.extra.get("original_price") if isinstance(item.extra, dict) else None
    number, _ = parse_price(value)
    return number


def _dedupe_identity(product: Product) -> str:
    if product.item_id:
        return f"{product.platform}:id:{product.item_id}"
    if product.url:
        return f"{product.platform}:url:{product.url}"
    digest = hashlib.sha1(
        f"{product.platform}|{comparable_text(product.title)}|{comparable_text(product.shop_name)}".encode("utf-8")
    ).hexdigest()[:16]
    return f"{product.platform}:text:{digest}"


def _merge_duplicate(winner: Product, candidate: Product) -> None:
    winner.merged_duplicates += 1
    winner.quality_notes.append(f"合并 {candidate.merged_duplicates + 1} 条同源重复记录")
    winner.quality_notes = list(dict.fromkeys(winner.quality_notes))[-3:]
    if candidate.price < winner.price:
        winner.quality_notes.append(f"同源重复报价取较低值（原记录 ¥{winner.price:.2f}）")
        winner.price = candidate.price
    for attr in ("shop_rating", "sales", "shop_name"):
        if getattr(winner, attr) in (None, "") and getattr(candidate, attr) not in (None, ""):
            setattr(winner, attr, getattr(candidate, attr))
    if winner.sales is not None and not winner.sales_text.startswith("暂无"):
        winner.sales_text = format_compact_number(winner.sales)


def clean_records(
    raw_items: list[RawItem | dict[str, Any]],
    source_mode: str = "demo",
    collected_at: str = "",
) -> tuple[list[Product], dict[str, Any]]:
    products: list[Product] = []
    index_by_identity: dict[str, int] = {}
    duplicate_count = 0
    invalid_count = 0
    filtered_count = 0
    removed_examples: list[dict[str, Any]] = []

    for raw_value in raw_items:
        item = _coerce_raw(raw_value)
        title = normalize_text(item.title)
        price, price_note = parse_price(item.price)
        url = canonicalize_url(item.url, item.platform, item.item_id)
        item_id = str(item.item_id or extract_item_id(url, item.platform) or "").strip()
        shop_name = normalize_text(item.shop_name)

        reason = None
        category = ""
        if item.is_ad or (isinstance(item.extra, dict) and item.extra.get("sponsored")):
            reason = "广告/推广位，不参与自然商品排序"
            category = "filtered"
        elif not title or len(comparable_text(title)) < 2:
            reason = "商品标题缺失或过短"
            category = "invalid"
        elif price is None:
            reason = price_note or "价格无效"
            category = "invalid"

        if reason:
            if category == "filtered":
                filtered_count += 1
            else:
                invalid_count += 1
            if len(removed_examples) < 15:
                removed_examples.append({
                    "platform": item.platform,
                    "title": title or "(无标题)",
                    "raw_price": raw_display(item.price),
                    "reason": reason,
                    "category": category,
                    "source_page": item.source_page,
                })
            continue

        rating = parse_rating(item.shop_rating)
        sales = parse_sales(item.sales)
        notes: list[str] = []
        if price_note:
            notes.append(price_note)
        if item.shop_rating not in (None, "") and rating is None:
            notes.append("原始店铺评分缺失或超出 0–5 分口径，未纳入评分维度")
        elif rating is None:
            notes.append("公开页面未提供可核验的店铺评分")
        if item.sales not in (None, "") and sales is None and "暂无" not in str(item.sales):
            notes.append("原始销量/评价字段无法解析")
        if shop_name == "":
            shop_name = "店铺信息未公开"

        sales_metric = normalize_text(item.sales_metric) or "销量"
        product = Product(
            item_key="",
            platform=item.platform,
            item_id=item_id,
            title=title,
            price=price,
            original_price=_original_price(item),
            sales=sales,
            sales_text=format_compact_number(sales),
            sales_metric=sales_metric,
            shop_rating=rating,
            shop_name=shop_name,
            url=url,
            source_page=int(item.source_page or 1),
            position=int(item.position or 0),
            source_mode=source_mode,
            collected_at=collected_at,
            raw_price=raw_display(item.price),
            raw_sales=raw_display(item.sales),
            raw_shop_rating=raw_display(item.shop_rating),
            quality_notes=notes,
        )
        identity = _dedupe_identity(product)
        product.item_key = identity
        if identity in index_by_identity:
            duplicate_count += 1
            winner = products[index_by_identity[identity]]
            _merge_duplicate(winner, product)
        else:
            index_by_identity[identity] = len(products)
            products.append(product)

    products.sort(key=lambda p: (p.price, -(p.shop_rating or 0), -(p.sales or 0), p.platform, p.title))
    stats = {
        "raw_count": len(raw_items),
        "valid_unique_count": len(products),
        "duplicate_count": duplicate_count,
        "invalid_count": invalid_count,
        "filtered_count": filtered_count,
        "final_count": len(products),
        "removed_examples": removed_examples,
        "pipeline": [
            {"stage": "原始采集", "count": len(raw_items), "detail": "保留原始字符串、来源页与商品链接"},
            {"stage": "剔除异常/推广", "count": len(raw_items) - invalid_count - filtered_count, "detail": f"无效价格或标题 {invalid_count} 条，推广位 {filtered_count} 条"},
            {"stage": "同源去重", "count": len(products), "detail": f"按平台+商品ID（缺失时按规范链接）合并 {duplicate_count} 条"},
            {"stage": "价格升序输出", "count": len(products), "detail": "不同平台、不同店铺的独立报价保留用于横向对比"},
        ],
    }
    return products, stats


def product_to_dict(product: Product) -> dict[str, Any]:
    return asdict(product)
