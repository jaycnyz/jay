from __future__ import annotations

import math
import statistics
from typing import Any

from .cleaning import format_compact_number
from .models import PLATFORMS, Product


def quantile(values: list[float], q: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    position = (len(ordered) - 1) * q
    lower = math.floor(position)
    upper = math.ceil(position)
    if lower == upper:
        return ordered[int(position)]
    return ordered[lower] * (upper - position) + ordered[upper] * (position - lower)


def price_stats(items: list[Product]) -> dict[str, Any]:
    prices = [p.price for p in items]
    if not prices:
        return {
            "min_price": None, "max_price": None, "mean_price": None, "median_price": None,
            "p25_price": None, "p75_price": None, "std_price": None, "savings_vs_mean": None,
        }
    return {
        "min_price": round(min(prices), 2),
        "max_price": round(max(prices), 2),
        "mean_price": round(statistics.fmean(prices), 2),
        "median_price": round(statistics.median(prices), 2),
        "p25_price": round(quantile(prices, 0.25), 2),
        "p75_price": round(quantile(prices, 0.75), 2),
        "std_price": round(statistics.pstdev(prices), 2),
        "savings_vs_mean": round(statistics.fmean(prices) - min(prices), 2),
    }


def _minmax(values: list[float], inverse: bool = False, log: bool = False) -> list[float]:
    if not values:
        return []
    transformed = [math.log1p(v) for v in values] if log else list(values)
    low, high = min(transformed), max(transformed)
    span = high - low
    if span < 1e-12:
        return [1.0 for _ in values]
    result = [(v - low) / span for v in transformed]
    return [1.0 - v for v in result] if inverse else result


def _percentile_rank(value: float, population: list[float]) -> float:
    if len(population) <= 1:
        return 1.0
    below = sum(1 for item in population if item < value)
    equal = sum(1 for item in population if item == value)
    return (below + 0.5 * equal) / len(population)


def _build_reasons(product: Product, items: list[Product], stats: dict[str, Any], ranks: dict[str, float]) -> list[str]:
    reasons: list[str] = []
    median = stats["median_price"]
    minimum = stats["min_price"]
    if median and product.price == minimum:
        reasons.append(f"当前样本最低价，较中位价 ¥{median:.2f} 低 {(1 - product.price / median) * 100:.1f}%")
    elif median and product.price < median:
        reasons.append(f"低于样本中位价 {(1 - product.price / median) * 100:.1f}%，价格分位靠前")
    else:
        reasons.append(f"综合价格、店铺评分与销量/评价热度后得分最高")

    if product.shop_rating is not None:
        rating_text = f"店铺评分 {product.shop_rating:.1f}/5"
        if ranks.get("rating", 0) >= 0.65:
            rating_text += "，口碑位于样本前段"
        reasons.append(rating_text)
    else:
        reasons.append("店铺评分未公开，评分维度按样本中位值参与计算")

    if product.sales is not None:
        reasons.append(f"{product.sales_metric} {format_compact_number(product.sales)}，市场热度可验证")
    else:
        reasons.append(f"平台：{PLATFORMS[product.platform]['label']}，点击链接可二次核券后价")
    return reasons[:3]


def annotate_items(items: list[Product]) -> dict[str, Any]:
    if not items:
        return {
            "stats": price_stats(items), "recommendations": [], "default_compare_keys": [],
            "score_model": {
                "base_weights": {"price": 0.55, "shop_rating": 0.25, "sales": 0.20},
                "description": "价格逆向极差归一化 55%，店铺评分归一化 25%，log(1+销量/评价量) 归一化 20%；全样本缺失的维度移除权重，单条缺失值以该维度中位数填补。",
            },
        }

    prices = [p.price for p in items]
    price_components = _minmax(prices, inverse=True)
    ratings = [p.shop_rating for p in items if p.shop_rating is not None]
    rating_observed = [p.shop_rating for p in items if p.shop_rating is not None]
    rating_values = _minmax(rating_observed)
    sales_observed = [p.sales for p in items if p.sales is not None]
    sales_values = _minmax(sales_observed, log=True)

    rating_map = {id(item): value for item, value in zip((p for p in items if p.shop_rating is not None), rating_values)}
    sales_map = {id(item): value for item, value in zip((p for p in items if p.sales is not None), sales_values)}
    rating_median = statistics.median(rating_values) if rating_values else 0.5
    sales_median = statistics.median(sales_values) if sales_values else 0.5

    active_weights = {"price": 0.55}
    if ratings:
        active_weights["shop_rating"] = 0.25
    if sales_observed:
        active_weights["sales"] = 0.20
    weight_sum = sum(active_weights.values())

    stats = price_stats(items)
    median_price = stats["median_price"] or 0.0
    rating_sorted = sorted(ratings)
    sales_sorted = sorted(sales_observed)

    for index, item in enumerate(items):
        components = {"price": round(price_components[index], 4)}
        imputed: list[str] = []
        weighted = active_weights["price"] * price_components[index]
        if "shop_rating" in active_weights:
            rating_component = rating_map.get(id(item), rating_median)
            components["shop_rating"] = round(rating_component, 4)
            weighted += active_weights["shop_rating"] * rating_component
            if item.shop_rating is None:
                imputed.append("shop_rating")
        if "sales" in active_weights:
            sales_component = sales_map.get(id(item), sales_median)
            components["sales"] = round(sales_component, 4)
            weighted += active_weights["sales"] * sales_component
            if item.sales is None:
                imputed.append("sales")

        item.value_components = components
        item.imputed_fields = imputed
        item.value_score = round(100 * weighted / weight_sum, 1)
        item.price_vs_median_pct = round((item.price - median_price) / median_price * 100, 1) if median_price else 0.0

    ranked = sorted(items, key=lambda p: (-p.value_score, p.price, -(p.shop_rating or 0)))
    lowest_price = min(prices)
    rating_median_raw = statistics.median(rating_sorted) if rating_sorted else None
    sales_q75 = quantile(sales_sorted, 0.75) if sales_sorted else None

    for item in items:
        badges: list[str] = []
        if item is ranked[0]:
            badges.append("性价比首选")
        if item.price == lowest_price:
            badges.append("当前最低价")
        rating_rank = _percentile_rank(item.shop_rating, rating_sorted) if item.shop_rating is not None else 0
        sales_rank = _percentile_rank(float(item.sales), sales_sorted) if item.sales is not None else 0
        if (
            item.shop_rating is not None and rating_median_raw is not None
            and item.sales is not None and sales_q75 is not None
            and item.shop_rating >= rating_median_raw and item.sales >= sales_q75
            and item not in ranked[:1]
        ):
            badges.append("热销高口碑")
        item.badges = badges
        item.recommendation_reasons = _build_reasons(
            item, items, stats, {"rating": rating_rank, "sales": sales_rank}
        )

    # 每个平台补充一个该平台内部性价比最高项标签，便于跨平台决策。
    for platform in PLATFORMS:
        platform_items = [p for p in items if p.platform == platform]
        if platform_items:
            best = max(platform_items, key=lambda p: (p.value_score, -p.price))
            if "平台性价比优选" not in best.badges and len(best.badges) < 3:
                best.badges.append("平台性价比优选")

    recommendations = ranked[:3]
    default_compare: list[str] = []
    for platform in PLATFORMS:
        platform_items = [p for p in items if p.platform == platform]
        if platform_items:
            default_compare.append(platform_items[0].item_key)
    if not default_compare:
        default_compare = [p.item_key for p in recommendations]

    model_info = {
        "base_weights": {"price": 0.55, "shop_rating": 0.25, "sales": 0.20},
        "active_weights": {k: round(v / weight_sum, 4) for k, v in active_weights.items()},
        "imputed_count": sum(len(p.imputed_fields) for p in items),
        "formula": "score = 100 × Σ(wᵢ × componentᵢ) / Σwᵢ",
        "description": "价格越低得分越高（55%）；店铺评分按 0–5 分真实值归一化（25%）；销量/评价量先做 log(1+x) 压缩长尾再归一化（20%）。某维度整列缺失时不参与加权；单条缺失以该维度中位归一值填补，原字段仍显示为空。",
        "caveat": "性价比分数只在同一搜索样本内可比；不同容量、版本、套装或服务条款需要先核对规格，不能替代商品参数审查。",
    }
    return {"stats": stats, "recommendations": recommendations, "default_compare_keys": default_compare, "score_model": model_info}
