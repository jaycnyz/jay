from __future__ import annotations

import hashlib
import math
import random
import sqlite3
import statistics
import threading
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from typing import Any

from .models import PLATFORMS, Product


class HistoryStore:
    def __init__(self, path: str | Path):
        self.path = str(path)
        if self.path != ":memory:":
            Path(self.path).expanduser().resolve().parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._conn = sqlite3.connect(self.path, timeout=15, check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        with self._lock:
            if self.path != ":memory:":
                self._conn.execute("PRAGMA journal_mode=WAL")
            self._conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS price_snapshots (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id TEXT NOT NULL,
                    keyword TEXT NOT NULL,
                    source_mode TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    item_key TEXT NOT NULL,
                    item_id TEXT NOT NULL DEFAULT '',
                    title TEXT NOT NULL,
                    shop_name TEXT NOT NULL DEFAULT '',
                    price REAL NOT NULL,
                    sales INTEGER,
                    shop_rating REAL,
                    captured_at TEXT NOT NULL,
                    captured_date TEXT NOT NULL,
                    kind TEXT NOT NULL DEFAULT 'run',
                    UNIQUE(run_id, platform, item_key)
                );
                CREATE INDEX IF NOT EXISTS idx_price_history_lookup
                    ON price_snapshots(keyword, source_mode, captured_date);
                """
            )
            self._conn.commit()

    def close(self) -> None:
        with self._lock:
            self._conn.close()

    def record_run(self, run_id: str, keyword: str, source_mode: str, items: list[Product], collected_at: str) -> int:
        captured_date = collected_at[:10]
        rows = [
            (
                run_id, keyword, source_mode, item.platform, item.item_key, item.item_id, item.title,
                item.shop_name, item.price, item.sales, item.shop_rating, collected_at, captured_date, "run",
            )
            for item in items
        ]
        with self._lock, self._conn:
            self._conn.executemany(
                """
                INSERT OR REPLACE INTO price_snapshots (
                    run_id, keyword, source_mode, platform, item_key, item_id, title, shop_name,
                    price, sales, shop_rating, captured_at, captured_date, kind
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                rows,
            )
        return len(rows)

    def seed_demo_history(self, keyword: str, items: list[Product], days: int = 14) -> bool:
        with self._lock:
            exists = self._conn.execute(
                "SELECT 1 FROM price_snapshots WHERE keyword=? AND source_mode='demo' AND kind='demo_seed' LIMIT 1",
                (keyword,),
            ).fetchone()
        if exists or not items:
            return False

        selected: list[Product] = []
        for platform in PLATFORMS:
            selected.extend([p for p in items if p.platform == platform][:6])
        if not selected:
            selected = items[:18]

        today = datetime.now(timezone.utc).date()
        rows = []
        for offset in range(max(2, days - 1), 0, -1):
            day = today - timedelta(days=offset)
            captured_at = f"{day.isoformat()}T12:00:00+00:00"
            for item in selected:
                digest = hashlib.sha256(f"{keyword}|{item.item_key}|{day.isoformat()}".encode()).digest()
                rng = random.Random(int.from_bytes(digest[:8], "big"))
                wave = 0.045 * math.sin((offset + (digest[8] % 7)) / 2.4)
                promotion = -0.07 if offset in {7, 6, 3} and digest[9] % 3 != 0 else 0.0
                factor = 1.0 + wave + rng.uniform(-0.035, 0.035) + promotion + (offset / max(days, 1)) * 0.025
                price = round(max(1.0, item.price * factor), 2)
                sales = int(item.sales * rng.uniform(0.78, 0.96)) if item.sales is not None else None
                rating = item.shop_rating
                rows.append((
                    f"demo-seed-{keyword}-{day.isoformat()}", keyword, "demo", item.platform, item.item_key,
                    item.item_id, item.title, item.shop_name, price, sales, rating, captured_at, day.isoformat(), "demo_seed",
                ))
        with self._lock, self._conn:
            self._conn.executemany(
                """
                INSERT OR IGNORE INTO price_snapshots (
                    run_id, keyword, source_mode, platform, item_key, item_id, title, shop_name,
                    price, sales, shop_rating, captured_at, captured_date, kind
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                rows,
            )
        return True

    def query_rows(self, keyword: str, source_mode: str, days: int = 14) -> list[dict[str, Any]]:
        start_date = (datetime.now(timezone.utc).date() - timedelta(days=max(1, days) - 1)).isoformat()
        with self._lock:
            cursor = self._conn.execute(
                """
                SELECT run_id, platform, item_key, title, price, sales, shop_rating, captured_at, captured_date, kind
                FROM price_snapshots
                WHERE keyword=? AND source_mode=? AND captured_date>=?
                ORDER BY captured_date ASC, captured_at ASC
                """,
                (keyword, source_mode, start_date),
            )
            return [dict(row) for row in cursor.fetchall()]

    def build_trend(
        self,
        keyword: str,
        source_mode: str,
        platforms: list[str],
        days: int = 14,
        fallback_items: list[Product] | None = None,
        collected_at: str = "",
        include_stored: bool = True,
    ) -> dict[str, Any]:
        rows = self.query_rows(keyword, source_mode, days) if source_mode and include_stored else []
        if not rows and fallback_items is not None:
            captured_date = (collected_at or date.today().isoformat())[:10]
            rows = [
                {
                    "platform": item.platform, "item_key": item.item_key, "price": item.price,
                    "captured_at": collected_at, "captured_date": captured_date, "kind": "fallback",
                }
                for item in fallback_items
            ]

        daily: dict[str, dict[tuple[str, str], dict[str, Any]]] = defaultdict(dict)
        for row in sorted(rows, key=lambda r: r["captured_at"]):
            daily[row["captured_date"]][(row["platform"], row["item_key"])] = row
        dates = sorted(daily)[-max(1, days):]
        active_platforms = [p for p in PLATFORMS if p in platforms or any(r["platform"] == p for r in rows)]
        series = []
        for platform in active_platforms:
            values: list[float | None] = []
            counts: list[int] = []
            for day in dates:
                records = [row for (plat, _), row in daily[day].items() if plat == platform]
                values.append(round(min(r["price"] for r in records), 2) if records else None)
                counts.append(len(records))
            series.append({
                "platform": platform,
                "name": f"{PLATFORMS[platform]['label']}每日最低",
                "short_name": PLATFORMS[platform]["label"],
                "color": PLATFORMS[platform]["color"],
                "data": values,
                "counts": counts,
            })

        overall_min: list[float | None] = []
        overall_median: list[float | None] = []
        for day in dates:
            prices = [row["price"] for row in daily[day].values()]
            overall_min.append(round(min(prices), 2) if prices else None)
            overall_median.append(round(statistics.median(prices), 2) if prices else None)

        contains_simulated = any(row.get("kind") == "demo_seed" for row in rows) or source_mode == "demo"
        if source_mode == "demo":
            note = "演示趋势包含明确标记的模拟历史点位，用于展示图表与历史库结构；不代表平台真实历史价格。"
        else:
            note = "实时趋势来自本地 SQLite 真实运行快照；按天保留每件商品最新一次记录，多次运行会逐渐形成历史曲线。"
        return {
            "dates": dates,
            "date_labels": [day[5:] for day in dates],
            "series": series,
            "overall_min": overall_min,
            "overall_median": overall_median,
            "point_days": sum(1 for day in dates if daily[day]),
            "observation_rows": len(rows),
            "contains_simulated_history": contains_simulated,
            "source_mode": source_mode,
            "note": note,
        }
