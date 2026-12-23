from __future__ import annotations

import argparse
import importlib.util
import json
import os
import re
import sys
import unicodedata
from datetime import datetime
from pathlib import Path
from typing import Any

from . import __version__
from .exporting import export_standalone_html
from .models import PLATFORMS
from .service import PriceService, default_history_path, export_clean_json, export_csv

COMMAND_NAMES = {"collect", "serve", "adapters", "export-sample"}
PLATFORM_ALIASES = {
    "jd": "jd", "京东": "jd",
    "taobao": "taobao", "淘宝": "taobao", "天猫": "taobao", "taobao/tmall": "taobao",
    "pdd": "pdd", "拼多多": "pdd",
}


def _display_width(text: str) -> int:
    return sum(2 if unicodedata.east_asian_width(ch) in {"W", "F"} else 1 for ch in text)


def _truncate_display(text: Any, max_width: int) -> str:
    value = str(text if text is not None else "—")
    if _display_width(value) <= max_width:
        return value
    result = ""
    width = 0
    for ch in value:
        ch_width = 2 if unicodedata.east_asian_width(ch) in {"W", "F"} else 1
        if width + ch_width > max_width - 2:
            break
        result += ch
        width += ch_width
    return result + "…"


def _pad(text: Any, width: int, align: str = "left") -> str:
    value = _truncate_display(text, width)
    gap = max(0, width - _display_width(value))
    return (" " * gap + value) if align == "right" else (value + " " * gap)


def _render_terminal_table(report: dict[str, Any], max_rows: int = 20) -> str:
    items = report.get("items", [])
    widths = [4, 10, 34, 12, 18, 7, 8, 18]
    headers = ["#", "平台", "商品名称", "价格(元)", "销量/评价", "评分", "性价比", "标注"]
    sep = "+" + "+".join("-" * (width + 2) for width in widths) + "+"
    lines = [sep, "| " + " | ".join(_pad(h, w) for h, w in zip(headers, widths)) + " |", sep]
    label_map = {key: value["label"] for key, value in PLATFORMS.items()}
    for index, item in enumerate(items[:max_rows], start=1):
        row = [
            str(index), label_map.get(item["platform"], item["platform"]), item["title"],
            f"{item['price']:,.2f}", f"{item['sales_text']}({item['sales_metric']})", 
            f"{item['shop_rating']:.1f}" if item.get("shop_rating") is not None else "—",
            f"{item['value_score']:.1f}", " / ".join(item.get("badges", [])[:2]),
        ]
        aligns = ["right", "left", "left", "right", "left", "right", "right", "left"]
        lines.append("| " + " | ".join(_pad(value, width, align) for value, width, align in zip(row, widths, aligns)) + " |")
    lines.append(sep)
    if len(items) > max_rows:
        lines.append(f"… 其余 {len(items) - max_rows} 条已写入导出文件（CSV / JSON 包含完整链接）。")
    return "\n".join(lines)


def _parse_platforms(raw: str) -> list[str]:
    tokens = [token for token in re.split(r"[,\s，]+", raw.strip()) if token]
    result: list[str] = []
    for token in tokens:
        normalized = PLATFORM_ALIASES.get(token.lower(), PLATFORM_ALIASES.get(token))
        if not normalized:
            raise argparse.ArgumentTypeError(f"未知平台：{token}（可选 jd / taobao / pdd）")
        if normalized not in result:
            result.append(normalized)
    if not result:
        raise argparse.ArgumentTypeError("至少指定一个平台")
    return result


def _positive_int(value: str) -> int:
    try:
        number = int(value)
    except ValueError as exc:
        raise argparse.ArgumentTypeError("必须是整数") from exc
    if number < 1:
        raise argparse.ArgumentTypeError("必须大于 0")
    return number


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="price_tool.py",
        description="PriceLens 电商商品价格自动化采集与对比工具（京东 / 淘宝天猫 / 拼多多）",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
示例：
  python3 price_tool.py "无线降噪耳机"
  python3 price_tool.py collect "机械键盘" --mode demo --limit 20 --html output/键盘.html
  python3 price_tool.py "无线降噪耳机" --mode live --transport http --platforms jd,pdd
  python3 price_tool.py serve --host 127.0.0.1 --port 8000
        """,
    )
    parser.add_argument("--version", action="version", version=f"PriceLens {__version__}")
    sub = parser.add_subparsers(dest="command", required=True)

    collect = sub.add_parser("collect", help="采集、清洗、排序并导出报告（默认模式为可复现 demo）")
    collect.add_argument("keyword", help="商品搜索关键词，1–60 个字符")
    collect.add_argument("--platforms", default="jd,taobao,pdd", help="平台列表，逗号分隔：jd,taobao,pdd（默认全部）")
    collect.add_argument("--mode", "--source", choices=["demo", "live"], default="demo", help="demo=确定性离线样本；live=真实平台请求且不演示兜底（默认 demo）")
    collect.add_argument("--transport", choices=["http", "browser"], default="http", help="实时采集通道（默认 http）")
    collect.add_argument("--pages", type=_positive_int, default=2, help="每平台最多翻页数（默认 2）")
    collect.add_argument("--limit", type=_positive_int, default=14, help="每平台原始候选上限，1–100（默认 14）")
    collect.add_argument("--timeout", type=float, default=12.0, help="单次网络请求超时秒数（默认 12）")
    collect.add_argument("--delay", type=float, default=0.8, help="同平台翻页间隔秒数（默认 0.8）")
    collect.add_argument("--enrich", action="store_true", help="实时模式补充京东店铺评分详情（最多 8 个商品，较慢）")
    collect.add_argument("--storage-state", default="", help="Playwright storage_state JSON 路径（也可设 PRICE_SCOUT_STORAGE_STATE）")
    collect.add_argument("--headed", action="store_true", help="Playwright 显示浏览器窗口（仅本机桌面环境，便于本人登录）")
    collect.add_argument("--history-db", default=None, help="SQLite 历史库路径（默认 .runtime/prices.db）")
    collect.add_argument("--trend-days", type=_positive_int, default=14, help="趋势回看天数（默认 14）")
    collect.add_argument("--no-history", action="store_true", help="不读写 SQLite 历史库，趋势只显示本次截面")
    collect.add_argument("--output-dir", default="output", help="导出目录（默认 output/）")
    collect.add_argument("--format", choices=["json", "csv", "both", "none"], default="both", help="文件导出格式（默认 both）")
    collect.add_argument("--raw-json", metavar="PATH", help="额外把原始未清洗记录写入指定 JSON 文件")
    collect.add_argument("--html", metavar="PATH", help="额外导出可离线打开完整报告的独立 HTML 文件")
    collect.add_argument("--json-stdout", action="store_true", help="标准输出只打印 JSON（适合管道处理；自动抑制其他提示）")
    collect.add_argument("--table-limit", type=int, default=20, help="终端最多打印多少行商品（默认 20）")

    serve = sub.add_parser("serve", help="启动演示网页与现场采集 HTTP 服务")
    serve.add_argument("--host", default="127.0.0.1", help="监听地址（默认 127.0.0.1）")
    serve.add_argument("--port", type=int, default=8000, help="监听端口（默认 8000，0 表示随机空闲端口）")
    serve.add_argument("--history-db", default=None, help="SQLite 历史库路径（默认 .runtime/prices.db）")
    serve.add_argument("--quiet", action="store_true", help="减少 HTTP 请求访问日志（参数保留兼容）")

    sub.add_parser("adapters", help="检查采集依赖、Cookie 环境变量配置状态（不打印 Cookie 内容）")

    sample = sub.add_parser("export-sample", help="重新生成 examples/ 首屏示例、结果 JSON 与独立 HTML")
    sample.add_argument("--output-dir", default="examples", help="示例输出目录（默认 examples）")
    sample.add_argument("--limit", type=_positive_int, default=14, help="每平台原始候选上限（默认 14）")
    return parser


def _slugify(text: str) -> str:
    cleaned = re.sub(r"[\\/:*?\"<>|\s]+", "_", text.strip()).strip("._")
    return cleaned[:36] or "keyword"


def run_collect(args: argparse.Namespace) -> int:
    try:
        platforms = _parse_platforms(args.platforms)
    except argparse.ArgumentTypeError as exc:
        print(f"参数错误：{exc}", file=sys.stderr)
        return 2
    if not (1 <= len(args.keyword.strip()) <= 60):
        print("参数错误：关键词长度须为 1–60 个字符", file=sys.stderr)
        return 2
    if not 1 <= args.limit <= 100:
        print("参数错误：--limit 须在 1–100 之间", file=sys.stderr)
        return 2
    if not 1 <= args.pages <= 10:
        print("参数错误：--pages 须在 1–10 之间", file=sys.stderr)
        return 2

    db_path = args.history_db or os.environ.get("PRICE_SCOUT_DB") or (":memory:" if args.no_history else str(default_history_path()))
    service = PriceService(history_db=db_path)
    try:
        report = service.collect(
            keyword=args.keyword.strip(),
            platforms=platforms,
            mode=args.mode,
            transport=args.transport,
            pages=args.pages,
            limit=args.limit,
            timeout=args.timeout,
            delay=args.delay,
            enrich=args.enrich,
            storage_state=args.storage_state,
            headed=args.headed,
            use_history=not args.no_history,
            trend_days=args.trend_days,
        )
    except ValueError as exc:
        print(f"参数错误：{exc}", file=sys.stderr)
        return 2
    finally:
        service.close()

    output_dir = Path(args.output_dir)
    saved_files: list[Path] = []
    stem = f"{_slugify(report['keyword'])}_{datetime.now().strftime('%Y%m%d_%H%M%S')}_{report['run_id'][:6]}"
    if args.format in {"json", "both"}:
        target = output_dir / f"{stem}_result.json"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(export_clean_json(report, include_raw=False), encoding="utf-8")
        saved_files.append(target)
    if args.format in {"csv", "both"}:
        target = output_dir / f"{stem}_items.csv"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(export_csv(report), encoding="utf-8")
        saved_files.append(target)
    if args.raw_json:
        target = Path(args.raw_json)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(report["raw_items"], ensure_ascii=False, indent=2), encoding="utf-8")
        saved_files.append(target)
    if args.html:
        target = export_standalone_html(report, args.html)
        saved_files.append(target)

    if args.json_stdout:
        print(export_clean_json(report, include_raw=False))
    else:
        stats = report["stats"]
        print(f"\nPriceLens · 关键词「{report['keyword']}」 · 模式：{report['mode']}（{report['transport']}）")
        print(report["source_notice"])
        print(
            f"原始 {stats['raw_count']} 条 → 同源去重 {stats['duplicate_count']} 条 / "
            f"无效剔除 {stats['invalid_count']} 条 / 推广过滤 {stats['filtered_count']} 条 → 有效 {stats['final_count']} 条"
        )
        if report["items"]:
            print(
                f"最低 {report['stats']['min_price']:.2f} 元 | 中位 {report['stats']['median_price']:.2f} 元 | "
                f"均值 {report['stats']['mean_price']:.2f} 元 | 最高性价比 {report['stats']['top_value_score']:.1f}/100"
            )
            print()
            print(_render_terminal_table(report, max(1, min(100, args.table_limit))))
            print("\n性价比推荐 Top 3（完整 URL）：")
            for index, item in enumerate(report["recommendations"], start=1):
                print(f"  {index}. [{item['platform']}] ¥{item['price']:.2f} · 得分 {item['value_score']:.1f} · {item['title']}")
                print(f"     {item['url']}")
        else:
            print("\n未获得有效商品。逐平台诊断如下（未使用演示数据兜底）：")
            for platform in report["platforms"]:
                print(f"  - {platform['label']} [{platform['status']}]：{platform['message']}")
        print("\n平台运行状态：")
        for platform in report["platforms"]:
            print(f"  - {platform['label']} [{platform['status']}] 原始 {platform['count']} / 有效 {platform['clean_count']} · {platform['elapsed_ms']} ms · {platform['message']}")
        if saved_files:
            print("\n导出文件：")
            for path in saved_files:
                print(f"  - {path.resolve()}")

    if args.mode == "live" and not report["items"]:
        return 3
    return 0


def run_adapters() -> int:
    print("PriceLens 采集环境自检\n")
    try:
        import requests  # noqa: F401
        import bs4  # noqa: F401
        http_ready = True
    except ImportError:
        http_ready = False
    playwright_ready = importlib.util.find_spec("playwright") is not None
    print(f"HTTP 直连依赖（requests + beautifulsoup4）：{'可用' if http_ready else '未安装，请 pip install -r requirements.txt'}")
    print(f"Playwright Python 包：{'已安装' if playwright_ready else '未安装（可选）：pip install -e \".[browser]\"'}")
    print("Chromium 二进制：使用 browser 模式时若未下载，请运行 playwright install chromium\n")
    for code, info in PLATFORMS.items():
        env_name = f"PRICE_SCOUT_{code.upper()}_COOKIE"
        alt_name = f"{code.upper()}_COOKIE"
        cookie_set = bool(os.environ.get(env_name) or os.environ.get(alt_name))
        state_env = os.environ.get(f"PRICE_SCOUT_{code.upper()}_STORAGE_STATE") or os.environ.get("PRICE_SCOUT_STORAGE_STATE")
        print(f"- {info['label']} ({code})：Cookie 环境变量 {'已配置（内容已隐藏）' if cookie_set else '未配置'}；StorageState {'已指定路径' if state_env else '未指定'}")
    print("\n注意：配置 Cookie 不代表平台一定放行。触发登录、滑块或访问频率限制时，工具会报告状态并停止该平台，不尝试绕过。")
    return 0


def run_export_sample(args: argparse.Namespace) -> int:
    target_dir = Path(args.output_dir)
    target_dir.mkdir(parents=True, exist_ok=True)
    service = PriceService(history_db=":memory:")
    try:
        report = service.get_initial_sample(limit=args.limit)
    finally:
        service.close()

    raw_path = target_dir / "sample_raw.json"
    result_path = target_dir / "sample_result.json"
    full_path = target_dir / "sample_report.json"
    html_path = target_dir / "sample_report.html"
    raw_path.write_text(json.dumps(report["raw_items"], ensure_ascii=False, indent=2), encoding="utf-8")
    clean_json = export_clean_json(report, include_raw=False)
    result_path.write_text(clean_json, encoding="utf-8")
    full_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    export_standalone_html(report, html_path)

    for path in (raw_path, result_path, full_path, html_path):
        print(f"已生成：{path.resolve()}")
    print(f"示例摘要：原始 {report['stats']['raw_count']} 条 → 有效 {report['stats']['final_count']} 条，最低 ¥{report['stats']['min_price']:.2f}")
    return 0


def main(argv: list[str] | None = None) -> int:
    raw_argv = list(sys.argv[1:] if argv is None else argv)
    # 支持直接 `price_tool.py "关键词"` 简写，同时保留标准子命令。
    if raw_argv and raw_argv[0] not in COMMAND_NAMES and not raw_argv[0].startswith("-"):
        raw_argv.insert(0, "collect")
    elif not raw_argv:
        raw_argv = ["--help"]

    parser = build_parser()
    args = parser.parse_args(raw_argv)
    if args.command == "collect":
        return run_collect(args)
    if args.command == "serve":
        from .web.server import run_server
        if not (0 <= args.port <= 65535):
            print("端口号须在 0–65535 之间", file=sys.stderr)
            return 2
        run_server(host=args.host, port=args.port, history_db=args.history_db, quiet=args.quiet)
        return 0
    if args.command == "adapters":
        return run_adapters()
    if args.command == "export-sample":
        return run_export_sample(args)
    parser.print_help()
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
