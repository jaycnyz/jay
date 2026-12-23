from __future__ import annotations

import json
import threading
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import parse_qs, urlparse

from .. import __version__
from ..service import PriceService, export_clean_json, export_csv

STATIC_DIR = Path(__file__).resolve().parent / "static"
MAX_BODY_BYTES = 65_536


def _safe_json_script(data: Any) -> str:
    return json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026")


def render_index(initial_report: dict[str, Any], standalone: bool = False) -> str:
    template = (STATIC_DIR / "index.html").read_text(encoding="utf-8")
    css = (STATIC_DIR / "styles.css").read_text(encoding="utf-8")
    js = (STATIC_DIR / "app.js").read_text(encoding="utf-8").replace("</script", "<\\/script")
    payload = _safe_json_script(initial_report)
    html_text = template.replace("/*__INLINE_CSS__*/", css if standalone else "")
    html_text = html_text.replace(
        '<link rel="stylesheet" href="/static/styles.css">',
        "" if standalone else '<link rel="stylesheet" href="/static/styles.css">',
    )
    html_text = html_text.replace('"__INITIAL_REPORT_JSON__"', payload)
    html_text = html_text.replace("__STANDALONE_FLAG__", "true" if standalone else "false")
    if standalone:
        html_text = html_text.replace(
            '<script src="/static/app.js"></script>',
            f"<script>\n{js}\n</script>",
        )
    return html_text


def _bool(value: Any, default: bool = False) -> bool:
    if value is None:
        return default
    if not isinstance(value, bool):
        raise ValueError("布尔字段格式不正确")
    return value


def _number(value: Any, default: float, minimum: float, maximum: float, integer: bool = False) -> float | int:
    if value is None:
        return int(default) if integer else float(default)
    if isinstance(value, bool):
        raise ValueError("数值字段不能是布尔值")
    try:
        number = int(value) if integer else float(value)
    except (TypeError, ValueError) as exc:
        raise ValueError("数值字段格式不正确") from exc
    if not minimum <= number <= maximum:
        raise ValueError(f"数值须在 {minimum:g}–{maximum:g} 之间")
    return number


class PriceWebServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(
        self,
        server_address: tuple[str, int],
        service: PriceService | None = None,
        initial_report: dict[str, Any] | None = None,
        quiet: bool = False,
    ):
        super().__init__(server_address, PriceRequestHandler)
        self.service = service or PriceService()
        self._owns_service = service is None
        self.initial_report = initial_report or self.service.get_initial_sample()
        self.quiet = quiet
        self.collect_slots = threading.BoundedSemaphore(2)


class PriceRequestHandler(BaseHTTPRequestHandler):
    server: PriceWebServer
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt: str, *args: Any) -> None:
        if not self.server.quiet:
            super().log_message(fmt, *args)

    def _send_headers(
        self,
        status: int,
        content_type: str,
        content_length: int,
        extra: dict[str, str] | None = None,
    ) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(content_length))
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Referrer-Policy", "strict-origin-when-cross-origin")
        self.send_header("Permissions-Policy", "geolocation=(), microphone=(), camera=()")
        self.send_header(
            "Content-Security-Policy",
            "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
            "img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'",
        )
        for key, value in (extra or {}).items():
            self.send_header(key, value)
        self.end_headers()

    def _send_bytes(self, status: int, content_type: str, data: bytes, extra: dict[str, str] | None = None) -> None:
        self._send_headers(status, content_type, len(data), extra)
        if self.command != "HEAD":
            try:
                self.wfile.write(data)
            except (BrokenPipeError, ConnectionResetError):
                pass

    def _send_json(self, status: int, payload: Any, cache: str = "no-store") -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self._send_bytes(status, "application/json; charset=utf-8", body, {"Cache-Control": cache})

    def do_HEAD(self) -> None:
        self.do_GET()

    def do_GET(self) -> None:
        parsed = urlparse(self.path)
        path = parsed.path
        service = self.server.service

        if path in {"/", "/index.html"}:
            html_text = render_index(self.server.initial_report, standalone=False)
            self._send_bytes(200, "text/html; charset=utf-8", html_text.encode("utf-8"), {"Cache-Control": "no-cache"})
            return
        if path in {"/static/styles.css", "/static/app.js"}:
            target = STATIC_DIR / path.removeprefix("/static/")
            content_type = "text/css; charset=utf-8" if target.suffix == ".css" else "application/javascript; charset=utf-8"
            self._send_bytes(200, content_type, target.read_bytes(), {"Cache-Control": "public, max-age=300"})
            return
        if path == "/favicon.ico":
            self._send_bytes(204, "image/x-icon", b"")
            return
        if path == "/api/health":
            try:
                import playwright  # noqa: F401
                browser_available = True
            except ImportError:
                browser_available = False
            self._send_json(200, {"status": "ok", "version": __version__, "playwright_installed": browser_available})
            return
        if path == "/api/sample":
            self._send_json(200, self.server.initial_report)
            return
        if path == "/api/sample/raw":
            self._send_json(200, self.server.initial_report.get("raw_items", []))
            return
        if path == "/api/sample/result":
            self._send_json(200, json.loads(export_clean_json(self.server.initial_report, include_raw=False)))
            return
        if path.startswith("/api/reports/"):
            remainder = path.removeprefix("/api/reports/").strip("/")
            parts = remainder.split("/")
            run_id = parts[0]
            report = service.get_report(run_id)
            if not report:
                self._send_json(HTTPStatus.NOT_FOUND, {"error": "not_found", "message": "报告不存在或已超出本地缓存范围"})
                return
            if len(parts) == 1:
                self._send_json(200, report)
                return
            if len(parts) == 2 and parts[1] == "export":
                fmt = parse_qs(parsed.query).get("format", ["json"])[0]
                if fmt == "csv":
                    data = export_csv(report).encode("utf-8")
                    filename = f"pricelens-{run_id}.csv"
                    self._send_bytes(200, "text/csv; charset=utf-8", data, {"Content-Disposition": f'attachment; filename="{filename}"'})
                elif fmt == "json":
                    data = export_clean_json(report, include_raw=False).encode("utf-8")
                    filename = f"pricelens-{run_id}.json"
                    self._send_bytes(200, "application/json; charset=utf-8", data, {"Content-Disposition": f'attachment; filename="{filename}"'})
                else:
                    self._send_json(400, {"error": "invalid_format", "message": "format 仅支持 csv 或 json"})
                return
        if path == "/api/history":
            query = parse_qs(parsed.query)
            keyword = (query.get("keyword") or [""])[0].strip()
            mode = (query.get("mode") or ["live"])[0]
            days_raw = (query.get("days") or ["14"])[0]
            if not keyword or len(keyword) > 60 or mode not in {"demo", "live"}:
                self._send_json(400, {"error": "invalid_query", "message": "keyword 或 mode 参数无效"})
                return
            try:
                days = int(_number(int(days_raw) if days_raw.lstrip("-").isdigit() else None, 14, 2, 90, True))
            except ValueError as exc:
                self._send_json(400, {"error": "invalid_days", "message": str(exc)})
                return
            trend = service.history.build_trend(keyword, mode, ["jd", "taobao", "pdd"], days=days)
            self._send_json(200, trend)
            return
        if path.startswith("/../") or "/../" in path:
            self._send_json(404, {"error": "not_found", "message": "资源不存在"})
            return
        self._send_json(HTTPStatus.NOT_FOUND, {"error": "not_found", "message": "资源不存在"})

    def do_POST(self) -> None:
        if self.path != "/api/collect":
            self._send_json(HTTPStatus.NOT_FOUND, {"error": "not_found", "message": "接口不存在"})
            return
        content_type = self.headers.get("Content-Type", "").split(";")[0].strip().lower()
        if content_type != "application/json":
            self._send_json(415, {"error": "unsupported_media_type", "message": "请使用 application/json 请求"})
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            length = -1
        if length <= 0 or length > MAX_BODY_BYTES:
            self.close_connection = True
            self._send_json(400, {"error": "invalid_length", "message": "请求体为空或过大"})
            return
        try:
            payload = json.loads(self.rfile.read(length).decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError):
            self._send_json(400, {"error": "invalid_json", "message": "JSON 格式无效"})
            return
        if not isinstance(payload, dict):
            self._send_json(400, {"error": "invalid_payload", "message": "请求 JSON 必须是对象"})
            return

        keyword = payload.get("keyword")
        if not isinstance(keyword, str) or not (1 <= len(keyword.strip()) <= 60):
            self._send_json(400, {"error": "invalid_keyword", "message": "关键词长度须为 1–60 个字符"})
            return
        platforms = payload.get("platforms", ["jd", "taobao", "pdd"])
        if not isinstance(platforms, list) or not platforms or len(platforms) > 3 or not all(isinstance(p, str) for p in platforms):
            self._send_json(400, {"error": "invalid_platforms", "message": "platforms 必须是非空平台代码数组"})
            return
        mode = payload.get("mode", "demo")
        transport = payload.get("transport", "http")
        if mode not in {"demo", "live"} or transport not in {"http", "browser"}:
            self._send_json(400, {"error": "invalid_mode", "message": "mode 或 transport 取值无效"})
            return

        try:
            pages = int(_number(payload.get("pages"), 2, 1, 5, True))
            limit = int(_number(payload.get("limit"), 14, 1, 50, True))
            timeout = float(_number(payload.get("timeout"), 12, 3, 30))
            delay = float(_number(payload.get("delay"), 0.8, 0.2, 5))
            enrich = _bool(payload.get("enrich"), False)
        except ValueError as exc:
            self._send_json(400, {"error": "invalid_parameter", "message": str(exc)})
            return

        if not self.server.collect_slots.acquire(blocking=False):
            self._send_json(429, {"error": "busy", "message": "当前并发采集任务较多，请稍候再试"})
            return
        try:
            report = self.server.service.collect(
                keyword=keyword.strip(),
                platforms=platforms,
                mode=mode,
                transport=transport,
                pages=pages,
                limit=limit,
                timeout=timeout,
                delay=delay,
                enrich=enrich,
                use_history=True,
                seed_history=False,
                trend_days=14,
            )
        except ValueError as exc:
            self._send_json(400, {"error": "invalid_parameter", "message": str(exc)})
            return
        except Exception as exc:
            self._send_json(500, {"error": "internal_error", "message": f"采集任务异常：{type(exc).__name__}"})
            return
        finally:
            self.server.collect_slots.release()
        self._send_json(200, report)

    def do_OPTIONS(self) -> None:
        self.send_response(204)
        self.send_header("Content-Length", "0")
        self.send_header("Allow", "GET, POST, HEAD, OPTIONS")
        self.end_headers()


def run_server(
    host: str = "127.0.0.1",
    port: int = 8000,
    history_db: str | Path | None = None,
    service: PriceService | None = None,
    quiet: bool = False,
) -> PriceWebServer:
    server = PriceWebServer((host, port), service=service, quiet=quiet)
    actual_host, actual_port = server.server_address[:2]
    display_host = "127.0.0.1" if actual_host in {"0.0.0.0", "::"} else actual_host
    print(f"PriceLens 演示网页已启动：http://{display_host}:{actual_port}")
    print(f"首屏示例：{server.initial_report['keyword']}（原始 {server.initial_report['stats']['raw_count']} 条 → 清洗后 {server.initial_report['stats']['final_count']} 条）")
    try:
        server.serve_forever(poll_interval=0.25)
    except KeyboardInterrupt:
        print("\n正在停止服务…")
    finally:
        server.server_close()
        if server._owns_service:
            server.service.close()
    return server
