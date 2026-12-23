from __future__ import annotations

import re
from urllib.parse import quote, urljoin

from bs4 import BeautifulSoup

from ..cleaning import normalize_text
from ..models import RawItem
from .base import BaseAdapter


class TaobaoAdapter(BaseAdapter):
    code = "taobao"
    name = "淘宝/天猫"

    def build_search_url(self, keyword: str, page: int = 1) -> str:
        offset = max(0, (page - 1) * 44)
        return f"https://s.taobao.com/search?q={quote(keyword)}&page={page}&s={offset}&tab=all"

    def parse_html(self, html_text: str, source_page: int = 1) -> list[RawItem]:
        soup = BeautifulSoup(html_text or "", "html.parser")
        results: list[RawItem] = []
        seen_urls: set[str] = set()

        # 新版前端卡片类名经常变动，优先从商品详情链接向上定位卡片容器。
        anchors = soup.select('a[href*="item.taobao.com"], a[href*="detail.tmall.com"], a[href*="//item.taobao"], a[id*="item"]')
        for anchor in anchors:
            href = str(anchor.get("href") or "").strip()
            if not href or href.startswith("javascript:"):
                continue
            url = urljoin("https://item.taobao.com", href)
            id_match = re.search(r"[?&]id=(\d+)", url)
            item_id = id_match.group(1) if id_match else ""
            identity = item_id or url.split("&")[0]
            if identity in seen_urls:
                continue

            card = anchor
            for _ in range(5):
                text = card.get_text(" ", strip=True)
                if len(text) >= 24 and (("¥" in text) or ("￥" in text) or re.search(r"\d+\.\d{1,2}", text)):
                    break
                if card.parent is None:
                    break
                card = card.parent
            text = normalize_text(card.get_text(" ", strip=True))
            explicit_title = normalize_text(anchor.get("title"))
            anchor_text = normalize_text(anchor.get_text(" ", strip=True))
            lines = [line.strip() for line in card.get_text("\n", strip=True).splitlines() if len(line.strip()) >= 6]
            informative = [
                line for line in lines
                if not re.fullmatch(r"(?:券后|到手价?|¥|￥)?\s*[\d.,]+\s*(?:万|人付款|人收货|件已售|\+)?", line)
                and not re.search(r"付款|已售|人收货", line)
            ]
            if len(explicit_title) >= 6:
                title = explicit_title
            elif len(anchor_text) >= 8 and re.search(r"[\u4e00-\u9fffA-Za-z]{4}", anchor_text) and not re.fullmatch(r"(?:券后)?[¥￥\d.,]+", anchor_text):
                title = anchor_text
            else:
                title = max(informative or lines, key=len, default="")
            if len(title) < 4 or len(title) > 240:
                continue

            price_match = re.search(r"(?:¥|￥)\s*(\d[\d,]*(?:\.\d+)?)", text)
            price = f"¥{price_match.group(1)}" if price_match else None
            sales_match = re.search(r"([\d.,]+\s*(?:万|w)?\+?(?:人付款|人收货|人已买|件已售)?)", text, re.IGNORECASE)
            sales = sales_match.group(1) if sales_match and re.search(r"付款|已售|销量|人", sales_match.group(0)) else None
            if sales is None:
                sales_match = re.search(r"(\d+(?:\.\d+)?万?\+?)\s*人付款", text)
                sales = sales_match.group(1) + "人付款" if sales_match else None

            shop_name = ""
            shop_node = card.select_one('a[href*="shop"], [class*="shopName"], [class*="shop-name"]')
            if shop_node:
                shop_name = normalize_text(shop_node.get_text(" ", strip=True))
            rating_match = re.search(r"(?:店铺评分|描述相符|DSR)\s*[:：]?\s*([1-5](?:\.\d+)?)", text)
            rating = rating_match.group(1) if rating_match else None

            seen_urls.add(identity)
            results.append(RawItem(
                platform=self.code, title=title, price=price, sales=sales, shop_rating=rating,
                shop_name=shop_name, url=url, item_id=item_id, source_page=source_page,
                position=len(results) + 1, is_ad="广告" == title[:2], sales_metric="付款人数",
            ))
        return results
