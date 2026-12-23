from __future__ import annotations

import json
import os
from pathlib import Path
from typing import Any

from ..models import RawItem
from .base import BaseAdapter, CollectorError, detect_access_issue


def _cookie_list(cookie_header: str, platform: str) -> list[dict[str, Any]]:
    domain = {"jd": ".jd.com", "taobao": ".taobao.com", "pdd": ".yangkeduo.com"}[platform]
    cookies = []
    for part in cookie_header.split(";"):
        if "=" not in part:
            continue
        name, value = part.strip().split("=", 1)
        if name:
            cookies.append({"name": name, "value": value, "domain": domain, "path": "/", "secure": True})
    return cookies


def collect_with_browser(
    adapter: BaseAdapter,
    keyword: str,
    pages: int,
    limit: int,
    timeout: float,
    delay: float,
    storage_state: str = "",
    headed: bool = False,
) -> tuple[list[RawItem], str, list[str]]:
    try:
        from playwright.sync_api import sync_playwright
    except ImportError as exc:
        raise CollectorError(
            "missing_dependency",
            "未安装 Playwright 浏览器组件",
            "执行 pip install -e '.[browser]' && playwright install chromium",
        ) from exc

    notes: list[str] = []
    collected: list[RawItem] = []
    intercepted_payloads: list[tuple[int, Any]] = []
    seen_response_urls: set[str] = set()
    current_page = 1
    state_path = storage_state or os.environ.get(f"PRICE_SCOUT_{adapter.code.upper()}_STORAGE_STATE", "") or os.environ.get("PRICE_SCOUT_STORAGE_STATE", "")
    resolved_state = ""
    if state_path:
        candidate = Path(state_path).expanduser()
        if candidate.is_file():
            resolved_state = str(candidate)
        else:
            notes.append(f"未找到 storage_state 文件 {candidate.name}，已使用新会话")

    with sync_playwright() as playwright:
        try:
            browser = playwright.chromium.launch(headless=not headed)
        except Exception as exc:
            raise CollectorError(
                "missing_dependency",
                f"Chromium 启动失败：{str(exc)[:140]}",
                "执行 playwright install chromium 安装浏览器二进制",
            ) from exc

        context_options: dict[str, Any] = {
            "locale": "zh-CN",
            "viewport": {"width": 1440, "height": 960},
            "user_agent": (
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            ),
        }
        if resolved_state:
            context_options["storage_state"] = resolved_state
        context = browser.new_context(**context_options)
        context.set_default_timeout(int(timeout * 1000))
        cookies = _cookie_list(adapter.cookie_header(), adapter.code)
        if cookies and not resolved_state:
            context.add_cookies(cookies)

        page = context.new_page()

        def on_response(response: Any) -> None:
            if len(intercepted_payloads) >= 60 or current_page > pages:
                return
            response_url = str(response.url)
            if response_url in seen_response_urls or not any(token in response_url.lower() for token in ("search", "api", "list", "query")):
                return
            content_type = str(response.headers.get("content-type", "")).lower()
            if "json" not in content_type:
                return
            try:
                body = response.body()
                if len(body) > 8_000_000:
                    return
                payload = json.loads(body.decode("utf-8", errors="replace"))
                seen_response_urls.add(response_url)
                intercepted_payloads.append((current_page, payload))
            except Exception:
                return

        page.on("response", on_response)
        source_url = adapter.build_search_url(keyword, 1)
        try:
            for page_number in range(1, pages + 1):
                current_page = page_number
                source_url = adapter.build_search_url(keyword, page_number)
                try:
                    response = page.goto(source_url, wait_until="domcontentloaded", timeout=int(timeout * 1000))
                except Exception as exc:
                    raise CollectorError("network_error", f"浏览器页面加载超时或失败：{str(exc)[:140]}", "增大超时时间或检查代理配置") from exc

                status_code = int(getattr(response, "status", 200) or 200) if response else 200
                if status_code in {403, 412, 429}:
                    raise CollectorError("anti_bot", f"浏览器访问返回 HTTP {status_code}，平台触发限流或风控", "不要连续刷新，稍后或更换本人网络环境")
                page.wait_for_timeout(min(int(delay * 1000) + 1800, 6000))
                try:
                    page.mouse.wheel(0, 1200)
                    page.wait_for_timeout(900)
                except Exception:
                    pass

                final_url = page.url
                html_text = page.content()
                issue = detect_access_issue(final_url, html_text)
                if issue:
                    raise CollectorError(issue[0], issue[1], "可在本机 headed 模式下人工完成登录，保存 storage_state 后复用")
                title = (page.title() or "").lower()
                if any(word in title for word in ("登录", "login", "安全验证", "验证")) and len(collected) == 0:
                    body_text = page.locator("body").inner_text(timeout=3000)[:2000]
                    if "登录" in body_text[:400] or "验证" in title:
                        code = "login_required" if "登录" in title else "anti_bot"
                        raise CollectorError(code, f"浏览器停留在「{page.title()[:40]}」页面", "使用本人账号登录态后重试")

                for item in adapter.parse_html(html_text, page_number):
                    item.extra["via"] = "playwright_dom"
                    collected.append(item)

                if page_number < pages and len(collected) < limit:
                    page.wait_for_timeout(int(delay * 1000))

            for response_page, payload in intercepted_payloads:
                extracted = adapter.extract_response_items(payload, response_page)
                for item in extracted:
                    item.extra["via"] = "playwright_network_json"
                collected.extend(extracted)

            # 合并同一 DOM/接口重复项，但保留跨页真重复交给清洗层统计（按 via 来源内部去重）。
            deduped: list[RawItem] = []
            seen: set[tuple[str, str, str]] = set()
            for item in collected:
                source_kind = str(item.extra.get("via", ""))
                key = (source_kind, item.item_id or item.url, item.title[:40])
                if key not in seen:
                    seen.add(key)
                    deduped.append(item)
            return deduped[:limit], source_url, notes
        except CollectorError as exc:
            partial: list[RawItem] = []
            seen_partial: set[tuple[str, str, str]] = set()
            for item in collected:
                key = (str(item.extra.get("via", "")), item.item_id or item.url, item.title[:40])
                if key not in seen_partial:
                    seen_partial.add(key)
                    partial.append(item)
            exc.partial_items = partial[:limit]
            raise
        finally:
            context.close()
            browser.close()
