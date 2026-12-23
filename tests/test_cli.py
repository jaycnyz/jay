import csv
import json
import os
import subprocess
import sys
from pathlib import Path

import pytest

from price_scout import cli
from price_scout.models import PlatformFetchResult
from price_scout.service import PriceService

ROOT = Path(__file__).resolve().parent.parent
SCRIPT = ROOT / "price_tool.py"


def test_cli_shorthand_exports_json_csv_raw_and_standalone_html(tmp_path):
    html_path = tmp_path / "report.html"
    raw_path = tmp_path / "raw.json"
    completed = subprocess.run(
        [sys.executable, str(SCRIPT), "蓝牙耳机 测试", "--mode", "demo", "--limit", "10", "--output-dir", str(tmp_path), "--html", str(html_path), "--raw-json", str(raw_path)],
        cwd=tmp_path, text=True, capture_output=True, timeout=30,
    )
    assert completed.returncode == 0, completed.stderr
    assert "价格升序" in completed.stdout or "原始" in completed.stdout
    json_files = list(tmp_path.glob("*_result.json"))
    csv_files = list(tmp_path.glob("*_items.csv"))
    assert len(json_files) == 1 and len(csv_files) == 1
    report = json.loads(json_files[0].read_text(encoding="utf-8"))
    raw = json.loads(raw_path.read_text(encoding="utf-8"))
    assert report["stats"]["final_count"] == len(report["items"])
    assert len(raw) == report["stats"]["raw_count"]
    prices = [row["price"] for row in report["items"]]
    assert prices == sorted(prices)
    assert all(row["url"].startswith("http") for row in report["items"])

    with csv_files[0].open("r", encoding="utf-8-sig", newline="") as handle:
        rows = list(csv.DictReader(handle))
    assert len(rows) == len(report["items"])
    assert rows[0]["商品链接"].startswith("https://")

    html = html_path.read_text(encoding="utf-8")
    assert '<script src="/static/app.js"></script>' not in html
    assert 'href="/static/styles.css"' not in html
    assert "renderAll" in html and "PriceLens" in html


def test_cli_json_stdout_clean_pipeline(tmp_path):
    completed = subprocess.run(
        [sys.executable, "-m", "price_scout", "collect", "咖啡机", "--mode", "demo", "--platforms", "jd,pdd", "--limit", "8", "--json-stdout", "--format", "none"],
        cwd=ROOT, text=True, capture_output=True, timeout=30,
    )
    assert completed.returncode == 0, completed.stderr
    payload = json.loads(completed.stdout)
    assert {item["platform"] for item in payload["items"]} <= {"jd", "pdd"}
    assert "raw_items" not in payload


def test_cli_live_no_results_exit_code_and_never_leaks_cookie(monkeypatch, tmp_path, capsys):
    secret = "SESSION_SECRET_SHOULD_NOT_PRINT"
    monkeypatch.setenv("PRICE_SCOUT_JD_COOKIE", secret)
    cli.run_adapters()
    assert secret not in capsys.readouterr().out

    class BlockedAdapter:
        def __init__(self, platform):
            self.platform = platform

        def fetch(self, *args, **kwargs):
            return PlatformFetchResult(self.platform, "anti_bot", [], "HTTP 403 测试风控", 1, 1)

    original_init = PriceService.__init__

    def fake_init(self, history_db=None, adapter_factory=None):
        original_init(self, history_db=history_db, adapter_factory=lambda p: BlockedAdapter(p))

    monkeypatch.setattr(cli, "PriceService", PriceService)
    monkeypatch.setattr(PriceService, "__init__", fake_init)
    rc = cli.main(["collect", "实时无结果", "--mode", "live", "--format", "none", "--no-history", "--output-dir", str(tmp_path)])
    captured = capsys.readouterr()
    assert rc == 3
    assert "未使用演示数据兜底" in captured.out
    assert secret not in captured.out and secret not in captured.err


def test_cli_adapters_subcommand_and_module_invocation():
    adapters = subprocess.run([sys.executable, str(SCRIPT), "adapters"], cwd=ROOT, text=True, capture_output=True, timeout=20)
    assert adapters.returncode == 0 and "HTTP 直连依赖" in adapters.stdout
    help_run = subprocess.run([sys.executable, "-m", "price_scout", "--help"], cwd=ROOT, text=True, capture_output=True, timeout=20)
    assert help_run.returncode == 0 and "serve" in help_run.stdout
