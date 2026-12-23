from __future__ import annotations

import csv
import io
import json
import os
import threading
import time
import uuid
from collections import OrderedDict
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
from typing import Any, Callable

from .analysis import annotate_items
from .cleaning import clean_records, product_to_dict
from .history import HistoryStore
from .models import PLATFORMS, utc_now_iso
from .adapters import create_adapter
from .adapters.demo import SAMPLE_KEYWORD, generate_demo_raw

MAX_LIMIT_PER_PLATFORM = 100


def default_history_path() -> Path:
    configured_env = os.environ.get("PRICE_SCOUT_DB")
    if configured_env:
        return Path(configured_env).expanduser()
    return Path(__file__).resolve().parent.parent / ".runtime" / "prices.db"


class PriceService:
    def __init__(
        self,
        history_db: str | Path | None = None,
        adapter_factory: Callable[..., Any] | None = None,
    ):
        self.history = HistoryStore(history_db or default_history_path())
        self.adapter_factory = adapter_factory or create_adapter
        self._cache: OrderedDict[str, dict[str, Any]] = OrderedDict()
        self._cache_lock = threading.Lock()

    def close(self) -> None:
        self.history.close()

    def _remember(self, report: dict[str, Any]) -> None:
        with self._cache_lock:
            self._cache[report["run_id"]] = report
            self._cache["last"] = report
            self._cache.move_to_end("last")
            while len(self._cache) > 61:
                self._cache.popitem(last=False)

    def _should_seed_demo(self, keyword: str) -> bool:
        try:
            with self.history._lock:
                row = self.history._conn.execute(
                    "SELECT COUNT(*) FROM price_snapshots WHERE keyword=? AND source_mode='demo' AND kind='demo_seed'",
                    (keyword,),
                ).fetchone()
            return not row or row[0] == 0
        except Exception:
            return False

    def get_report(self, run_id: str) -> dict[str, Any] | None:
        with self._cache_lock:
            return self._cache.get(run_id)

    def get_initial_sample(self, limit: int = 14) -> dict[str, Any]:
        # 固定 run_id，避免服务重启后演示样本在历史库无限追加同时间快照。
        report = self.collect(
            SAMPLE_KEYWORD,
            platforms=["jd", "taobao", "pdd"],
            mode="demo",
            transport="http",
            pages=2,
            limit=limit,
            trend_days=14,
            use_history=True,
            seed_history=True,
        )
        # 展示结果固定，但保留可读的运行标识。
        report["is_initial_sample"] = True
        self._remember(report)
        return report

    def collect(
        self,
        keyword: str,
        platforms: list[str] | None = None,
        mode: str = "demo",
        transport: str = "http",
        pages: int = 2,
        limit: int = 14,
        timeout: float = 12.0,
        delay: float = 0.8,
        enrich: bool = False,
        storage_state: str = "",
        headed: bool = False,
        use_history: bool = True,
        seed_history: bool = False,
        trend_days: int = 14,
    ) -> dict[str, Any]:
        keyword = " ".join(str(keyword or "").split()).strip()
        if not keyword or len(keyword) > 60:
            raise ValueError("关键词长度须为 1–60 个字符")
        selected = []
        for platform in platforms or ["jd", "taobao", "pdd"]:
            if platform not in PLATFORMS:
                raise ValueError(f"不支持的平台：{platform}")
            if platform not in selected:
                selected.append(platform)
        if not selected:
            raise ValueError("至少选择一个平台")
        if mode not in {"demo", "live"}:
            raise ValueError("mode 必须是 demo 或 live")
        if transport not in {"http", "browser"}:
            raise ValueError("transport 必须是 http 或 browser")
        pages = max(1, min(int(pages), 10))
        limit = max(1, min(int(limit), MAX_LIMIT_PER_PLATFORM))
        timeout = max(3.0, min(float(timeout), 60.0))
        delay = max(0.2, min(float(delay), 10.0))
        trend_days = max(2, min(int(trend_days), 90))

        started_mono = time.monotonic()
        collected_at = utc_now_iso()
        run_id = uuid.uuid4().hex[:16]

        if mode == "demo":
            raw_items, statuses = generate_demo_raw(keyword, selected, limit=limit)
            effective_transport = "fixture"
        else:
            raw_items = []
            statuses_by_platform: dict[str, Any] = {}
            max_workers = min(len(selected), 2 if transport == "browser" else 3)
            with ThreadPoolExecutor(max_workers=max_workers, thread_name_prefix="price-collect") as pool:
                future_map = {}
                for platform in selected:
                    adapter = self.adapter_factory(platform)
                    future = pool.submit(
                        adapter.fetch,
                        keyword,
                        pages=pages,
                        limit=limit,
                        timeout=timeout,
                        delay=delay,
                        transport=transport,
                        enrich=enrich and platform == "jd",
                        storage_state=storage_state,
                        headed=headed,
                    )
                    future_map[future] = platform
                for future in as_completed(future_map):
                    platform = future_map[future]
                    try:
                        result = future.result()
                    except Exception as exc:
                        from .models import PlatformFetchResult
                        result = PlatformFetchResult(
                            platform=platform, status="error",
                            message=f"调度异常：{type(exc).__name__}: {str(exc)[:120]}",
                        )
                    statuses_by_platform[platform] = result
            statuses = [statuses_by_platform[p] for p in selected if p in statuses_by_platform]
            for result in statuses:
                raw_items.extend(result.raw_items)
            effective_transport = transport

        products, cleaning_stats = clean_records(raw_items, source_mode=mode, collected_at=collected_at)
        analysis = annotate_items(products)
        items_payload = [product_to_dict(item) for item in products]
        recommendation_keys = {p.item_key for p in analysis["recommendations"]}
        recommendations_payload = [row for row in items_payload if row["item_key"] in recommendation_keys]
        recommendations_payload.sort(key=lambda row: -row["value_score"])

        platform_final_counts = {p: 0 for p in selected}
        for product in products:
            platform_final_counts[product.platform] = platform_final_counts.get(product.platform, 0) + 1

        platform_summary = []
        for result in statuses:
            summary = result.summary()
            summary["clean_count"] = platform_final_counts.get(result.platform, 0)
            platform_summary.append(summary)

        mode_statuses = {p["status"] for p in platform_summary}
        if not products:
            overall_status = "no_results"
        elif mode == "demo":
            overall_status = "demo"
        elif mode_statuses == {"ok"}:
            overall_status = "ok"
        else:
            overall_status = "partial"

        if use_history and self.history is not None:
            if mode == "demo" and (seed_history or self._should_seed_demo(keyword)):
                self.history.seed_demo_history(keyword, products, days=trend_days)
            self.history.record_run(run_id, keyword, mode, products, collected_at)
            trend = self.history.build_trend(keyword, mode, selected, days=trend_days)
        else:
            trend = self.history.build_trend(
                keyword, mode, selected, days=trend_days,
                fallback_items=products if not use_history else None,
                collected_at=collected_at,
                include_stored=False,
            ) if self.history is not None else {
                "dates": [collected_at[:10]], "date_labels": [collected_at[5:10]],
                "series": [], "overall_min": [analysis["stats"]["min_price"]],
                "overall_median": [analysis["stats"]["median_price"]], "point_days": 1,
                "observation_rows": len(products), "contains_simulated_history": mode == "demo",
                "source_mode": mode, "note": "未启用历史存储，仅显示当前截面。",
            }

        duration_ms = int((time.monotonic() - started_mono) * 1000)
        stats = {**analysis["stats"], **cleaning_stats}
        stats["lowest_item_key"] = items_payload[0]["item_key"] if items_payload else None
        stats["top_value_score"] = max((p.value_score for p in products), default=None)

        if mode == "demo":
            source_notice = "当前结果来自确定性演示样本，价格、销量、店铺评分及商品链接均非平台实时数据，仅用于验证清洗、排序、对比与图表流程。"
        elif overall_status == "no_results":
            source_notice = "实时采集未取得可用商品，未使用演示数据兜底。请查看下方各平台诊断（常见于登录态缺失、风控拦截或页面异步渲染）。"
        else:
            source_notice = "当前结果来自实时页面采集。价格可能受券、会员、补贴、规格与地区影响；销量/评价口径与店铺评分缺失情况已逐条标注。"

        report = {
            "schema_version": "1.0",
            "run_id": run_id,
            "keyword": keyword,
            "mode": mode,
            "transport": effective_transport,
            "status": overall_status,
            "collected_at": collected_at,
            "duration_ms": duration_ms,
            "parameters": {
                "platforms": selected, "pages": pages, "limit_per_platform": limit,
                "timeout": timeout, "delay": delay, "enrich_shop_rating": enrich,
                "trend_days": trend_days, "use_history": use_history,
            },
            "source_notice": source_notice,
            "stats": stats,
            "platforms": platform_summary,
            "items": items_payload,
            "recommendations": recommendations_payload,
            "default_compare_keys": analysis["default_compare_keys"],
            "score_model": analysis["score_model"],
            "trend": trend,
            "raw_items": [item.to_dict() for item in raw_items],
            "method_notes": [
                "排序默认按清洗后价格从低到高；相同价格按店铺评分、销量/评价热度排序。",
                "去重键为平台+商品ID（缺失时使用规范化链接），跨平台与跨店铺报价保留。",
                "京东搜索页公开数字通常是累计评价而非成交量，界面按 sales_metric 显示原始口径。",
                "店铺评分仅接受 0–5 分制数值；百分制好评率或超出范围数值不会被伪装成店铺评分。",
                "反爬与登录限制不会被绕过；实时失败时明确报错且不静默替换为演示数据。",
            ],
        }
        self._remember(report)
        return report


def export_csv(report: dict[str, Any]) -> str:
    output = io.StringIO()
    fieldnames = [
        "序号", "平台", "商品名称", "价格(元)", "原价(元)", "较中位价(%)", "销量/评价数值",
        "销量口径", "原始销量文本", "店铺评分", "店铺名称", "性价比得分", "标签", "商品链接",
        "来源模式", "采集时间", "质量备注",
    ]
    writer = csv.DictWriter(output, fieldnames=fieldnames, extrasaction="ignore")
    writer.writeheader()
    label_map = {key: value["label"] for key, value in PLATFORMS.items()}
    for index, item in enumerate(report.get("items", []), start=1):
        writer.writerow({
            "序号": index,
            "平台": label_map.get(item["platform"], item["platform"]),
            "商品名称": item["title"],
            "价格(元)": f"{item['price']:.2f}",
            "原价(元)": f"{item['original_price']:.2f}" if item.get("original_price") else "",
            "较中位价(%)": item.get("price_vs_median_pct", 0),
            "销量/评价数值": item["sales"] if item.get("sales") is not None else "",
            "销量口径": item.get("sales_metric", ""),
            "原始销量文本": item.get("raw_sales", ""),
            "店铺评分": item["shop_rating"] if item.get("shop_rating") is not None else "",
            "店铺名称": item.get("shop_name", ""),
            "性价比得分": item.get("value_score", 0),
            "标签": " / ".join(item.get("badges", [])),
            "商品链接": item.get("url", ""),
            "来源模式": report.get("mode", ""),
            "采集时间": report.get("collected_at", ""),
            "质量备注": "；".join(item.get("quality_notes", [])),
        })
    return "\ufeff" + output.getvalue()


def export_clean_json(report: dict[str, Any], include_raw: bool = True) -> str:
    payload = {key: value for key, value in report.items() if key != "raw_items"}
    if include_raw:
        payload["raw_items"] = report.get("raw_items", [])
    return json.dumps(payload, ensure_ascii=False, indent=2)
