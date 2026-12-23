from __future__ import annotations

from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone
from typing import Any

PLATFORMS: dict[str, dict[str, str]] = {
    "jd": {"label": "京东", "short": "JD", "color": "#e1251b", "base_url": "https://www.jd.com"},
    "taobao": {"label": "淘宝/天猫", "short": "淘", "color": "#ff6a00", "base_url": "https://www.taobao.com"},
    "pdd": {"label": "拼多多", "short": "拼", "color": "#e02e24", "base_url": "https://www.pinduoduo.com"},
}


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def utc_today() -> str:
    return datetime.now(timezone.utc).date().isoformat()


@dataclass
class RawItem:
    platform: str
    title: str
    price: Any = None
    sales: Any = None
    shop_rating: Any = None
    shop_name: str = ""
    url: str = ""
    item_id: str = ""
    image_url: str = ""
    source_page: int = 1
    position: int = 0
    is_ad: bool = False
    sales_metric: str = "销量"
    extra: dict[str, Any] = field(default_factory=dict)

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class Product:
    item_key: str
    platform: str
    item_id: str
    title: str
    price: float
    original_price: float | None
    sales: int | None
    sales_text: str
    sales_metric: str
    shop_rating: float | None
    shop_name: str
    url: str
    source_page: int
    position: int
    source_mode: str
    collected_at: str
    raw_price: Any = None
    raw_sales: Any = None
    raw_shop_rating: Any = None
    quality_notes: list[str] = field(default_factory=list)
    merged_duplicates: int = 0
    value_score: float = 0.0
    value_components: dict[str, float] = field(default_factory=dict)
    imputed_fields: list[str] = field(default_factory=list)
    badges: list[str] = field(default_factory=list)
    recommendation_reasons: list[str] = field(default_factory=list)
    price_vs_median_pct: float = 0.0

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class PlatformFetchResult:
    platform: str
    status: str
    raw_items: list[RawItem] = field(default_factory=list)
    message: str = ""
    elapsed_ms: int = 0
    request_count: int = 0
    source_url: str = ""
    extra: dict[str, Any] = field(default_factory=dict)

    def summary(self) -> dict[str, Any]:
        info = PLATFORMS.get(self.platform, {})
        return {
            "platform": self.platform,
            "label": info.get("label", self.platform),
            "color": info.get("color", "#64748b"),
            "status": self.status,
            "count": len(self.raw_items),
            "message": self.message,
            "elapsed_ms": self.elapsed_ms,
            "request_count": self.request_count,
            "source_url": self.source_url,
        }
