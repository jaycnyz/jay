from __future__ import annotations

import hashlib
import random
from typing import Any

from ..models import PLATFORMS, PlatformFetchResult, RawItem

SAMPLE_KEYWORD = "无线降噪耳机"

# 仅用于离线演示、界面预览与解析后管线验证，全部在界面上明确标记为非实时数据。
CURATED: dict[str, list[dict[str, Any]]] = {
    "jd": [
        ("索尼（SONY）WH-1000XM5 头戴式无线降噪耳机 黑色", "¥2,499.00", "2.6万+", 4.9, "索尼京东自营旗舰店", "100086512301", 2699),
        ("漫步者（EDIFIER）W820NB 双金标版 主动降噪蓝牙耳机", "¥369.00", "5.2万+", 4.8, "漫步者京东自营旗舰店", "100063218877", 399),
        ("Bose QuietComfort Ultra 消噪耳机 头戴式蓝牙降噪", "¥3,099.00", "1.1万+", 4.8, "Bose京东自营旗舰店", "100071802345", 3599),
        ("华为 FreeBuds Pro 4 悦彰耳机 无线蓝牙耳机降噪", "¥1,449.00", "3.4万+", 4.9, "华为京东自营官方旗舰店", "100159884201", 1499),
        ("小米（MI）Xiaomi Buds 5 Pro 真无线降噪耳机", "¥1,199.00", "2.2万+", 4.8, "小米京东自营旗舰店", "100138772190", 1299),
        ("声阔 Soundcore Space One Pro 头戴式降噪耳机", "¥999.00", "8600+", 4.8, "声阔京东自营旗舰店", "100112904578", 1299),
        ("JBL TOUR ONE M2 头戴式主动降噪蓝牙耳机", "¥1,899.00", "7600+", 4.7, "JBL京东自营官方旗舰店", "100058441209", 2299),
        ("倍思 Baseus H1i 头戴式主动降噪蓝牙耳机 金标认证", "¥199.00", "10万+", 4.7, "倍思京东自营旗舰店", "100092771654", 249),
        ("绿联 HiTune Max5c 头戴式主动降噪蓝牙耳机", "¥169.00", "4.7万+", 4.8, "绿联京东自营旗舰店", "100120339812", 199),
        ("森海塞尔 MOMENTUM 4 无线大馒头4 主动降噪耳机", "¥2,199.00", "9800+", 4.8, "森海塞尔京东自营旗舰店", "100071560023", 2699),
        ("Beats Studio Pro 无线头戴式蓝牙耳机 降噪耳机", "¥2,399.00", "1.5万+", 4.8, "Beats京东自营旗舰店", "100066128734", 2899),
    ],
    "taobao": [
        ("Sony/索尼 WH-1000XM5 头戴式无线蓝牙降噪耳机旗舰", "¥2599.00", "1.9万人付款", 4.9, "索尼官方旗舰店", "728519430021", 2999),
        ("漫步者W820NB双金标主动降噪无线蓝牙耳机头戴式", "券后¥349.00", "4.6万人付款", 4.8, "漫步者官方旗舰店", "690128475522", 399),
        ("Bose QC Ultra消噪耳机无线蓝牙头戴式主动降噪耳机", "¥3199", "8600+人付款", 4.8, "Bose官方旗舰店", "736019284411", 3599),
        ("Soundcore声阔Space One声阔漫游S1头戴式降噪耳机", "¥899.00", "2.1万人付款", 4.9, "soundcore声阔旗舰店", "710449382015", 1099),
        ("华为FreeBuds Pro 4无线蓝牙耳机悦彰高解析无损音质", "¥1,499", "3.1万人付款", 4.9, "华为官方旗舰店", "742018356799", 1499),
        ("森海塞尔MOMENTUM4无线耳机大馒头四蓝牙降噪耳机", "2399.00", "1.2万人付款", 4.8, "森海塞尔旗舰店", "689215073441", 2799),
        ("倍思h1i头戴式耳机主动降噪无线蓝牙耳麦金标音质", "¥219.00", "8.3万人付款", 4.8, "baseus倍思旗舰店", "731098562218", 259),
        ("QCY H3 Pro主动降噪头戴式蓝牙耳机无线电竞长续航", "¥239.90", "2.7万人付款", 4.7, "qcy旗舰店", "745210983667", 299),
        ("唐麦H5 Max头戴式主动降噪蓝牙耳机无线游戏耳麦", "¥329", "1.6万人付款", 4.7, "唐麦旗舰店", "739551820144", 399),
        ("Apple/苹果 AirPods Max 无线蓝牙耳机 主动降噪", "¥3899.00", "1.1万人付款", 4.9, "Apple Store 官方旗舰店", "703829104567", 3999),
        ("小米Buds5Pro真无线降噪蓝牙耳机WiFi版无损音质", "¥1299.00", "9500+人付款", 4.8, "小米官方旗舰店", "748209155613", 1299),
    ],
    "pdd": [
        ("索尼WH-1000XM5头戴式无线蓝牙降噪耳机XM5国行", "2199.00", "已拼1.3万+件", 4.9, "品牌好货数码专营店", "680192345611", 2599),
        ("漫步者W820NB双金标主动降噪耳机头戴式蓝牙耳机", "¥319", "已拼 2.8万件", 4.8, "漫步者品牌好货店", "651928304415", 369),
        ("Bose QC45 二代消噪耳机无线蓝牙头戴式降噪耳麦", "¥1599", "已拼6800+件", 4.8, "Bose品牌授权店", "659018273644", 1999),
        ("小米Buds 5 半入耳式主动降噪蓝牙耳机独立录音", "¥699.00", "已拼1.9万件", 4.7, "小米品牌好货店", "672019384551", 799),
        ("绿联HiTune Max5c主动降噪头戴式蓝牙耳机长续航", "149.9", "已拼3.6万+件", 4.8, "绿联数码官方旗舰店", "663819204477", 179),
        ("QCY H3 主动降噪头戴蓝牙耳机重低音无线耳麦", "¥189.90", "已拼4.2万件", 4.7, "QCY数码官方旗舰店", "654028391166", 229),
        ("倍思H1i头戴式主动降噪耳机蓝牙无线超长续航", "¥179", "已拼2.4万+件", 4.8, "倍思品牌好货店", "677120394855", 209),
        ("OPPO Enco X3 真无线降噪蓝牙耳机旗舰音质耳机", "¥899", "已拼9600+件", 4.8, "OPPO官方授权店", "681920374561", 999),
        ("弱水时砂琉璃X真无线主动降噪蓝牙耳机高音质", "¥299", "已拼1.5万件", 4.7, "弱水时砂数码店", "659183027465", 369),
        ("FIIL CC Pro2 真无线主动降噪蓝牙耳机金属耳机", "¥399.00", "已拼7400件", 4.7, "FIIL影音旗舰店", "662091837455", 499),
        ("万魔 SonoFlow 头戴式主动降噪蓝牙耳机长续航", "¥399", "已拼6200件", 4.8, "1MORE万魔数码店", "668201948573", 499),
    ],
}


def _hash_seed(*parts: str) -> int:
    return int.from_bytes(hashlib.sha256("|".join(parts).encode("utf-8")).digest()[:8], "big")


def _url_for(platform: str, item_id: str) -> str:
    if platform == "jd":
        return f"https://item.jd.com/{item_id}.html"
    if platform == "taobao":
        return f"https://detail.tmall.com/item.htm?id={item_id}" if int(item_id[-1]) % 2 else f"https://item.taobao.com/item.htm?id={item_id}"
    return f"https://mobile.yangkeduo.com/goods.html?goods_id={item_id}"


def _make_curated_items(keyword: str, platform: str, limit: int) -> list[RawItem]:
    catalog = CURATED[platform]
    if limit <= 4:
        selected = catalog[:limit]
        return [
            RawItem(
                platform=platform, title=row[0], price=row[1], sales=row[2], shop_rating=row[3],
                shop_name=row[4], url=_url_for(platform, row[5]), item_id=row[5], source_page=1, position=i + 1,
                sales_metric="累计评价" if platform == "jd" else ("付款人数" if platform == "taobao" else "已拼件数"),
            )
            for i, row in enumerate(selected)
        ]

    dup_slots = 1 if limit >= 5 else 0
    invalid_slots = 1 if limit >= 6 else 0
    ad_slots = 1 if limit >= 10 else 0
    valid_slots = max(1, limit - dup_slots - invalid_slots - ad_slots)
    rng = random.Random(_hash_seed(keyword, platform, "curated"))
    pool = list(catalog)
    rng.shuffle(pool)
    items: list[RawItem] = []
    for index, row in enumerate(pool):
        if index >= valid_slots:
            break
        title, price, sales, rating, shop, item_id, original_price = row
        url = _url_for(platform, item_id) + ("&spm=demo.card" if "?" in _url_for(platform, item_id) else "?spm=demo.card")
        url += "&utm_source=demo_preview"
        current_price: Any = price
        if index % 4 == 2:
            current_price = price.replace("券后", "").replace(",", "").replace("¥", "")
        raw_rating: Any = rating
        if index == 3:
            raw_rating = "5.8"  # 异常评分只降级该字段，不误杀整条商品
        items.append(RawItem(
            platform=platform, title=title, price=current_price, sales=sales,
            shop_rating=raw_rating, shop_name=shop, url=url, item_id=item_id,
            source_page=1 if index < 7 else 2, position=index + 1,
            sales_metric="累计评价" if platform == "jd" else ("付款人数" if platform == "taobao" else "已拼件数"),
            extra={"original_price": original_price},
        ))

    # 跨页同源重复：价格略低，并携带店铺评分，用于验证合并与去重逻辑。
    for _ in range(dup_slots):
        source = items[0]
        items.append(RawItem(
            platform=platform, title="【百亿补贴/活动价】" + source.title if platform != "jd" else source.title,
            price=f"¥{float(str(source.price).replace('¥', '').replace('券后', '').replace(',', '')) * 0.97:.2f}",
            sales=source.sales, shop_rating=source.shop_rating, shop_name=source.shop_name,
            url=source.url.split("?")[0] + ("?utm_medium=duplicate" if platform != "taobao" else "?id=" + source.item_id + "&spm=dup"),
            item_id=source.item_id, source_page=source.source_page + 1, position=len(items) + 1,
            sales_metric=source.sales_metric, extra=dict(source.extra),
        ))

    for bad_index in range(invalid_slots):
        bad_price = ["¥0.00", "¥--", "-1.00"][bad_index % 3]
        items.append(RawItem(
            platform=platform, title=f"{keyword} 无效价格测试条目 {platform}-{bad_index + 1}",
            price=bad_price, sales="99", shop_rating=4.8, shop_name="演示测试店铺",
            url=_url_for(platform, str(int(items[0].item_id) + 900 + bad_index)),
            item_id=str(int(items[0].item_id) + 900 + bad_index), source_page=2,
            position=len(items) + 1, sales_metric="销量",
        ))

    for ad_index in range(ad_slots):
        items.append(RawItem(
            platform=platform, title=f"{keyword} 广告推广测试商品（非自然排序） {ad_index + 1}",
            price=f"¥{99 + ad_index * 30}", sales="10万+", shop_rating=4.9, shop_name="推广测试旗舰店",
            url=_url_for(platform, str(int(items[0].item_id) + 700 + ad_index)),
            item_id=str(int(items[0].item_id) + 700 + ad_index), source_page=1,
            position=len(items) + 1, is_ad=True, sales_metric="销量",
        ))
    page_one = [item for item in items if item.source_page == 1]
    later_pages = [item for item in items if item.source_page != 1]
    rng.shuffle(page_one)
    rng.shuffle(later_pages)
    return (page_one + later_pages)[:limit]


def _make_generic_items(keyword: str, platform: str, limit: int) -> list[RawItem]:
    rng = random.Random(_hash_seed(keyword, platform, "generic-v2"))
    variants = ["标准版", "Pro 旗舰版", "轻享版", "长续航版", "高配版", "官方套装", "升级款", "经典款", "便携版", "尊享版", "青春版", "Max 版"]
    brands = ["森屿", "北辰", "极光智造", "简舟", "云际", "青禾", "拓界", "星澜", "原音", "慕白", "山海", "知行"]
    price_ranges = {"jd": (169, 3299), "taobao": (119, 2899), "pdd": (89, 2399)}
    low, high = price_ranges[platform]
    base: list[RawItem] = []
    anomaly_target = min(3, max(1, limit // 4)) if limit >= 4 else 0
    valid_target = max(1, limit - anomaly_target)
    id_prefix = {"jd": "100", "taobao": "735", "pdd": "680"}[platform]

    for index in range(valid_target * 2 + 4):
        brand = brands[index % len(brands)]
        variant = variants[(index // len(brands)) % len(variants)]
        title = f"{brand} {keyword} {variant} {index + 1:02d}款"
        numeric_price = rng.uniform(low, high)
        price: Any = f"¥{numeric_price:,.2f}" if index % 3 == 0 else round(numeric_price, 1)
        sales_options: list[Any] = [
            f"{rng.uniform(0.3, 9.8):.1f}万人付款" if platform == "taobao" else f"已拼{rng.uniform(0.2, 6.5):.1f}万件",
            rng.randint(800, 85000),
            None if index % 13 == 0 else f"{rng.randint(2, 90)}00+",
        ]
        sales = sales_options[index % len(sales_options)]
        rating: Any = round(rng.uniform(4.5, 5.0), 1) if index % 6 != 4 else None
        shop_suffix = {"jd": "京东自营演示店", "taobao": "天猫演示旗舰店", "pdd": "品牌演示店"}[platform]
        item_id = f"{id_prefix}{_hash_seed(keyword, platform, str(index)) % 100_000_000:08d}"[:12]
        item_id = (item_id + str(index % 10))[:12]
        url = _url_for(platform, item_id) + ("&spm=mock" if "?" in _url_for(platform, item_id) else "?spm=mock")
        base.append(RawItem(
            platform=platform, title=title, price=price, sales=sales, shop_rating=rating,
            shop_name=f"{brand}·{shop_suffix}", url=url, item_id=item_id,
            source_page=1 if index < 20 else 2, position=index + 1,
            sales_metric="销量" if platform != "taobao" else "付款人数",
        ))

    # 控制原始长度严格不超过 limit，同时稳定包含重复与异常样例。
    valid_take = max(1, valid_target)
    chosen = base[:valid_take]
    raw = chosen[:max(1, limit - anomaly_target)]
    if anomaly_target >= 1 and limit >= 3 and chosen:
        dup = chosen[-1]
        raw.append(RawItem(**{**dup.__dict__, "source_page": dup.source_page + 1, "position": len(raw) + 1}))
    if anomaly_target >= 2 and limit >= 5:
        raw.append(RawItem(
            platform=platform, title=f"{keyword} 缺价演示记录", price="暂无报价", sales=None, shop_rating=None,
            shop_name="演示测试", url=_url_for(platform, str(int(chosen[0].item_id) + 77)),
            item_id=str(int(chosen[0].item_id) + 77), source_page=2, position=len(raw) + 1,
        ))
    if anomaly_target >= 3 and limit >= 9:
        raw.append(RawItem(
            platform=platform, title=f"{keyword} 推广位演示", price=round(low * 0.8, 2), sales="5万+",
            shop_rating=4.9, shop_name="推广演示", url=_url_for(platform, str(int(chosen[0].item_id) + 88)),
            item_id=str(int(chosen[0].item_id) + 88), source_page=1, position=len(raw) + 1, is_ad=True,
        ))
    return raw[:limit]


def generate_demo_raw(keyword: str, platforms: list[str], limit: int = 14) -> tuple[list[RawItem], list[PlatformFetchResult]]:
    cleaned_platforms = [p for p in platforms if p in PLATFORMS]
    per_platform = max(1, min(100, int(limit)))
    all_items: list[RawItem] = []
    statuses: list[PlatformFetchResult] = []
    is_sample = keyword.strip() == SAMPLE_KEYWORD
    for platform in cleaned_platforms:
        items = (
            _make_curated_items(keyword, platform, per_platform)
            if is_sample
            else _make_generic_items(keyword, platform, per_platform)
        )
        all_items.extend(items)
        statuses.append(PlatformFetchResult(
            platform=platform, status="demo", raw_items=items,
            message=f"确定性演示样本 {len(items)} 条（非 {PLATFORMS[platform]['label']} 实时返回；链接为示例构造地址）",
            elapsed_ms=12 + (len(platform) * 7), request_count=0,
            source_url=_url_for(platform, items[0].item_id) if items else "",
        ))
    return all_items, statuses
