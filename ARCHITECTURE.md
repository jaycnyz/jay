# PriceLens 电商价格自动化采集与对比工具

PriceLens 提供同一分析管线的两个入口：可直接运行的命令行 `price_tool.py`，以及支持输入关键词现场运行脚本的交互网页（`price_tool.py serve`）。工具同时支持**确定性演示样本**与**真实平台采集**，并在所有输出中明确标注来源，实时失败绝不静默替换为演示商品。

## 1. 快速运行

基础依赖已经在当前环境可用；在新环境安装：

```bash
pip install -r requirements.txt
```

### 1.1 命令行

```bash
# 1) 立即可运行的演示：终端表格 + JSON + CSV（默认 output/）
python3 price_tool.py "无线降噪耳机" --mode demo

# 简写等价于 collect 子命令；自定义平台、原始上限并导出独立 HTML
python3 price_tool.py collect "机械键盘 87键" \
  --platforms jd,taobao,pdd --mode demo --limit 20 \
  --html output/键盘对比报告.html

# 只要机器可读 JSON 到 stdout
python3 price_tool.py "空气炸锅" --mode demo --json-stdout --format none

# 保存原始未清洗记录，核对数据清洗证据
python3 price_tool.py "无线降噪耳机" --mode demo --raw-json output/raw.json

# 真实平台实时采集（不使用演示数据兜底）
python3 price_tool.py "无线降噪耳机" --mode live --transport http \
  --platforms jd,taobao,pdd --limit 20 --pages 2 --timeout 12

# 可选 Playwright 浏览器通道（适用于异步渲染与登录态复用）
pip install -e ".[browser]"
playwright install chromium
python3 price_tool.py "无线降噪耳机" --mode live --transport browser \
  --storage-state /path/to/storage_state.json

# 本机桌面环境用有头浏览器由用户本人登录（非服务器无显示环境）
python3 price_tool.py "无线降噪耳机" --mode live --transport browser --headed

# 检查依赖与凭证环境变量配置状态（不会打印 Cookie 内容）
python3 price_tool.py adapters
```

实时模式退出码约定：`0` 表示至少获得有效商品（含部分成功），`3` 表示实时采集没有得到有效商品，`2` 表示命令行参数错误。JSON、CSV 和独立 HTML 始终按实际结果导出。

### 1.2 演示网页

```bash
python3 price_tool.py serve --host 127.0.0.1 --port 8000
```

浏览器打开 `http://127.0.0.1:8000`：

- 首屏无需点击即可看到初始化关键词 **“无线降噪耳机”** 的原始数据示例、清洗去重后的结果示例和完整图表。
- 输入任意关键词，选择平台、演示/实时模式后点击“运行采集对比”，后端现场执行脚本并返回新报告。
- 实时模式失败时，页面清空旧结果对新商品的误导展示、显示本次空结果与逐平台失败原因，并在请求异常横幅中区分“上一次报告”。
- 点击“导出 CSV / JSON”下载当前报告清洗排序后的结果。
- 也可直接用浏览器打开 `examples/sample_report.html` 离线查看首屏示例；静态文件不连接后端，现场运行仍需启动 `serve`。

## 2. 整体架构设计

```mermaid
flowchart LR
    A[关键词 / 平台 / 页数 / 上限 / 模式] --> B[PriceService 调度层]
    B --> C1[JDAdapter]
    B --> C2[TaobaoAdapter]
    B --> C3[PDDAdapter]
    C1 --> D[统一 RawItem 原始候选流]
    C2 --> D
    C3 --> D
    D --> E[cleaning.py<br/>解析 · 校验 · URL规范化 · 同源合并 · 异常隔离]
    E --> F[analysis.py<br/>分位数统计 · 性价比评分 · 标签与理由 · 价格升序]
    F --> G[history.py<br/>SQLite 快照 · 模式隔离 · 按日聚合]
    F --> H1[CLI 表格 / JSON / CSV / 独立 HTML]
    F --> H2[Web JSON API]
    G --> H1
    G --> H2
    H2 --> I[原生 SVG 图表 + 对比矩阵 + 可筛选明细表]
```

### 2.1 目录职责

| 模块 | 职责 | 关键边界 |
| --- | --- | --- |
| `price_tool.py` / `price_scout/cli.py` | 参数解析、终端表格、文件导出、服务启动 | 不实现业务算法 |
| `price_scout/adapters/` | 平台 URL、DOM/JSON 解析、价格补查、重试与错误分类 | 一个平台异常不影响其他平台 |
| `price_scout/adapters/browser.py` | 可选 Playwright 渲染、DOM 提取、浏览器收到的 JSON 响应捕获 | 不伪造签名或绕过验证码 |
| `price_scout/adapters/demo.py` | 首屏策展样本、任意关键词确定性样本 | 明确标记 `mode=demo`，链接为示例构造地址 |
| `price_scout/cleaning.py` | 字段解析、合法性校验、规范化、去重合并、排序 | 原始值与清洗值同时保留 |
| `price_scout/analysis.py` | 描述统计、性价比评分、推荐标签和解释理由 | 不填补展示值，不宣称跨规格绝对优劣 |
| `price_scout/history.py` | SQLite 快照写入、演示/实时隔离、按天聚合趋势 | 不伪造实时历史曲线 |
| `price_scout/service.py` | 线程池调度、报告组装、历史入库、短期报告缓存 | 模式状态与数据来源全程透传 |
| `price_scout/web/server.py` | 标准库 `ThreadingHTTPServer`、参数/体积校验、并发闸门、安全响应头 | 无框架依赖，接口只请求固定平台域名 |
| `price_scout/web/static/` | 响应式 UI、原生 SVG 图表、横向对比交互 | 不依赖 CDN，支持离线静态导出 |

### 2.2 核心数据结构

- **RawItem（原始层）**：`platform`、`title`、`price`、`sales`、`shop_rating`、`shop_name`、`url`、`item_id`、`source_page`、`is_ad`、`sales_metric`、`extra`。字段可以是平台原始字符串，不提前丢弃重复与异常，以便审计。
- **Product（标准层）**：在 RawItem 基础上增加标准化后的数值 `price`、`sales`、`shop_rating`、规范 `url`、稳定 `item_key`、质量备注 `quality_notes`、合并条数 `merged_duplicates`、性价比分与分量、标签与推荐理由。
- **Report（运行报告）**：`run_id`、`keyword`、`mode`、`transport`、`status`、`parameters`、`platforms`（各平台诊断）、`stats`（统计与清洗管线）、`items`（按价格升序）、`recommendations`、`default_compare_keys`、`score_model`、`trend`、`raw_items`。

## 3. 数据获取核心逻辑

### 3.1 调度与请求治理

1. Web 层限制请求体 ≤ 64 KB、关键词 1–60 字符、页数 1–5、每平台原始上限 1–50、超时 3–30 秒；最多两个现场采集任务同时运行，超出返回 HTTP 429。
2. Service 对选中平台并发执行：HTTP 最多 3 线程，Browser 最多 2 线程，避免同时启动过多 Chromium。
3. 每个平台内部按页串行请求并设置间隔（默认 0.8 秒，可配置）。对 429 / 5xx 最多重试两次，优先参考 `Retry-After`（上限 5 秒）并指数退避。
4. 每平台达到原始候选上限后停止翻页；默认保留所有原始候选供清洗，避免只挑有效值掩盖解析质量问题。
5. HTTP 状态码、最终跳转域名、正文风控提示统一映射为结构化状态：
   - `ok`：采集成功；
   - `partial`：获得部分前序页面商品，或返回量低于请求规模；
   - `login_required`：跳转登录页或正文提示登录后查看；
   - `anti_bot`：403/412/418/429 或命中滑块、安全验证、频繁访问提示；
   - `network_error` / `http_error` / `parse_empty` / `missing_dependency` / `error`：对应网络、HTTP、页面空壳/结构变化、浏览器缺失与内部异常。

### 3.2 三平台解析与字段口径

| 平台 | 搜索入口与解析策略 | 名称 / 价格 / 销量或热度 / 评分 / 店铺 / URL | 现实限制与处理 |
| --- | --- | --- | --- |
| 京东 | `search.jd.com/Search`；解析 `li[data-sku]`、`.p-name`、`.p-price`、`.p-commit`、`.p-shop`；缺失价格按 SKU 分批（50 个/批）请求 `https://p.3.cn/prices/mgets?skuIds=J_...` | 名称：卡片标题；价格：批量接口 `p` 优先补空；销量：**公开搜索页数字通常是累计评价**，因此 `sales_metric="累计评价"`；店铺评分：搜索属性若存在则读，开启 `--enrich` 时最多补查 8 个商品详情中的 `commentScore` 等字段；URL：`https://item.jd.com/{sku}.html` | 搜索页价格常异步加载；评分详情或店铺接口也可能需要登录。抓不到评分就保留 `null`，不编造 |
| 淘宝/天猫 | `s.taobao.com/search?q=...`；优先从 `item.taobao.com` / `detail.tmall.com` 锚点向上定位卡片；同时用 JSONDecoder 从 `<script>` 提取 `__INIT_DATA__`、`__NEXT_DATA__`、`g_page_config` 等内嵌 JSON；浏览器模式合并搜索接口响应 JSON | 递归候选映射：`title`/`raw_title`、`price`/`view_price`/`priceShow.priceText`、`realSales`/`sales`、`shopScore`/`dsr`、`nick`/`shopName`、`item_id`/`nid`，URL 规范化为 `item.taobao.com/item.htm?id=` 或 `detail.tmall.com/item.htm?id=` | 常跳转登录或返回纯 JS 空壳；`mtop` 签名接口不在纯 HTTP 模式伪造。优先使用本人合规 Cookie 或 Playwright 已登录会话 |
| 拼多多 | `mobile.yangkeduo.com/search_result.html?search_key=...`；解析商品链接卡片、`window.rawData` / `__INITIAL_STATE__` 内嵌数据；Playwright 模式捕获页面自身发出的搜索 JSON | `goods_name`/`title`、`min_group_price`/`group_price`（**分为单位显式 /100**；带 `goods_id` 的整数 `price` 也按分处理）、`sales_tip`/`sold_quantity`、`mall_score`（若公开）、`mall_name`/`mall.name`、`goods_id`，URL 规范化为 `goods.html?goods_id=` | 搜索接口通常要求 `anti-content` 等动态风控参数。本工具不逆向伪造，HTTP 失败时明确报告，建议浏览器正常渲染通道 |

### 3.3 凭证配置（仅从环境变量读取）

支持以下环境变量（也兼容不带前缀的 `JD_COOKIE`、`TAOBAO_COOKIE`、`PDD_COOKIE`）：

```bash
export PRICE_SCOUT_JD_COOKIE='name1=value1; name2=value2'
export PRICE_SCOUT_TAOBAO_COOKIE='...'
export PRICE_SCOUT_PDD_COOKIE='...'
export PRICE_SCOUT_STORAGE_STATE='/path/to/playwright_storage_state.json'
```

报告、日志、CSV 和网页诊断中**不会输出 Cookie 内容**。Cookie 与 storage state 可能过期或触发二次验证；请在本人合法账号与平台允许范围内使用。若平台提供官方开放平台 API（如京东联盟、淘宝联盟、多多进宝等），生产环境优先使用官方 API 凭证替换对应 Adapter 的 HTTP 请求层，下游清洗、分析与展示无需修改。

### 3.4 浏览器通道为何能覆盖更多真实数据

`browser.py` 执行以下步骤：

1. 启动 Chromium Context，可加载 `storage_state` 或从环境变量 Cookie 构造域 Cookie；禁用时不改变浏览器正常指纹参数去伪装。
2. 注册 `page.on("response")`，只收集 URL 含 `search/api/list/query`、Content-Type 为 JSON、体积小于 8 MB 且总数不超过 60 的响应。
3. 正常访问搜索 URL、等待 DOM 加载并轻微滚动触发懒加载；解析当前 `page.content()` 中的 DOM 商品卡片。
4. 所有页完成后，对每个捕获 JSON 运行与平台对应的 `items_from_json` 递归候选映射，并标记 `extra.via="playwright_network_json"`。
5. 同通道内按来源 + 商品 ID 去重后交给统一清洗层；跨页仍可能存在的重复由清洗层统一统计。
6. 若最终 URL 是登录页、标题为登录/安全验证或正文命中风控关键词，抛出结构化 `CollectorError`，不会无限刷新或尝试打码。

## 4. 清洗、去重与性价比模型

### 4.1 字段解析与校验

- **文本**：HTML 实体反转义、去 HTML 标签、NFKC 全半角统一、去零宽字符、合并连续空白。
- **价格**：优先取“券后 / 到手价 / 活动价 / 拼单价”后的数值；支持千分位和人民币符号；区间价格取展示起始价并写入 `quality_notes`。拒绝布尔值、非有限数、`<= 0` 或 `> 10,000,000`。
- **销量/热度**：识别 `万/w`（×10,000）、`千/k`（×1,000），兼容“已拼”“人付款”“+”。缺失保留为 `None`；同时保留 `sales_metric` 区分“销量、付款人数、已拼件数、累计评价”。
- **店铺评分**：只接受 `(0, 5]` 数值或带“分”的字符串；百分数或“好评率”不会冒充 5 分制评分。单条评分异常**不剔除整件商品**，而是将评分置空、记录质量备注并在算分时按中位归一值处理。
- **URL**：补齐 `//` 与相对路径；删除 fragment 和 `utm_*`、`spm`、`scm`、`pvid` 等追踪参数；有数字商品 ID 时生成稳定平台详情地址。
- **整条剔除条件**：推广/广告标记、标题缺失或过短、价格缺失或非法。剔除记录及原因进入 `removed_examples`，原始记录仍保留在 `raw_items`。

### 4.2 同源去重与价格排序

去重身份按优先级生成：

1. `(platform, item_id)`；
2. `(platform, canonical_url)`（仅当没有商品 ID）；
3. `sha1(platform + 规范化标题 + 规范化店铺)` 摘要。

命中重复时：合并缺失的评分、销量或店铺名；若重复报价更低，采用较低观测价并写入质量备注；`merged_duplicates` 记录合并数量。**不同平台或同一平台不同商品 ID 的报价不合并**，否则横向比价会失去意义。

清洗完成后按 `(price ASC, shop_rating DESC, sales DESC, platform, title)` 排序，保证默认输出价格从低到高且顺序稳定。

### 4.3 描述统计与性价比评分

统计量包含最小、最大、均值、中位数、P25、P75、总体标准差、最低价相对均价的节省额。

基础权重：

- 价格逆向归一化：`c_price = 1 - (p - p_min) / (p_max - p_min)`，权重 0.55；若所有价格相同则该项都为 1。
- 店铺评分：`c_rating` 为当前观测评分集合的 Min-Max，权重 0.25。
- 热度长尾压缩：`c_sales` 为 `log1p(sales)` 的 Min-Max，权重 0.20，避免“10万+”完全碾压中等销量优质店铺。

缺失处理：

- 某维度在全样本都为 `None` 时移除该权重，剩余权重按比例归一（公式除以实际 `Σw`）。
- 单条商品缺某维度时，用该维度**非空归一值的中位数**参与计算，原展示字段仍显示“暂无”，并在 `imputed_fields` 中记录。
- 得分 `S = 100 × Σ(w_i c_i) / Σw_i`，四舍五入到 1 位小数。

标签规则：

- `性价比首选`：综合分最高者（平分按价格更低优先）；
- `当前最低价`：样本价格最低者；
- `热销高口碑`：评分不低于样本评分中位数、且销量/热度不低于 P75（除总首选外，避免标签过密）；
- `平台性价比优选`：每个平台内部得分最高者。

Top 3 推荐理由由价格分位、评分与热度直接生成。评分只在同一关键词样本内可比；入耳/头戴、容量、型号、套装差异仍需用户核对。

### 4.4 历史快照与趋势口径

SQLite 表 `price_snapshots` 关键列：`run_id, keyword, source_mode, platform, item_key, item_id, title, shop_name, price, sales, shop_rating, captured_at, captured_date, kind`，并有 `UNIQUE(run_id, platform, item_key)` 防止同一报告重复入库。

- `source_mode` 严格区分 `demo` 与 `live`，查询历史时只查同模式，**实时曲线永远不会混入演示数据**。
- 演示模式首次运行某关键词时生成前 13 天的确定性模拟历史点，`kind='demo_seed'`；当前运行作为真实演示执行点 `kind='run'` 写入今天。界面明确显示“含模拟历史点位”。如果不希望预生成模拟点位，可 CLI 加 `--no-history`。
- 实时模式不做任何历史种子填充，只记录每次真实运行结果；第一天只有 1 个点，后续跨日运行自然形成曲线。
- 趋势查询最近 N 天（默认 14）：同一天内同一商品多次运行时按 `captured_at` 取最新一条，再计算每个平台当日最低观测价、整体当日最低价与整体当日中位价。

## 5. 数据可视化方案

所有图表由 `price_scout/web/static/app.js` 使用原生 SVG 绘制，无 ECharts/CDN 网络依赖，支持服务端网页和 `file://` 独立 HTML 导出。

1. **初始化原始 vs 清洗对照**
   - 并排预览：左表保持原始顺序与字符串值，红色标记异常价格、黄色标记推广位；右表展示清洗后前 10 名、标准数值与口径。
   - 字段级 JSON 对照：支持“同源跨页重复 → 合并为一条”“原始字段 → 标准化字段”“异常/推广 → 剔除原因”三种场景，自动从当前报告找到真实对应记录。
2. **价格 × 性价比散点（象限图）**
   - X 轴价格、Y 轴性价比（0–100），虚线为中位价与中位得分，左上象限表示低价高分。
   - 圆颜色编码平台、半径轻微区分评分完整度；选中项加深描边并放大。
   - 悬停浮层展示名称、平台、价格、得分、评分；点击圆点直接加入/移出横向对比矩阵。
3. **已选商品价格横条图 + 参数并排矩阵**
   - 默认选中各平台最低价商品（最多 4 件），横条图按当前已选最高价缩放并在标题中明示，避免误解为全样本坐标。
   - 参数矩阵转置展示：商品为列、指标为行，包含到手价、相对中位价差、平台/店铺、销量口径、店铺评分、性价比分量条、原始价格展示、质量备注、标签与链接；每行最优值绿色高亮。
4. **多平台价格趋势折线图**
   - 每条线编码平台“每日最低观测价”，另提供可开关的“整体样本中位价”深灰虚线。
   - 纵轴采用 nice ticks 自适应留白，横轴最多取 8 个均匀日期刻度防重叠。
   - 遇到缺失日期（`null`）关闭画笔分段绘制，绝不跨空值连线伪造连续价格。
   - 十字准星浮层一次展示同日期所有可见平台值；图例按钮可独立开关平台序列；下方同时保留具体数值见解卡片。
5. **可访问性与防注入**
   - 表格提供完整可排序数据，不只靠颜色传递信息；所有交互按钮有文本/aria 标签，焦点样式清晰。
   - 所有动态文本经 HTML 转义，链接仅允许 `http:`/`https:` 且拒绝引号与空白；外链带 `rel="noopener noreferrer"`。

## 6. Web API 与安全设计

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/` | HTML 页面，内嵌启动时已计算的初始化示例，打开即渲染 |
| GET | `/api/health` | 服务版本与 Playwright Python 包是否安装 |
| GET | `/api/sample` | 完整初始示例（含 raw_items 与 items） |
| GET | `/api/sample/raw` | 初始化原始数据示例数组 |
| GET | `/api/sample/result` | 初始化清洗排序结果（不含原始数组） |
| POST | `/api/collect` | 现场运行，JSON：`keyword, platforms, mode, transport, pages, limit, timeout, enrich` |
| GET | `/api/reports/{run_id}` | 获取本地缓存中的指定报告 |
| GET | `/api/reports/{run_id}/export?format=csv\|json` | 下载对应报告 |
| GET | `/api/history?keyword=...&mode=demo\|live&days=14` | 查询指定关键词与模式的趋势数据 |

安全措施：

- 只监听用户指定地址（默认 `127.0.0.1`）；若部署到 `0.0.0.0`，建议在反向代理后加身份认证与 TLS，不直接暴露到公网。
- 用户不能通过 API 传入任意抓取 URL，URL 主机由固定平台 Adapter 生成，避免 SSRF。
- 响应头包含 CSP、`X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY`、`Referrer-Policy`、`Permissions-Policy`。
- 静态资源只白名单提供 `styles.css` 与 `app.js`，不存在目录遍历读取。

## 7. 测试与已知边界

运行：

```bash
pytest -q
node --check price_scout/web/static/app.js
```

测试覆盖：价格/销量/评分解析边界、去重与排序、性价比缺失填补、三平台模拟 HTML/内嵌 JSON 解析、京东价格批量补查、分转元、风控/登录识别（Mock Session，不访问外网）、历史模式隔离、Service 实时失败不兜底、HTTP API 与静态资源、CLI 子进程导出。

已知现实边界：

- 电商页面和风控策略随时变化，没有任何纯脚本能够保证长期免登录批量抓取；本项目提供结构清晰的适配器和诊断接口，而不是承诺绕过平台安全机制。
- 实时商品的券后结算价、地区补贴、会员价、满减与具体 SKU 规格可能与列表展示价不同；推荐页链接供二次核对。
- 店铺评分在部分平台搜索接口本就不公开，因此会出现“暂无”，这是准确表达数据可得性而非功能缺失。
