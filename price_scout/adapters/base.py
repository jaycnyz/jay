from __future__ import annotations

import os
import time
from abc import ABC, abstractmethod
from typing import Any, Callable
from urllib.parse import urlparse

import requests

from ..models import PlatformFetchResult, RawItem
from .common import extract_embedded_items, items_from_json


class CollectorError(Exception):
    def __init__(self, code: str, message: str, suggestion: str = ""):
        super().__init__(message)
        self.code = code
        self.message = message
        self.suggestion = suggestion
        self.partial_items: list[RawItem] = []


LOGIN_HOST_PARTS = ("passport.jd.com", "login.taobao.com", "login.tmall.com", "login.yangkeduo.com")
LOGIN_TEXT_MARKERS = ("请先登录后查看", "登录后查看搜索结果", "立即登录后查看", "安全登录")
ANTI_BOT_MARKERS = (
    "请完成安全验证", "滑动验证", "滑块验证", "验证码校验", "访问过于频繁", "访问行为异常",
    "网络繁忙，请稍后再试", "当前访问人数过多", "操作过于频繁，请稍后再试",
)


def detect_access_issue(url: str, text: str) -> tuple[str, str] | None:
    host = urlparse(url or "").netloc.lower()
    path = urlparse(url or "").path.lower()
    if any(part in host for part in LOGIN_HOST_PARTS) or path.startswith("/login"):
        return "login_required", "平台跳转到了登录页，当前会话未登录或 Cookie 已失效"
    sample = (text or "")[:500_000]
    for marker in LOGIN_TEXT_MARKERS:
        if marker in sample:
            return "login_required", f"页面提示需要登录（命中：{marker}）"
    for marker in ANTI_BOT_MARKERS:
        if marker in sample:
            return "anti_bot", f"平台触发了风控/验证码（命中：{marker}）"
    return None


class BaseAdapter(ABC):
    code: str = ""
    name: str = ""
    cookie_domain: str = ""

    def __init__(self, session: Any | None = None, sleeper: Callable[[float], None] = time.sleep):
        self.session = session or requests.Session()
        self.sleeper = sleeper
        self.timeout = 12.0
        self.delay = 0.8
        self.request_count = 0
        self.last_url = ""
        self.enrich = False
        self._install_default_headers()

    def _install_default_headers(self) -> None:
        if hasattr(self.session, "headers") and hasattr(self.session.headers, "update"):
            self.session.headers.update({
                "User-Agent": (
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                ),
                "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.7",
                "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,*/*;q=0.8",
                "Cache-Control": "no-cache",
            })

    @property
    def cookie_env_name(self) -> str:
        return f"PRICE_SCOUT_{self.code.upper()}_COOKIE"

    def cookie_header(self) -> str:
        return os.environ.get(self.cookie_env_name) or os.environ.get(f"{self.code.upper()}_COOKIE", "")

    @abstractmethod
    def build_search_url(self, keyword: str, page: int = 1) -> str:
        raise NotImplementedError

    @abstractmethod
    def parse_html(self, html_text: str, source_page: int = 1) -> list[RawItem]:
        raise NotImplementedError

    def extract_response_items(self, data: Any, source_page: int = 1) -> list[RawItem]:
        return items_from_json(data, self.code, source_page)

    def _get_text(self, url: str, params: dict[str, Any] | None = None, referer: str = "") -> str:
        headers: dict[str, str] = {}
        cookie = self.cookie_header()
        if cookie:
            headers["Cookie"] = cookie
        if referer:
            headers["Referer"] = referer
        elif self.last_url:
            headers["Referer"] = self.last_url

        for attempt in range(3):
            self.request_count += 1
            try:
                response = self.session.get(url, params=params, headers=headers, timeout=self.timeout, allow_redirects=True)
            except requests.RequestException as exc:
                if attempt < 2:
                    self.sleeper(min(2 ** attempt, 3))
                    continue
                raise CollectorError("network_error", f"网络请求失败：{type(exc).__name__}: {str(exc)[:120]}", "检查网络、代理或稍后重试") from exc

            self.last_url = str(getattr(response, "url", url) or url)
            status_code = int(getattr(response, "status_code", 200) or 200)
            if status_code in {429, 500, 502, 503, 504} and attempt < 2:
                retry_after = getattr(response, "headers", {}).get("Retry-After", "") if hasattr(getattr(response, "headers", {}), "get") else ""
                try:
                    wait_seconds = min(float(retry_after), 5.0) if retry_after else 1.5 * (attempt + 1)
                except ValueError:
                    wait_seconds = 1.5 * (attempt + 1)
                self.sleeper(max(wait_seconds, self.delay))
                continue
            if status_code in {401,}:
                raise CollectorError("login_required", f"HTTP {status_code}：需要登录凭证", "设置平台 Cookie 或改用已登录的浏览器配置")
            if status_code in {403, 412, 418, 429}:
                raise CollectorError("anti_bot", f"HTTP {status_code}：平台拒绝自动访问或触发限流", "降低频率，使用本人登录态的 browser 通道；勿高频重试")
            if status_code >= 400:
                raise CollectorError("http_error", f"平台返回 HTTP {status_code}")

            text = getattr(response, "text", "") or ""
            issue = detect_access_issue(self.last_url, text)
            if issue:
                raise CollectorError(issue[0], issue[1], "完成平台登录/验证后重试，或使用 browser 通道")
            return text
        raise CollectorError("http_error", "重试后仍未获得有效响应")

    def _extract_items(self, html_text: str, page: int) -> list[RawItem]:
        dom_items = self.parse_html(html_text, page)
        embedded = extract_embedded_items(html_text, self.code, page)
        merged: list[RawItem] = []
        seen: set[tuple[str, str, str]] = set()
        for item in dom_items + embedded:
            key = (item.item_id or item.url, item.title[:50], str(item.price))
            if key not in seen:
                seen.add(key)
                item.position = len(merged) + 1
                merged.append(item)
        return merged

    def _postprocess(self, items: list[RawItem]) -> list[RawItem]:
        return items

    def fetch(
        self,
        keyword: str,
        pages: int = 1,
        limit: int = 20,
        timeout: float = 12.0,
        delay: float = 0.8,
        transport: str = "http",
        enrich: bool = False,
        storage_state: str = "",
        headed: bool = False,
    ) -> PlatformFetchResult:
        started = time.monotonic()
        self.timeout = timeout
        self.delay = delay
        self.enrich = enrich
        self.request_count = 0
        items: list[RawItem] = []
        notes: list[str] = []
        source_url = self.build_search_url(keyword, 1)
        pages_with_items = 0
        stopped_by_limit = False

        try:
            if transport == "browser":
                from .browser import collect_with_browser
                items, source_url, browser_notes = collect_with_browser(
                    self, keyword, pages, limit, timeout, delay, storage_state=storage_state, headed=headed
                )
                pages_with_items = pages
                stopped_by_limit = True
                notes.extend(browser_notes)
            else:
                for page in range(1, pages + 1):
                    page_url = self.build_search_url(keyword, page)
                    if page == 1:
                        source_url = page_url
                    html_text = self._get_text(page_url)
                    page_items = self._extract_items(html_text, page)
                    if page_items:
                        pages_with_items += 1
                    items.extend(page_items)
                    if len(items) >= limit:
                        stopped_by_limit = True
                        break
                    if not page_items:
                        break
                    if page < pages:
                        self.sleeper(delay)

            items = self._postprocess(items)
            items = items[:limit]
            if not items:
                raise CollectorError(
                    "parse_empty",
                    "未识别到商品卡片：页面可能是异步空壳、结构已变更或需要登录态",
                    "先查看平台状态消息；有合规登录态时可尝试 browser 通道或导出开放平台 API 数据",
                )

            elapsed_ms = int((time.monotonic() - started) * 1000)
            status = "ok" if pages == 1 or pages_with_items >= pages or stopped_by_limit else "partial"
            message = f"识别到 {len(items)} 条原始候选记录（每平台原始上限 {limit} 条）"
            if status == "partial":
                message += f"；计划 {pages} 页中仅 {pages_with_items} 页识别到商品，提前结束翻页"
            if notes:
                message += "；" + "；".join(notes[:3])
            return PlatformFetchResult(
                platform=self.code, status=status, raw_items=items, message=message,
                elapsed_ms=elapsed_ms, request_count=self.request_count, source_url=source_url,
            )
        except CollectorError as exc:
            elapsed_ms = int((time.monotonic() - started) * 1000)
            partial_items = (exc.partial_items or items)[:limit] if (exc.partial_items or items) else []
            status = "partial" if partial_items else exc.code
            message = exc.message + (f"（已保留前序页面 {len(partial_items)} 条）" if partial_items else "")
            if exc.suggestion:
                message += f"。建议：{exc.suggestion}"
            return PlatformFetchResult(
                platform=self.code, status=status, raw_items=partial_items, message=message,
                elapsed_ms=elapsed_ms, request_count=self.request_count, source_url=source_url,
            )
        except Exception as exc:  # 单平台异常不能中断其他平台
            elapsed_ms = int((time.monotonic() - started) * 1000)
            return PlatformFetchResult(
                platform=self.code, status="error", raw_items=items[:limit],
                message=f"适配器内部异常：{type(exc).__name__}: {str(exc)[:160]}",
                elapsed_ms=elapsed_ms, request_count=self.request_count, source_url=source_url,
            )
