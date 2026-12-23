from __future__ import annotations

import re
from urllib.parse import quote, urljoin

from bs4 import BeautifulSoup

from ..cleaning import normalize_text
from ..models import RawItem
from .base import BaseAdapter


class PDDAdapter(BaseAdapter):
    code = "pdd"
    name = "拼多多"

    def build_search_url(self, keyword: str, page: int = 1) -> str:
        return f"https://mobile.yangkeduo.com/search_result.html?search_key={quote(keyword)}&page={page}"

    def parse_html(self, html_text: str, source_page: int = 1) -> list[RawItem]:
        soup = BeautifulSoup(html_text or "", "html.parser")
        results: list[RawItem] = []
        seen: set[str] = set()

        anchors = soup.select('a[href*="goods_id="], a[href*="goods.html"], a[href*="goods2.html"]')
        for anchor in anchors:
            href = str(anchor.get("href") or "")
            url = urljoin("https://mobile.yangkeduo.com", href)
            id_match = re.search(r"[?&]goods_id=(\d+)", url)
            item_id = id_match.group(1) if id_match else ""
            identity = item_id or url
            if identity in seen:
                continue

            card = anchor
            for _ in range(5):
                text = card.get_text(" ", strip=True)
                if "已拼" in text or "¥" in text or "￥" in text:
                    break
                if card.parent is None:
                    break
                card = card.parent
            full_text = normalize_text(card.get_text(" ", strip=True))
            title = normalize_text(anchor.get("title") or "")
            lines = [x.strip() for x in card.get_text("\n", strip=True).splitlines() if len(x.strip()) >= 6]
            informative = [x for x in lines if "已拼" not in x and not re.fullmatch(r"(?:券后)?[¥￥\d.,]+", x)]
            if len(title) < 6:
                title = max(informative or lines, key=len, default="")
            if not title or len(title) > 240:
                continue
            price_match = re.search(r"(?:¥|￥)\s*(\d+(?:\.\d+)?)", full_text)
            sales_match = re.search(r"(已拼\s*[\d.,]+\s*(?:万)?\+?\s*件?|[\d.,]+\s*万?\+?\s*人付款)", full_text)
            shop_node = card.select_one('[class*="mall"], [class*="shop"]')
            shop_name = normalize_text(shop_node.get_text(" ", strip=True)) if shop_node else ""
            seen.add(identity)
            results.append(RawItem(
                platform=self.code, title=title, price=price_match.group(1) if price_match else None,
                sales=sales_match.group(1) if sales_match else None, shop_rating=None,
                shop_name=shop_name, url=url, item_id=item_id, source_page=source_page,
                position=len(results) + 1, sales_metric="已拼件数",
            ))
        return results
