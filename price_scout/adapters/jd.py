from __future__ import annotations

import re
from typing import Any
from urllib.parse import urljoin

from bs4 import BeautifulSoup

from ..cleaning import parse_price, parse_rating, normalize_text
from ..models import RawItem
from .base import BaseAdapter


class JDAdapter(BaseAdapter):
    code = "jd"
    name = "京东"

    def build_search_url(self, keyword: str, page: int = 1) -> str:
        from urllib.parse import quote
        offset = max(0, (page - 1) * 60 + 1)
        return f"https://search.jd.com/Search?keyword={quote(keyword)}&enc=utf-8&page={page}&s={offset}"

    def parse_html(self, html_text: str, source_page: int = 1) -> list[RawItem]:
        soup = BeautifulSoup(html_text or "", "html.parser")
        nodes = soup.select("li.gl-item[data-sku], li[data-sku], .gl-item[data-sku]")
        results: list[RawItem] = []
        seen: set[str] = set()
        for node in nodes:
            sku = str(node.get("data-sku") or node.get("data-skuid") or "").strip()
            if not sku or sku in seen:
                continue
            title_node = node.select_one(".p-name em, .p-name a, a.p-name, [title]") or node.select_one(".p-name")
            title = normalize_text(title_node.get_text(" ", strip=True) if title_node else node.get("data-title", ""))
            if not title and title_node and title_node.get("title"):
                title = normalize_text(title_node["title"])
            if not title:
                continue
            seen.add(sku)

            price_node = node.select_one(".p-price i, .p-price strong, .p-price")
            price_text = price_node.get_text("", strip=True) if price_node else ""
            data_price = node.get("data-price")
            price: Any = data_price or price_text or None

            commit_node = node.select_one(".p-commit a, .p-commit strong, [data-commit-num]")
            sales_raw = commit_node.get_text(" ", strip=True) if commit_node else node.get("data-commit-num")

            shop_node = node.select_one(".p-shop a, .p-shopnum a, a.curr-shop, [data-shopid]")
            shop_name = normalize_text(shop_node.get_text(" ", strip=True)) if shop_node else ""
            shop_id = ""
            if shop_node:
                shop_id = str(shop_node.get("data-shopid") or shop_node.get("data-shop") or "")
            shop_id = shop_id or str(node.get("data-shopid") or "")

            rating_raw = node.get("data-shop-score") or node.get("data-shopscore")
            if not rating_raw:
                score_node = node.select_one(".shop-score, .jd-shop-score, [data-score-type='shop']")
                rating_raw = score_node.get_text(" ", strip=True) if score_node else None

            link_node = node.select_one(".p-name a[href], a[href*='item.jd.com'], a[href*='//item.jd.com']")
            href = link_node.get("href", "") if link_node else ""
            url = urljoin("https://item.jd.com", str(href)) if href else f"https://item.jd.com/{sku}.html"

            classes = " ".join(node.get("class", [])).lower()
            is_ad = bool(node.get("data-ad")) or "ad" in classes.split() or "sponsored" in classes
            results.append(RawItem(
                platform=self.code, title=title, price=price, sales=sales_raw,
                shop_rating=rating_raw, shop_name=shop_name, url=url, item_id=sku,
                source_page=source_page, position=len(results) + 1, is_ad=is_ad,
                sales_metric="累计评价", extra={"shop_id": shop_id} if shop_id else {},
            ))
        return results

    def fetch_sku_prices(self, sku_ids: list[str]) -> dict[str, float]:
        prices: dict[str, float] = {}
        unique_ids = list(dict.fromkeys(str(s) for s in sku_ids if str(s).isdigit()))
        for start in range(0, len(unique_ids), 50):
            chunk = unique_ids[start:start + 50]
            if not chunk:
                continue
            params = {"skuIds": ",".join(f"J_{sku}" for sku in chunk)}
            self.request_count += 1
            try:
                response = self.session.get(
                    "https://p.3.cn/prices/mgets",
                    params=params,
                    headers={"Referer": "https://search.jd.com/"},
                    timeout=self.timeout,
                )
                if int(getattr(response, "status_code", 200)) >= 400:
                    continue
                payload = response.json()
            except Exception:
                continue
            if not isinstance(payload, list):
                continue
            for entry in payload:
                if not isinstance(entry, dict):
                    continue
                sku = str(entry.get("id", "")).removeprefix("J_")
                price, _ = parse_price(entry.get("p") or entry.get("op") or entry.get("m"))
                if sku and price is not None:
                    prices[sku] = price
        return prices

    def _postprocess(self, items: list[RawItem]) -> list[RawItem]:
        # 搜索页价格常由异步接口填充；缺失时才批量补查 p.3.cn 价格接口，避免重复请求。
        missing_ids = [item.item_id for item in items if parse_price(item.price)[0] is None and item.item_id]
        if missing_ids:
            prices = self.fetch_sku_prices(missing_ids)
            for item in items:
                if item.item_id in prices:
                    item.extra["search_price"] = item.price
                    item.price = f"¥{prices[item.item_id]:.2f}"

        if self.enrich:
            self._enrich_shop_ratings(items)
        return items

    def _enrich_shop_ratings(self, items: list[RawItem]) -> None:
        score_pattern = re.compile(r'"(?:commentScore|shopScore|avgCommentScore|serviceScore)"\s*:\s*"?(\d(?:\.\d+)?)"?')
        attempts = 0
        for item in items:
            if parse_rating(item.shop_rating) is not None or not item.url or attempts >= 8:
                continue
            attempts += 1
            try:
                detail_html = self._get_text(item.url, referer=self.last_url or "https://www.jd.com/")
            except Exception:
                continue
            match = score_pattern.search(detail_html)
            if match:
                item.shop_rating = match.group(1)
            self.sleeper(min(self.delay, 1.0))
