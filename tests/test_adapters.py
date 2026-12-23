import json

import requests

from price_scout.adapters.base import detect_access_issue
from price_scout.adapters.common import extract_embedded_items, items_from_json
from price_scout.adapters.jd import JDAdapter
from price_scout.adapters.pdd import PDDAdapter
from price_scout.adapters.taobao import TaobaoAdapter
from price_scout.cleaning import clean_records


class FakeResponse:
    def __init__(self, text="", status_code=200, url="https://example.test", payload=None, headers=None):
        self.text = text
        self.status_code = status_code
        self.url = url
        self._payload = payload
        self.headers = headers or {}

    def json(self):
        if self._payload is not None:
            return self._payload
        return json.loads(self.text)


class FakeSession:
    def __init__(self, handler):
        self.handler = handler
        self.headers = {}
        self.calls = []

    def get(self, url, params=None, headers=None, timeout=None, allow_redirects=True):
        self.calls.append({"url": url, "params": params, "headers": headers, "timeout": timeout})
        result = self.handler(url, params, headers)
        if isinstance(result, Exception):
            raise result
        return result


def test_jd_dom_missing_price_batch_enrichment_and_review_metric():
    html = """
    <ul>
      <li class="gl-item" data-sku="100012345678" data-price="">
        <div class="p-name"><a href="//item.jd.com/100012345678.html" title="索尼降噪耳机"><em>索尼 WH 降噪耳机</em></a></div>
        <div class="p-price"><strong><i></i></strong></div>
        <div class="p-commit"><a href="#">2.1万+条评价</a></div>
        <div class="p-shop"><a data-shopid="88">索尼自营店</a></div>
      </li>
    </ul>
    """

    def handler(url, params, headers):
        if "p.3.cn/prices/mgets" in url:
            assert "J_100012345678" in params["skuIds"]
            return FakeResponse(payload=[{"id": "J_100012345678", "p": "2499.00"}])
        return FakeResponse(html, url=url)

    adapter = JDAdapter(session=FakeSession(handler), sleeper=lambda _: None)
    result = adapter.fetch("耳机", pages=1, limit=5)
    assert result.status == "ok"
    assert len(result.raw_items) == 1
    assert result.raw_items[0].price == "¥2499.00"
    assert result.raw_items[0].sales_metric == "累计评价"
    cleaned, _ = clean_records(result.raw_items)
    assert cleaned[0].price == 2499.0 and cleaned[0].sales == 21000


def test_jd_optional_shop_rating_enrichment():
    html = """
    <li class="gl-item" data-sku="12345678"><div class="p-name"><a href="https://item.jd.com/12345678.html">京东自营耳机商品</a></div>
    <div class="p-price">¥199.00</div><div class="p-shop">测试店铺</div></li>
    """

    def handler(url, params, headers):
        if "item.jd.com/12345678" in url:
            return FakeResponse('{"shopInfo":{"commentScore":"4.86"}}', url=url)
        return FakeResponse(html, url=url)

    adapter = JDAdapter(session=FakeSession(handler), sleeper=lambda _: None)
    result = adapter.fetch("耳机", pages=1, limit=3, enrich=True)
    assert result.raw_items[0].shop_rating == "4.86"


def test_taobao_embedded_json_shop_info_and_dom_fallback():
    html = """
    <script>
    window.__INIT_DATA__ = {"data":{"resultList":[{"item":{
      "itemId":"712345678901","title":"<span>索尼</span> WH-1000XM5 降噪耳机",
      "priceShow":{"priceText":"2,499.00"},"realSales":"1.8万人付款",
      "shopInfo":{"shopName":"索尼官方旗舰店","dsr":"4.9"}
    }}]}};
    </script>
    """
    items = extract_embedded_items(html, "taobao")
    assert len(items) >= 1
    matched = [i for i in items if i.item_id == "712345678901"][0]
    assert matched.price == "2,499.00" and matched.shop_name == "索尼官方旗舰店" and matched.shop_rating == "4.9"
    assert "<span>" not in matched.title

    dom_html = """
    <div class="Card--doubleCardWrapper--abc">
      <a href="https://detail.tmall.com/item.htm?id=9988776655&spm=a"><div>漫步者主动降噪蓝牙耳机双金标长续航</div></a>
      <span>漫步者官方旗舰店</span><span>券后¥349.00</span><span>4.6万人付款</span>
    </div>
    """
    dom_items = TaobaoAdapter(sleeper=lambda _: None).parse_html(dom_html)
    assert len(dom_items) == 1
    assert dom_items[0].item_id == "9988776655"
    assert dom_items[0].price == "¥349.00"
    assert dom_items[0].title != "券后¥349.00"


def test_pdd_embedded_price_cents_and_mall_fields():
    html = """
    <script>window.rawData = {"store":{"goodsList":[
      {"goods_id":6655443322,"goods_name":"索尼XM5头戴式降噪耳机国行",
       "min_group_price":199900,"market_price":"259900","price":199900,
       "sales_tip":"已拼1.2万件","mall":{"mall_name":"数码专营店","mall_score":4.8}},
      {"goods_id":6655443399,"goods_name":"低价配件耳机保护套硅胶","price":"990","sales_tip":"已拼99件"}
    ]}};</script>
    """
    items = PDDAdapter(sleeper=lambda _: None).parse_html(html) + extract_embedded_items(html, "pdd")
    cleaned, _ = clean_records(items, source_mode="live")
    by_id = {p.item_id: p for p in cleaned}
    main = by_id["6655443322"]
    assert main.price == 1999.0
    assert main.original_price == 2599.0
    assert main.sales == 12000 and main.shop_rating == 4.8
    assert by_id["6655443399"].price == 9.9
    assert all("goods.html?goods_id=" in p.url for p in cleaned)


def test_nested_json_from_browser_response_uses_platform_mapping():
    payload = {"result": [{"goodsId": "123456789", "goodsName": "PDD 接口降噪耳机商品", "groupPrice": 88800, "salesTip": "已拼3000件"}]}
    items = items_from_json(payload, "pdd")
    assert len(items) == 1 and items[0].price == 888.0 and items[0].item_id == "123456789"


def test_access_issue_classification():
    assert detect_access_issue("https://passport.jd.com/new/login.aspx", "")[0] == "login_required"
    assert detect_access_issue("https://s.taobao.com/search", "请先完成安全验证，滑动验证")[0] == "anti_bot"
    assert detect_access_issue("https://search.jd.com/Search", "正常商品列表页") is None


def test_live_blocked_login_http_and_network_errors_are_structured():
    adapter = TaobaoAdapter(session=FakeSession(lambda u, p, h: FakeResponse("请完成安全验证 滑动验证", url=u)), sleeper=lambda _: None)
    assert adapter.fetch("耳机").status == "anti_bot"

    adapter = TaobaoAdapter(session=FakeSession(lambda u, p, h: FakeResponse("登录", url="https://login.taobao.com/member/login.jhtml")), sleeper=lambda _: None)
    assert adapter.fetch("耳机").status == "login_required"

    adapter = PDDAdapter(session=FakeSession(lambda u, p, h: FakeResponse("denied", status_code=403, url=u)), sleeper=lambda _: None)
    assert adapter.fetch("耳机").status == "anti_bot"

    adapter = PDDAdapter(session=FakeSession(lambda u, p, h: requests.ConnectionError("connection refused")), sleeper=lambda _: None)
    result = adapter.fetch("耳机")
    assert result.status == "network_error" and result.raw_items == []

    adapter = PDDAdapter(session=FakeSession(lambda u, p, h: FakeResponse("<html><body>JS shell</body></html>", url=u)), sleeper=lambda _: None)
    assert adapter.fetch("耳机").status == "parse_empty"


def test_previous_pages_kept_on_partial_failure():
    html = '<li class="gl-item" data-sku="12345678"><div class="p-name">耳机商品标题</div><div class="p-price">¥99</div></li>'

    def handler(url, params, headers):
        if "page=2" in url:
            raise requests.ConnectionError("second page timeout")
        return FakeResponse(html, url=url)

    adapter = JDAdapter(session=FakeSession(handler), sleeper=lambda _: None)
    result = adapter.fetch("耳机", pages=2, limit=10)
    assert result.status == "partial" and len(result.raw_items) == 1


def test_browser_mode_without_playwright_reports_missing_dependency(monkeypatch):
    import builtins
    real_import = builtins.__import__

    def fake_import(name, *args, **kwargs):
        if name.startswith("playwright"):
            raise ImportError("no playwright")
        return real_import(name, *args, **kwargs)

    monkeypatch.setattr(builtins, "__import__", fake_import)
    adapter = PDDAdapter(sleeper=lambda _: None)
    result = adapter.fetch("耳机", transport="browser")
    assert result.status == "missing_dependency"
    assert "pip install" in result.message
