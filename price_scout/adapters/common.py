from __future__ import annotations

import json
import re
from typing import Any, Iterable
from urllib.parse import urljoin

from bs4 import BeautifulSoup

from ..cleaning import normalize_text
from ..models import RawItem

TITLE_KEYS = ("title", "raw_title", "itemtitle", "goods_name", "goodsname", "item_name", "name")
ID_KEYS = ("item_id", "itemid", "nid", "auctionid", "goods_id", "goodsid", "wareid", "skuid")
URL_KEYS = ("item_url", "itemurl", "url", "auctionurl", "detail_url", "detailurl", "goods_url", "clickurl")
PRICE_KEYS = (
    "price", "view_price", "viewprice", "promotionprice", "promotion_price", "saleprice", "sale_price",
    "finalprice", "final_price", "min_group_price", "group_price", "min_normal_price", "priceshow", "price_text",
)
SALES_KEYS = (
    "realsales", "real_sales", "sold", "soldquantity", "sold_quantity", "sellcount", "sales", "volume",
    "sales_tip", "salestip", "sale_tip", "commentcount", "comment_count", "comments", "total_sold", "personnum",
)
RATING_KEYS = ("shop_score", "shopscore", "dsr", "shoprate", "shop_rating", "mall_score", "mallscore", "shopdescscore")
SHOP_KEYS = ("nick", "shopname", "shop_name", "sellername", "seller_name", "shopnick", "mall_name", "mallname", "shop", "mall", "shopInfo", "shop_info", "seller", "sellerInfo")
IMAGE_KEYS = ("pic_url", "picurl", "image", "img", "imageurl", "image_url", "thumb_url", "thumburl")


def _key_map(obj: dict[str, Any]) -> dict[str, str]:
    result: dict[str, str] = {}
    for key in obj:
        normalized = re.sub(r"[^a-z0-9]", "", str(key).lower())
        result.setdefault(normalized, key)
    return result


def direct_value(obj: dict[str, Any], keys: Iterable[str]) -> tuple[Any, str | None]:
    mapping = _key_map(obj)
    for key in keys:
        normalized = re.sub(r"[^a-z0-9]", "", key.lower())
        if normalized in mapping:
            actual = mapping[normalized]
            return obj[actual], actual
    return None, None


def walk_dicts(value: Any, max_nodes: int = 60_000) -> Iterable[dict[str, Any]]:
    stack = [value]
    visited = 0
    while stack and visited < max_nodes:
        current = stack.pop()
        visited += 1
        if isinstance(current, dict):
            yield current
            stack.extend(current.values())
        elif isinstance(current, list):
            stack.extend(current)


def extract_embedded_json(html_text: str) -> list[Any]:
    soup = BeautifulSoup(html_text or "", "html.parser")
    documents: list[Any] = []
    decoder = json.JSONDecoder()
    variable_pattern = re.compile(
        r"(?:window\.)?([A-Za-z0-9_$]*(?:INIT|STATE|DATA|rawData|pageConfig|page_config|PRELOAD)[A-Za-z0-9_$]*)\s*=",
        re.IGNORECASE,
    )
    for script in soup.find_all("script"):
        text = script.string if script.string is not None else script.get_text()
        if not text:
            continue
        stripped = text.strip()
        script_type = str(script.get("type", "")).lower()
        if "json" in script_type or stripped.startswith("{") or stripped.startswith("["):
            try:
                documents.append(json.loads(stripped))
                continue
            except (json.JSONDecodeError, ValueError):
                pass
        for match in variable_pattern.finditer(text):
            tail = text[match.end():].lstrip()
            if not tail or tail[0] not in "[{":
                continue
            try:
                parsed, _ = decoder.raw_decode(tail)
                documents.append(parsed)
            except (json.JSONDecodeError, ValueError):
                continue
    return documents


def _scalar_price_from_complex(value: Any) -> tuple[Any, str | None]:
    if isinstance(value, (int, float, str)) and not isinstance(value, bool):
        return value, None
    if isinstance(value, dict):
        inner, key = direct_value(value, ("priceText", "price_text", "promotionPrice", "price", "value", "text"))
        if isinstance(inner, (int, float, str)) and not isinstance(inner, bool):
            return inner, key
    return None, None


def _pdd_price(obj: dict[str, Any], value: Any, key: str | None) -> Any:
    normalized_key = re.sub(r"[^a-z0-9]", "", (key or "").lower())
    cent_keys = {"mingroupprice", "groupprice", "minnormalprice", "normalprice", "skuprice", "priceincents"}
    if normalized_key in cent_keys:
        if isinstance(value, (int, float)) and not isinstance(value, bool):
            return value / 100.0
        if isinstance(value, str) and re.fullmatch(r"\d+(?:\.\d+)?", value.strip()):
            return float(value.strip()) / 100.0
        return value
    if normalized_key == "price":
        goods_id, _ = direct_value(obj, ("goods_id", "goodsId"))
        if isinstance(value, int) and goods_id is not None:
            return value / 100.0
        if isinstance(value, str) and value.isdigit() and goods_id is not None and "¥" not in value:
            # PDD 接口 price 为整数分；带货币符号或小数点的展示字符串保持元。
            return int(value) / 100.0
    return value


def _nested_name(value: Any) -> Any:
    if isinstance(value, str):
        return value
    if isinstance(value, dict):
        name, _ = direct_value(value, ("title", "name", "shopName", "mall_name", "shopNameText"))
        return name
    return ""


def _rating_from_complex(value: Any) -> Any:
    if isinstance(value, (int, float, str)) and not isinstance(value, bool):
        return value
    if isinstance(value, dict):
        inner, _ = direct_value(value, ("score", "value", "rate", "rating", "dsrScore"))
        if isinstance(inner, (int, float, str)) and not isinstance(inner, bool):
            return inner
    return None


def items_from_json(data: Any, platform: str, source_page: int = 1) -> list[RawItem]:
    results: list[RawItem] = []
    base = {"jd": "https://item.jd.com", "taobao": "https://item.taobao.com", "pdd": "https://mobile.yangkeduo.com"}[platform]
    for obj in walk_dicts(data):
        title_raw, title_key = direct_value(obj, TITLE_KEYS)
        if title_raw is None or isinstance(title_raw, (dict, list)):
            continue
        title = normalize_text(title_raw)
        if len(title) < 4:
            continue

        if platform == "pdd":
            goods_id_raw, _ = direct_value(obj, ("goods_id", "goodsId"))
            item_id_raw = goods_id_raw
        elif platform == "jd":
            item_id_raw, _ = direct_value(obj, ("wareid", "sku_id", "item_id", "itemId"))
        else:
            item_id_raw, _ = direct_value(obj, ("item_id", "itemId", "nid", "auctionId"))
        item_id = str(item_id_raw).strip() if item_id_raw is not None and not isinstance(item_id_raw, (dict, list, bool)) else ""
        url_raw, _ = direct_value(obj, URL_KEYS)
        url = str(url_raw).strip() if isinstance(url_raw, str) else ""
        if url.startswith("//"):
            url = "https:" + url
        elif url.startswith("/"):
            url = urljoin(base, url)

        if not item_id and not url:
            continue
        if platform == "pdd" and not (item_id_raw is not None or "goods_id" in url or "goods.html" in url):
            continue

        price_raw, price_key = direct_value(obj, PRICE_KEYS)
        price_value, _ = _scalar_price_from_complex(price_raw)
        if price_value is None and price_raw is None:
            continue
        if platform == "pdd":
            price_value = _pdd_price(obj, price_value, price_key)

        sales_raw, _ = direct_value(obj, SALES_KEYS)
        if isinstance(sales_raw, (dict, list, bool)):
            sales_raw = None
        shop_raw, _ = direct_value(obj, SHOP_KEYS)
        shop_name = normalize_text(_nested_name(shop_raw))
        rating_raw, _ = direct_value(obj, RATING_KEYS)
        if rating_raw is None and isinstance(shop_raw, dict):
            nested_rating, _ = direct_value(shop_raw, ("score", "shopScore", "shop_score", "mall_score", "mallScore", "dsr", "avgScore"))
            rating_raw = nested_rating
        rating = _rating_from_complex(rating_raw)

        image_raw, _ = direct_value(obj, IMAGE_KEYS)
        image_url = str(image_raw) if isinstance(image_raw, str) else ""
        if image_url.startswith("//"):
            image_url = "https:" + image_url

        ad_raw, _ = direct_value(obj, ("is_ad", "isAd", "ad", "advertisement", "isAdvertise"))
        is_ad = ad_raw is True or ad_raw == 1 or isinstance(ad_raw, dict) and bool(ad_raw)
        sales_text = str(sales_raw or "")
        if "已拼" in sales_text:
            metric = "已拼件数"
        elif "人付款" in sales_text or "付款" in sales_text:
            metric = "付款人数"
        elif "评价" in sales_text or "评论" in sales_text:
            metric = "累计评价"
        else:
            metric = "销量"

        extra: dict[str, Any] = {}
        original_price, _ = direct_value(obj, ("original_price", "originalPrice", "market_price", "marketPrice", "linePrice", "underlinedPrice"))
        if original_price is not None and not isinstance(original_price, (dict, list)):
            if platform == "pdd" and not isinstance(original_price, bool):
                try:
                    extra["original_price"] = float(str(original_price)) / 100.0
                    original_price = extra["original_price"]
                except ValueError:
                    pass
            extra["original_price"] = original_price
        shop_id, _ = direct_value(obj, ("shop_id", "shopId", "mall_id", "mallId", "sellerId"))
        if shop_id is not None and not isinstance(shop_id, (dict, list)):
            extra["shop_id"] = str(shop_id)

        results.append(RawItem(
            platform=platform, title=title, price=price_value, sales=sales_raw,
            shop_rating=rating, shop_name=shop_name, url=url, item_id=item_id,
            image_url=image_url, source_page=source_page, position=len(results) + 1,
            is_ad=is_ad, sales_metric=metric, extra=extra,
        ))
    return results


def extract_embedded_items(html_text: str, platform: str, source_page: int = 1) -> list[RawItem]:
    items: list[RawItem] = []
    for document in extract_embedded_json(html_text):
        items.extend(items_from_json(document, platform, source_page))
    return items
