import http.client
import json
import threading
from urllib.request import Request, urlopen

import pytest

from price_scout.models import PlatformFetchResult, RawItem
from price_scout.service import PriceService
from price_scout.web.server import PriceWebServer, render_index


class StubAdapter:
    def __init__(self, platform, behavior="blocked"):
        self.platform = platform
        self.behavior = behavior

    def fetch(self, keyword, **kwargs):
        if self.behavior == "ok":
            return PlatformFetchResult(
                platform=self.platform, status="ok",
                raw_items=[RawItem(self.platform, f"{keyword} 实时测试商品", "199.00", "2000", 4.8, "实时店", "", f"live-{self.platform}-1")],
                message="模拟的实时适配器成功响应", elapsed_ms=5, request_count=1,
            )
        return PlatformFetchResult(
            platform=self.platform, status="anti_bot", raw_items=[],
            message="HTTP 403：模拟平台风控拦截", elapsed_ms=4, request_count=1,
        )


def test_demo_initial_report_matches_raw_and_clean_examples():
    service = PriceService(history_db=":memory:")
    try:
        report = service.get_initial_sample()
        assert report["is_initial_sample"] is True
        assert report["mode"] == "demo"
        assert report["stats"]["raw_count"] == 42
        assert report["stats"]["duplicate_count"] == 3
        assert report["stats"]["invalid_count"] == 3
        assert report["stats"]["filtered_count"] == 3
        assert report["stats"]["final_count"] == 33
        prices = [item["price"] for item in report["items"]]
        assert prices == sorted(prices)
        assert any(item["merged_duplicates"] > 0 for item in report["items"])
        assert len(report["recommendations"]) == 3
        assert len(report["trend"]["dates"]) == 14
        assert all(item["source_mode"] == "demo" for item in report["items"])
    finally:
        service.close()


def test_live_never_falls_back_to_demo_and_isolates_history():
    service = PriceService(history_db=":memory:", adapter_factory=lambda platform: StubAdapter(platform, "blocked"))
    try:
        demo = service.collect("隔离测试词", mode="demo", limit=10, use_history=True)
        assert demo["items"]
        live = service.collect("隔离测试词", mode="live", limit=10, use_history=True)
        assert live["mode"] == "live" and live["status"] == "no_results"
        assert live["items"] == [] and live["raw_items"] == []
        assert all(not series["data"] or all(v is None for v in series["data"]) for series in live["trend"]["series"])
        assert "未使用演示数据兜底" in live["source_notice"]
        assert all(p["status"] == "anti_bot" for p in live["platforms"])

        factory = lambda platform: StubAdapter(platform, "ok" if platform == "jd" else "blocked")
        service.adapter_factory = factory
        partial = service.collect("隔离测试词", mode="live", limit=10, use_history=True)
        assert partial["status"] == "partial" and len(partial["items"]) == 1
        assert partial["items"][0]["source_mode"] == "live"
        # 实时趋势只有两次真实入库的观测日记录，不会引用 demo_seed
        assert not partial["trend"]["contains_simulated_history"]
    finally:
        service.close()


def test_no_history_only_uses_current_snapshot():
    service = PriceService(history_db=":memory:")
    try:
        service.collect("无历史测试", mode="demo", limit=10, use_history=False)
        report = service.collect("无历史测试", mode="demo", limit=10, use_history=False)
        assert report["trend"]["point_days"] == 1
        assert report["trend"]["observation_rows"] == len(report["items"])
    finally:
        service.close()


@pytest.fixture
def web_server():
    service = PriceService(history_db=":memory:", adapter_factory=lambda p: StubAdapter(p, "blocked"))
    server = PriceWebServer(("127.0.0.1", 0), service=service, quiet=True)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    yield f"127.0.0.1:{server.server_address[1]}"
    server.shutdown()
    server.server_close()
    service.close()
    thread.join(timeout=2)


def test_web_pages_static_assets_sample_endpoints_and_security_headers(web_server):
    for path in ["/", "/static/styles.css", "/static/app.js", "/api/health", "/api/sample", "/api/sample/raw", "/api/sample/result"]:
        with urlopen("http://" + web_server + path, timeout=5) as response:
            assert response.status == 200
            assert response.headers["X-Content-Type-Options"] == "nosniff"
            body = response.read()
            if path == "/":
                assert "Content-Security-Policy" in response.headers
                text = body.decode("utf-8")
                assert "数据示例与对应处理结果" in text and "架构方案" in text
                assert '"__INITIAL_REPORT_JSON__"' not in text

    # 任意非白名单静态路径不可读取本地源码
    conn = http.client.HTTPConnection(web_server.split(":")[0], int(web_server.split(":")[1]), timeout=5)
    try:
        conn.request("GET", "/../price_tool.py")
        response = conn.getresponse()
        assert response.status == 404
        response.read()
        conn.request("GET", "/static/../price_tool.py")
        response = conn.getresponse()
        assert response.status == 404
        response.read()
    finally:
        conn.close()


def test_web_post_live_run_and_validation(web_server):
    def post(payload, content_type="application/json"):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        req = Request("http://" + web_server + "/api/collect", data=body, headers={"Content-Type": content_type}, method="POST")
        try:
            with urlopen(req, timeout=15) as response:
                return response.status, json.loads(response.read().decode("utf-8"))
        except Exception as exc:
            if hasattr(exc, "read"):
                return exc.code, json.loads(exc.read().decode("utf-8"))
            raise

    status, demo = post({"keyword": "现场机械键盘", "platforms": ["jd", "taobao", "pdd"], "mode": "demo", "limit": 10, "pages": 2})
    assert status == 200 and demo["mode"] == "demo" and demo["items"]
    assert all("现场机械键盘" in item["title"] for item in demo["items"])
    assert all(a["price"] <= b["price"] for a, b in zip(demo["items"], demo["items"][1:]))

    # 下载缓存中的 JSON 和 CSV
    with urlopen(f"http://{web_server}/api/reports/{demo['run_id']}/export?format=csv") as response:
        assert "text/csv" in response.headers["Content-Type"]
        assert "商品名称" in response.read().decode("utf-8-sig")

    status, live = post({"keyword": "现场实时耳机", "platforms": ["jd", "taobao"], "mode": "live", "limit": 10})
    assert status == 200 and live["items"] == [] and live["status"] == "no_results"
    assert all(p["status"] == "anti_bot" for p in live["platforms"])

    assert post({"keyword": "", "platforms": ["jd"]})[0] == 400
    assert post({"keyword": "耳机", "platforms": []})[0] == 400
    assert post({"keyword": "耳机", "platforms": ["unknown"]})[0] == 400
    assert post({"keyword": "耳机", "pages": 0})[0] == 400
    assert post({"keyword": "耳机", "enrich": "yes"})[0] == 400
    assert post({"keyword": "耳机"}, content_type="text/plain")[0] == 415


def test_initial_script_json_escapes_closing_script_tag():
    service = PriceService(history_db=":memory:")
    try:
        report = service.get_initial_sample()
        report["keyword"] = '</script><script>alert("xss")</script>'
        html = render_index(report, standalone=False)
        assert '</script><script>alert("xss")</script>' not in html
        assert "\\u003c/script\\u003e" in html
    finally:
        service.close()


def test_examples_files_are_committed_and_consistent():
    from pathlib import Path
    root = Path(__file__).resolve().parent.parent
    raw = json.loads((root / "examples/sample_raw.json").read_text(encoding="utf-8"))
    result = json.loads((root / "examples/sample_result.json").read_text(encoding="utf-8"))
    full = json.loads((root / "examples/sample_report.json").read_text(encoding="utf-8"))
    assert len(raw) == result["stats"]["raw_count"] == full["stats"]["raw_count"]
    assert result["stats"]["final_count"] == len(result["items"]) == 33
    assert "raw_items" not in result
    assert len(full["raw_items"]) == len(raw)


def test_responsive_grid_and_closed_details_rules_are_present():
    from pathlib import Path
    root = Path(__file__).resolve().parent.parent
    css = (root / "price_scout/web/static/styles.css").read_text(encoding="utf-8")
    assert ".advanced-settings:not([open]) .advanced-grid { display: none !important; }" in css
    assert "grid-template-columns: repeat(2, minmax(0, 1fr));" in css
    assert "grid-template-columns: repeat(4, minmax(0, 1fr));" in css
