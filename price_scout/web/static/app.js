(() => {
  'use strict';

  const PLATFORM_META = {
    jd: { label: '京东', short: 'JD', color: '#e1251b' },
    taobao: { label: '淘宝/天猫', short: '淘', color: '#ff6a00' },
    pdd: { label: '拼多多', short: '拼', color: '#e02e24' },
  };
  const STATUS_LABELS = {
    demo: '演示样本', ok: '采集成功', partial: '部分成功', login_required: '需要登录',
    anti_bot: '风控拦截', network_error: '网络失败', http_error: 'HTTP 错误',
    parse_empty: '未解析到商品', missing_dependency: '缺少浏览器组件', error: '适配器异常',
  };
  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));
  const clone = (value) => JSON.parse(JSON.stringify(value));
  const initialTemplate = JSON.parse($('#initial-report').textContent || 'null');

  const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (ch) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  }[ch]));

  function safeUrl(value) {
    const raw = String(value || '').trim();
    if (!/^https?:\/\//i.test(raw) || /[\s"'<>]/.test(raw)) return '';
    try {
      const parsed = new URL(raw);
      return parsed.protocol === 'http:' || parsed.protocol === 'https:' ? parsed.href : '';
    } catch (_) {
      return '';
    }
  }

  function fmtMoney(value) {
    if (value === null || value === undefined || Number.isNaN(Number(value))) return '—';
    return '¥' + Number(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  function fmtCompact(value) {
    if (value === null || value === undefined) return '—';
    const n = Number(value);
    if (Math.abs(n) >= 10000) return (n / 10000).toFixed(1).replace(/\.0$/, '') + '万';
    return n.toLocaleString('zh-CN', { maximumFractionDigits: 0 });
  }

  function truncate(value, length = 22) {
    const text = String(value || '');
    return text.length > length ? text.slice(0, length) + '…' : text;
  }

  function fmtTime(iso) {
    if (!iso) return '';
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return String(iso).replace('T', ' ').slice(0, 19);
    return date.toLocaleString('zh-CN', { hour12: false, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
  }

  function platformTag(platform) {
    const meta = PLATFORM_META[platform] || { label: platform, color: '#64748b' };
    return `<span class="platform-tag ${esc(platform)}" style="${!PLATFORM_META[platform] ? 'color:' + esc(meta.color) : ''}">${esc(meta.label)}</span>`;
  }

  function badgeClass(label) {
    if (label === '性价比首选') return 'badge-primary';
    if (label === '当前最低价') return 'badge-green';
    if (label === '热销高口碑') return 'badge-amber';
    return 'badge-gray';
  }

  function badgesHtml(badges, limit = 2) {
    const list = Array.isArray(badges) ? badges : [];
    if (!list.length) return '<span class="missing-value">—</span>';
    const visible = list.slice(0, limit).map((label) => `<span class="badge ${badgeClass(label)}">${esc(label)}</span>`).join('');
    const more = list.length > limit ? `<span class="badge badge-gray" title="${esc(list.slice(limit).join('、'))}">+${list.length - limit}</span>` : '';
    return visible + more;
  }

  function relativeMedianHtml(item) {
    const pct = Number(item.price_vs_median_pct || 0);
    if (Math.abs(pct) < 0.05) return '<span class="muted">接近中位价</span>';
    return pct < 0
      ? `<span style="color:#047857;font-weight:650">低 ${Math.abs(pct).toFixed(1)}%</span>`
      : `<span style="color:#b45309">高 ${pct.toFixed(1)}%</span>`;
  }

  function toast(message, type = 'info', duration = 4200) {
    const region = $('#toastRegion');
    const node = document.createElement('div');
    node.className = `toast ${type}`;
    node.textContent = message;
    region.appendChild(node);
    while (region.children.length > 4) region.firstElementChild.remove();
    window.setTimeout(() => {
      node.style.opacity = '0';
      node.style.transition = 'opacity .2s';
      window.setTimeout(() => node.remove(), 220);
    }, duration);
  }

  const tooltip = document.createElement('div');
  tooltip.className = 'chart-tooltip';
  tooltip.id = 'chartTooltip';
  document.body.appendChild(tooltip);

  function showTooltip(event, html) {
    tooltip.innerHTML = html;
    tooltip.style.display = 'block';
    const margin = 14;
    const width = tooltip.offsetWidth || 240;
    const height = tooltip.offsetHeight || 90;
    let left = event.clientX + margin;
    let top = event.clientY + margin;
    if (left + width > window.innerWidth - 10) left = event.clientX - width - margin;
    if (top + height > window.innerHeight - 10) top = event.clientY - height - margin;
    tooltip.style.left = Math.max(8, left) + 'px';
    tooltip.style.top = Math.max(8, top) + 'px';
  }

  function hideTooltip() {
    tooltip.style.display = 'none';
  }

  const state = {
    report: clone(initialTemplate),
    selected: new Set((initialTemplate.default_compare_keys || []).slice(0, 4)),
    exampleView: 'paired',
    jsonScenario: 'duplicate',
    hiddenSeries: new Set(),
    showMedian: true,
    running: false,
    filters: { query: '', platform: 'all', badge: 'all', maxPrice: '', sort: 'price_asc' },
  };

  function selectedItems() {
    const map = new Map((state.report.items || []).map((item) => [item.item_key, item]));
    return Array.from(state.selected).map((key) => map.get(key)).filter(Boolean);
  }

  function renderAll() {
    document.title = `${state.report.keyword} · PriceLens 比价雷达`;
    renderContext();
    renderSourceNotice();
    renderExample();
    renderRecommendations();
    renderCompare();
    renderItemsTable();
    renderTrend();
    renderDiagnostics();
  }

  function renderContext() {
    const report = state.report;
    const stats = report.stats || {};
    $('#contextKeyword').textContent = report.keyword || '—';
    const modeBadge = $('#contextModeBadge');
    modeBadge.textContent = report.mode === 'demo' ? '演示数据 · 非实时' : '实时采集结果';
    modeBadge.classList.toggle('live', report.mode !== 'demo');
    $('#contextTime').textContent = `${fmtTime(report.collected_at)} 生成 · 用时 ${Number(report.duration_ms || 0).toLocaleString()} ms`;
    $('#contextRight').textContent = `run_id: ${report.run_id} · 默认价格升序`;

    const topRec = (report.recommendations || [])[0];
    const lowest = (report.items || [])[0];
    const removedTotal = Number(stats.invalid_count || 0) + Number(stats.filtered_count || 0);
    const kpis = [
      {
        label: '有效商品报价', value: String(stats.final_count || 0), suffix: '件', icon: '▦',
        sub: `原始 ${stats.raw_count || 0} · 去重 ${stats.duplicate_count || 0} · 剔除 ${removedTotal}`,
        title: `重复 ${stats.duplicate_count || 0} 条，无效价格/标题 ${stats.invalid_count || 0} 条，推广位 ${stats.filtered_count || 0} 条`,
      },
      {
        label: '样本最低价格', value: stats.min_price === null ? '—' : fmtMoney(stats.min_price).replace('¥', ''), prefix: stats.min_price === null ? '' : '¥', icon: '↓',
        sub: lowest ? `${(PLATFORM_META[lowest.platform] || {}).label || lowest.platform} · ${truncate(lowest.title, 18)}` : '暂无有效报价', rawValue: true,
      },
      {
        label: '样本中位价', value: stats.median_price === null ? '—' : fmtMoney(stats.median_price).replace('¥', ''), prefix: stats.median_price === null ? '' : '¥', icon: '≈',
        sub: stats.mean_price === null ? '暂无统计' : `均值 ${fmtMoney(stats.mean_price)} · P75 ${fmtMoney(stats.p75_price)}`, rawValue: true,
      },
      {
        label: '最高性价比得分', value: stats.top_value_score === null || stats.top_value_score === undefined ? '—' : Number(stats.top_value_score).toFixed(1), suffix: '/ 100', icon: '★',
        sub: topRec ? truncate(topRec.title, 21) : '暂无推荐结果', highlight: true,
      },
      {
        label: '趋势覆盖天数', value: String((report.trend && report.trend.point_days) || 0), suffix: '天', icon: '⌁',
        sub: `${(report.trend && report.trend.observation_rows) || 0} 条快照观测 · SQLite 历史`,
      },
    ];

    $('#kpiGrid').innerHTML = kpis.map((kpi) => {
      let valueMarkup = '';
      if (kpi.rawValue) {
        valueMarkup = `<small>${esc(kpi.prefix || '')}</small>${esc(kpi.value)}`;
      } else {
        valueMarkup = `${esc(kpi.value)}${kpi.suffix ? ` <small>${esc(kpi.suffix)}</small>` : ''}`;
      }
      return `<article class="card kpi-card ${kpi.highlight ? 'highlight-kpi' : ''}">
        <div class="kpi-top"><span>${esc(kpi.label)}</span><span class="kpi-icon" aria-hidden="true">${esc(kpi.icon)}</span></div>
        <div class="kpi-value">${valueMarkup}</div>
        <div class="kpi-sub" title="${esc(kpi.title || kpi.sub)}">${esc(kpi.sub)}</div>
      </article>`;
    }).join('');

    $('#platformStrip').innerHTML = (report.platforms || []).map((platform) => {
      const meta = PLATFORM_META[platform.platform] || { short: '店', color: '#64748b' };
      const items = (report.items || []).filter((item) => item.platform === platform.platform);
      const minPrice = items.length ? items[0].price : null;
      const statusText = STATUS_LABELS[platform.status] || platform.status;
      return `<div class="platform-mini-card">
        <div class="platform-mini-left">
          <span class="platform-mini-logo" style="background:${esc(meta.color)}">${esc(meta.short)}</span>
          <div><strong>${esc(platform.label || meta.label)}</strong><small>${esc(statusText)} · 原始 ${platform.count} 条</small></div>
        </div>
        <div class="platform-mini-stats">有效 <strong>${platform.clean_count || 0}</strong> 件<br><span>${minPrice !== null ? '最低 ' + fmtMoney(minPrice) : '无有效报价'}</span></div>
      </div>`;
    }).join('');
  }

  function renderSourceNotice() {
    const report = state.report;
    const banner = $('#sourceBanner');
    let kind = 'demo';
    let prefix = '演示数据 · 非实时行情：';
    if (report.mode === 'live' && (!report.items || !report.items.length)) {
      kind = 'warn';
      prefix = '实时采集未产出结果（未用演示数据兜底）：';
    } else if (report.mode === 'live' && report.status === 'partial') {
      kind = 'demo';
      prefix = '实时采集部分成功：';
    } else if (report.mode !== 'demo') {
      kind = 'live';
      prefix = '实时采集结果：';
    }
    banner.className = `source-banner ${kind}`;
    banner.innerHTML = `<span aria-hidden="true">${kind === 'live' ? '●' : kind === 'warn' ? '▲' : '◆'}</span><div><strong>${esc(prefix)}</strong>${esc(report.source_notice || '')}</div>`;
    const modeInput = $('input[name="mode"]:checked');
    $('#liveHelpBanner').hidden = !(report.mode === 'live' || (modeInput && modeInput.value === 'live'));
  }

  function rawSubset(raw) {
    const keys = ['platform', 'title', 'price', 'sales', 'shop_rating', 'shop_name', 'url', 'item_id', 'source_page', 'is_ad', 'sales_metric', 'extra'];
    return Object.fromEntries(keys.filter((key) => raw && raw[key] !== undefined).map((key) => [key, raw[key]]));
  }

  function cleanSubset(item) {
    if (!item) return { 处理结果: '未进入有效商品集合' };
    const keys = ['platform', 'title', 'price', 'original_price', 'sales', 'sales_metric', 'shop_rating', 'shop_name', 'url', 'source_page', 'value_score', 'badges', 'quality_notes', 'merged_duplicates'];
    const result = Object.fromEntries(keys.map((key) => [key, item[key]]));
    result.item_key = item.item_key;
    return result;
  }

  function getJsonScenario() {
    const report = state.report;
    const rawList = report.raw_items || [];
    const products = report.items || [];
    const scenario = state.jsonScenario;

    if (scenario === 'duplicate') {
      const target = products.find((item) => item.merged_duplicates > 0);
      if (target) {
        const matches = rawList.filter((raw) => raw.platform === target.platform && String(raw.item_id) === String(target.item_id));
        return {
          leftTitle: `同源原始候选（${matches.length} 条跨页/活动记录）`,
          rightTitle: '清洗后合并结果（1 个 Product）',
          left: matches.map(rawSubset),
          right: cleanSubset(target),
          note: `合并规则：平台 + 商品 ID（${target.platform}:${target.item_id}）相同；补全缺失字段，若重复报价更低则取较低价，并写入 merged_duplicates=${target.merged_duplicates}。`,
        };
      }
      state.jsonScenario = 'normal';
    }

    if (scenario === 'invalid') {
      const example = (report.stats.removed_examples || [])[0];
      const matching = example
        ? rawList.filter((raw) => raw.platform === example.platform && (raw.is_ad || String(raw.price) === String(example.raw_price))).slice(0, 2)
        : [];
      const first = matching[0] || rawList.find((raw) => raw.is_ad) || rawList[rawList.length - 1];
      if (first) {
        const exampleForFirst = (report.stats.removed_examples || []).find((row) => row.platform === first.platform && String(row.raw_price) === String(first.price))
          || { reason: first.is_ad ? '广告/推广位，不参与自然商品排序' : '价格缺失或超出合理范围', category: first.is_ad ? 'filtered' : 'invalid' };
        return {
          leftTitle: '被剔除的原始候选记录',
          rightTitle: '清洗决策与剔除原因（保留审计证据）',
          left: [rawSubset(first)],
          right: {
            处理结果: exampleForFirst.category === 'filtered' ? '过滤（推广位）' : '剔除（无效记录）',
            platform: first.platform,
            raw_price: first.price,
            is_ad: first.is_ad,
            reason: exampleForFirst.reason,
            是否进入价格排序: false,
          },
          note: '剔除不会静默删除证据：原始记录仍保留在 raw_items 和 JSON 导出中，剔除原因与平台进入 removed_examples。',
        };
      }
    }

    const chosenRaw = rawList.find((raw) => {
      const price = parseFloat(String(raw.price || '').replace(/[^\d.]/g, ''));
      return !raw.is_ad && price > 0 && products.some((p) => p.platform === raw.platform && p.item_id === String(raw.item_id || ''));
    }) || rawList[0];
    const cleanMatch = chosenRaw
      ? products.find((p) => p.platform === chosenRaw.platform && p.item_id && p.item_id === String(chosenRaw.item_id)) || products[0]
      : products[0];
    return {
      leftTitle: '清洗前 RawItem（原始字符串字段）',
      rightTitle: '清洗后 Product（标准化数值字段）',
      left: chosenRaw ? rawSubset(chosenRaw) : {},
      right: cleanSubset(cleanMatch),
      note: '价格、销量与店铺评分同时保留 raw_price / raw_sales / raw_shop_rating；URL 去掉 spm、utm_* 等追踪参数，展示排序使用标准化后的数值 price。',
    };
  }

  function renderExample() {
    const report = state.report;
    const stats = report.stats || {};
    const steps = stats.pipeline || [];
    $('#pipelineSteps').innerHTML = steps.map((step, index) => `<div class="pipeline-step">
      <div class="pipeline-step-top"><span>${esc(step.stage)}</span><b>0${index + 1}</b></div>
      <strong>${Number(step.count || 0)}</strong>
      <p title="${esc(step.detail)}">${esc(step.detail)}</p>
    </div>`).join('');
    $('#exampleBadge').textContent = report.is_initial_sample ? '首屏内置示例 · 非实时行情' : `本次${report.mode === 'demo' ? '演示' : '实时'}运行输出`;

    $$('#exampleViewTabs button').forEach((button) => {
      const active = button.dataset.exampleView === state.exampleView;
      button.setAttribute('aria-selected', active ? 'true' : 'false');
    });
    $('#jsonScenarioBar').hidden = state.exampleView !== 'json';
    $('#jsonScenarioSelect').value = state.jsonScenario;

    const rawList = report.raw_items || [];
    const cleanList = report.items || [];
    const rawRows = rawList.slice(0, 10).map((raw) => {
      const numeric = parseFloat(String(raw.price ?? '').replace(/[^\d.-]/g, ''));
      const invalidPrice = !(numeric > 0);
      const ratingText = raw.shop_rating === null || raw.shop_rating === undefined || raw.shop_rating === '' ? '<span class="missing-value">空</span>' : esc(raw.shop_rating);
      return `<tr>
        <td class="title-cell" title="${esc(raw.title)}">${platformTag(raw.platform)}<br><span style="display:inline-block;margin-top:3px">${esc(truncate(raw.title, 25))}</span></td>
        <td><span class="${invalidPrice ? 'raw-error' : 'price-mono'}">${esc(raw.price ?? 'null')}</span></td>
        <td>${esc(raw.sales ?? '—')}</td>
        <td>${ratingText}</td>
        <td>P${esc(raw.source_page || 1)} ${raw.is_ad ? '<span class="raw-ad">广告</span>' : ''}</td>
      </tr>`;
    }).join('');

    const cleanRows = cleanList.slice(0, 10).map((item, index) => `<tr>
      <td class="title-cell" title="${esc(item.title)}"><strong style="color:#64748b;margin-right:4px">${index + 1}.</strong>${esc(item.title)}</td>
      <td class="price-mono" style="color:#dc2626">${fmtMoney(item.price)}</td>
      <td>${esc(item.sales_text)}<br><small style="color:#64748b">${esc(item.sales_metric)}</small></td>
      <td>${item.shop_rating !== null ? esc(item.shop_rating.toFixed(1)) : '<span class="missing-value">暂无</span>'}</td>
      <td><strong>${Number(item.value_score).toFixed(1)}</strong></td>
      <td>${safeUrl(item.url) ? `<a class="link-btn" href="${esc(safeUrl(item.url))}" target="_blank" rel="noopener noreferrer">链接 ↗</a>` : '—'}</td>
    </tr>`).join('');

    const rawPane = `<div class="example-pane">
      <div class="pane-head"><strong><span class="pane-step-pill">RAW</span>原始采集输入（未清洗）</strong><span>共 ${rawList.length} 条 · 展示前 10 条原始顺序</span></div>
      <div class="pane-table-scroll"><table class="mini-table"><thead><tr><th>平台 / 商品</th><th>原始价格</th><th>原始销量</th><th>评分</th><th>来源</th></tr></thead><tbody>${rawRows || '<tr><td colspan="5" class="empty-chart">本次没有原始候选记录</td></tr>'}</tbody></table></div>
    </div>`;
    const cleanPane = `<div class="example-pane">
      <div class="pane-head"><strong><span class="pane-step-pill">CLEAN</span>清洗去重输出（价格升序）</strong><span>有效 ${cleanList.length} 条 · 价格严格升序</span></div>
      <div class="pane-table-scroll"><table class="mini-table"><thead><tr><th>有效商品（排名）</th><th>价格</th><th>销量 / 口径</th><th>评分</th><th>性价比</th><th>链接</th></tr></thead><tbody>${cleanRows || '<tr><td colspan="6" class="empty-chart">没有通过清洗的有效商品</td></tr>'}</tbody></table></div>
    </div>`;

    if (state.exampleView === 'paired') {
      $('#exampleContent').innerHTML = `<div class="example-grid">${rawPane}${cleanPane}</div>`;
    } else if (state.exampleView === 'raw') {
      $('#exampleContent').innerHTML = `<div class="example-grid single">${rawPane}</div>`;
    } else if (state.exampleView === 'clean') {
      $('#exampleContent').innerHTML = `<div class="example-grid single">${cleanPane}</div>`;
    } else {
      const pair = getJsonScenario();
      $('#jsonScenarioSelect').value = state.jsonScenario;
      $('#exampleContent').innerHTML = `<div class="json-grid">
        <div class="json-box"><div class="json-box-head">${esc(pair.leftTitle)}</div><pre>${esc(JSON.stringify(pair.left, null, 2))}</pre></div>
        <div class="json-box"><div class="json-box-head">${esc(pair.rightTitle)}</div><pre>${esc(JSON.stringify(pair.right, null, 2))}</pre></div>
        <div class="mapping-note"><strong>对应关系说明：</strong>${esc(pair.note)}</div>
      </div>`;
    }
  }

  function renderRecommendations() {
    const recommendations = state.report.recommendations || [];
    if (!recommendations.length) {
      $('#recommendationGrid').innerHTML = `<div class="card empty-chart" style="grid-column:1/-1"><strong>当前没有可推荐的商品</strong><span>查看下方“采集诊断”了解各平台未返回数据的原因；工具不会拿演示商品冒充实时推荐。</span></div>`;
      return;
    }
    $('#recommendationGrid').innerHTML = recommendations.map((item, index) => {
      const isSelected = state.selected.has(item.item_key);
      const score = Number(item.value_score || 0);
      return `<article class="card rec-card rank-${index + 1}">
        <div class="rec-top">
          <div><span class="rec-rank">TOP ${index + 1} · 性价比推荐</span><div style="margin-top:9px">${platformTag(item.platform)}</div></div>
          <div class="score-orb" style="--score:${Math.max(0, Math.min(100, score))}" title="性价比得分 ${score}/100"><span>${score.toFixed(1)}</span></div>
        </div>
        <h3 class="rec-title" title="${esc(item.title)}">${esc(item.title)}</h3>
        <div class="rec-shop">${esc(item.shop_name)}</div>
        <div class="rec-price-row"><span class="rec-price"><small>¥</small>${Number(item.price).toLocaleString('zh-CN', { minimumFractionDigits: 2 })}</span>${item.original_price && item.original_price > item.price ? `<span class="rec-old-price">¥${Number(item.original_price).toFixed(0)}</span>` : ''}${relativeMedianHtml(item)}</div>
        <div class="rec-metrics"><span>${esc(item.sales_metric)}：<strong>${esc(item.sales_text)}</strong></span><span>店铺评分：<strong>${item.shop_rating !== null ? item.shop_rating.toFixed(1) : '暂无'}</strong></span></div>
        <ul class="reason-list">${(item.recommendation_reasons || []).map((reason) => `<li>${esc(reason)}</li>`).join('')}</ul>
        <div class="rec-actions">
          <button type="button" class="btn ${isSelected ? 'btn-primary' : 'btn-secondary'} btn-sm" data-toggle-compare="${esc(item.item_key)}">${isSelected ? '✓ 已在对比' : '+ 加入对比'}</button>
          ${safeUrl(item.url) ? `<a class="btn btn-secondary btn-sm" href="${esc(safeUrl(item.url))}" target="_blank" rel="noopener noreferrer">${item.source_mode === 'demo' ? '示例链接' : '去平台核对'} ↗</a>` : ''}
        </div>
      </article>`;
    }).join('');
  }

  function toggleCompare(key) {
    if (!key) return;
    if (state.selected.has(key)) {
      state.selected.delete(key);
    } else {
      if (state.selected.size >= 4) {
        toast('最多同时对比 4 件商品；请先移除一个已选商品。', 'warn');
        return;
      }
      state.selected.add(key);
    }
    renderRecommendations();
    renderCompare();
    renderItemsTable();
  }

  function renderCompare() {
    const selected = selectedItems().sort((a, b) => a.price - b.price);
    $('#selectedCounter').textContent = `已选 ${selected.length}/4`;
    $('#compareSelectionBar').innerHTML = selected.length
      ? selected.map((item) => `<span class="selection-chip"><i style="background:${esc((PLATFORM_META[item.platform] || {}).color || '#64748b')}"></i><span title="${esc(item.title)}">${esc(truncate(item.title, 22))} · ${fmtMoney(item.price)}</span><button type="button" data-remove-compare="${esc(item.item_key)}" aria-label="移出 ${esc(item.title)}">×</button></span>`).join('') + `<span class="selection-hint">还可添加 ${4 - selected.length} 件（最多 4 件）</span>`
      : '<span class="selection-hint">尚未选择商品。可在下方明细表勾选，点击散点，或选择“各平台最低价”。</span>';

    renderScatterChart();
    renderCompareBars(selected);
    renderComparisonMatrix(selected);
  }

  function niceTicks(min, max, count = 5) {
    if (!Number.isFinite(min) || !Number.isFinite(max)) return [0, 1];
    if (max - min < 1e-9) {
      const delta = Math.max(Math.abs(min) * 0.08, 10);
      min -= delta;
      max += delta;
    }
    const rough = (max - min) / count;
    const power = Math.pow(10, Math.floor(Math.log10(Math.max(rough, 1e-9))));
    const fraction = rough / power;
    const niceFraction = fraction <= 1 ? 1 : fraction <= 2 ? 2 : fraction <= 5 ? 5 : 10;
    const step = niceFraction * power;
    const start = Math.floor(min / step) * step;
    const end = Math.ceil(max / step) * step;
    const ticks = [];
    for (let value = start; value <= end + step * 0.01; value += step) ticks.push(Number(value.toFixed(6)));
    return ticks;
  }

  function renderScatterChart() {
    const items = state.report.items || [];
    const container = $('#scatterChart');
    if (!items.length) {
      container.innerHTML = '<div class="empty-chart"><strong>暂无散点数据</strong><span>有效商品出现后会自动绘制价格 × 性价比分布。</span></div>';
      return;
    }
    const W = 540, H = 330, L = 48, R = 22, T = 20, B = 48;
    const plotW = W - L - R, plotH = H - T - B;
    const prices = items.map((item) => Number(item.price));
    const rawMin = Math.min(...prices), rawMax = Math.max(...prices);
    const pad = (rawMax - rawMin) * 0.07 || Math.max(rawMin * 0.08, 10);
    const ticks = niceTicks(Math.max(0, rawMin - pad), rawMax + pad, 5);
    const minX = ticks[0], maxX = ticks[ticks.length - 1];
    const x = (value) => L + ((value - minX) / Math.max(1e-9, maxX - minX)) * plotW;
    const y = (value) => T + plotH - (value / 100) * plotH;

    const medianPrice = Number((state.report.stats || {}).median_price || 0);
    const scores = items.map((item) => Number(item.value_score)).sort((a, b) => a - b);
    const medianScore = scores[Math.floor(scores.length / 2)] || 50;
    let svg = `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="价格与性价比散点图，越靠左上性价比越高">`;
    for (let tick = 0; tick <= 100; tick += 25) {
      const yy = y(tick);
      svg += `<line x1="${L}" y1="${yy}" x2="${W - R}" y2="${yy}" stroke="#e8eef6" stroke-width="1"/><text x="${L - 8}" y="${yy + 4}" text-anchor="end" font-size="10" fill="#64748b">${tick}</text>`;
    }
    ticks.forEach((tick) => {
      const xx = x(tick);
      svg += `<line x1="${xx}" y1="${T}" x2="${xx}" y2="${H - B}" stroke="#f1f5f9"/><text x="${xx}" y="${H - B + 17}" text-anchor="middle" font-size="10" fill="#64748b">${tick >= 10000 ? (tick / 10000) + '万' : tick}</text>`;
    });
    svg += `<text x="${L - 4}" y="${T + 2}" font-size="9.5" fill="#94a3b8">分</text>`;
    svg += `<line x1="${x(medianPrice)}" y1="${T}" x2="${x(medianPrice)}" y2="${H - B}" stroke="#94a3b8" stroke-dasharray="4 4"/><line x1="${L}" y1="${y(medianScore)}" x2="${W - R}" y2="${y(medianScore)}" stroke="#94a3b8" stroke-dasharray="4 4"/>`;
    svg += `<text x="${L + plotW * .25}" y="${T + 13}" text-anchor="middle" font-size="10" fill="#059669" font-weight="700">低价 · 高性价比区</text>`;
    svg += `<text x="${L + plotW / 2}" y="${H - 8}" text-anchor="middle" font-size="10.5" fill="#64748b">价格（元）→</text>`;

    items.forEach((item) => {
      const color = (PLATFORM_META[item.platform] || {}).color || '#64748b';
      const selected = state.selected.has(item.item_key);
      const radius = item.shop_rating !== null ? 8 : 6.5;
      svg += `<circle class="scatter-point" data-scatter-key="${esc(item.item_key)}" cx="${x(item.price).toFixed(1)}" cy="${y(item.value_score).toFixed(1)}" r="${selected ? radius + 2 : radius}" fill="${color}" fill-opacity="${selected ? '.95' : '.74'}" stroke="${selected ? '#0f172a' : '#fff'}" stroke-width="${selected ? 2.5 : 1.5}"/>`;
    });
    svg += '</svg>';
    container.innerHTML = svg;

    $$('[data-scatter-key]', container).forEach((node) => {
      const item = items.find((candidate) => candidate.item_key === node.dataset.scatterKey);
      if (!item) return;
      node.addEventListener('pointermove', (event) => showTooltip(event, `<strong>${esc(truncate(item.title, 32))}</strong><br>${esc((PLATFORM_META[item.platform] || {}).label)} · ${fmtMoney(item.price)}<br>性价比 <b style="color:#6ee7b7">${Number(item.value_score).toFixed(1)}</b> · 评分 ${item.shop_rating !== null ? item.shop_rating : '暂无'}<br><span style="color:#94a3b8">点击${state.selected.has(item.item_key) ? '移出' : '加入'}横向对比</span>`));
      node.addEventListener('pointerleave', hideTooltip);
      node.addEventListener('click', () => { hideTooltip(); toggleCompare(item.item_key); });
    });
  }

  function renderCompareBars(selected) {
    const container = $('#comparePriceChart');
    if (!selected.length) {
      container.innerHTML = '<div class="empty-chart"><strong>请选择 2–4 件商品</strong><span>勾选表格复选框、点击左侧散点，或点击上方“各平台最低价”。</span></div>';
      return;
    }
    const W = 650, rowH = 58, T = 14, B = 34, L = 225, R = 92;
    const H = Math.max(220, selected.length * rowH + T + B);
    const plotW = W - L - R;
    const maxPrice = Math.max(...selected.map((item) => item.price), 1) * 1.08;
    let svg = `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="已选商品价格横条对比图">`;
    [0, 0.5, 1].forEach((ratio) => {
      const xx = L + plotW * ratio;
      svg += `<line x1="${xx}" y1="${T}" x2="${xx}" y2="${H - B}" stroke="#edf2f7"/><text x="${xx}" y="${H - B + 18}" text-anchor="middle" font-size="10" fill="#94a3b8">${fmtMoney(maxPrice * ratio).replace('.00', '')}</text>`;
    });
    selected.forEach((item, index) => {
      const yTop = T + index * rowH;
      const barW = Math.max(4, (item.price / maxPrice) * plotW);
      const color = (PLATFORM_META[item.platform] || {}).color || '#64748b';
      const labelX = Math.min(L + barW + 8, W - R + 2);
      svg += `<g><title>${esc(item.title)}：${fmtMoney(item.price)}，性价比 ${item.value_score}</title>
        <text x="${L - 12}" y="${yTop + 21}" text-anchor="end" font-size="11.5" font-weight="700" fill="#1e293b">${esc(truncate(item.title, 17))}</text>
        <text x="${L - 12}" y="${yTop + 38}" text-anchor="end" font-size="10" fill="#64748b">${esc((PLATFORM_META[item.platform] || {}).label)} · 评分 ${item.shop_rating !== null ? item.shop_rating : '暂无'}</text>
        <rect x="${L}" y="${yTop + 13}" width="${plotW}" height="24" rx="6" fill="#f1f5f9"/>
        <rect x="${L}" y="${yTop + 13}" width="${barW}" height="24" rx="6" fill="${color}" fill-opacity=".88"/>
        <text x="${labelX}" y="${yTop + 30}" font-size="12" font-weight="800" fill="#0f172a">${fmtMoney(item.price).replace('.00', '')}</text>
      </g>`;
    });
    svg += `<text x="${L + plotW / 2}" y="${H - 4}" text-anchor="middle" font-size="10" fill="#94a3b8">单位：人民币元（按已选最高价缩放）</text></svg>`;
    container.innerHTML = svg;
  }

  function renderComparisonMatrix(selected) {
    const container = $('#compareMatrix');
    if (!selected.length) {
      container.innerHTML = '<div class="empty-chart"><strong>暂无对比项</strong><span>建议至少选择 2 件同规格商品，比较价差是否值得牺牲评分或热度。</span></div>';
      return;
    }
    const minPrice = Math.min(...selected.map((item) => item.price));
    const minKnownRating = selected.filter((item) => item.shop_rating !== null);
    const maxRating = minKnownRating.length ? Math.max(...minKnownRating.map((item) => item.shop_rating)) : null;
    const maxScore = Math.max(...selected.map((item) => item.value_score));
    const cell = (content, best = false, extraClass = '') => `<td class="${best ? 'best-cell ' : ''}${extraClass}">${content}</td>`;

    const rows = [
      ['到手价格', (item) => cell(`<span class="${item.price === minPrice ? 'best-price' : ''} price-text">${fmtMoney(item.price)}</span>${item.price === minPrice ? '<div class="sort-ok">所选最低</div>' : ''}`, item.price === minPrice)],
      ['相对样本中位价', (item) => cell(relativeMedianHtml(item))],
      ['平台与店铺', (item) => cell(`${platformTag(item.platform)}<div style="margin-top:5px;font-size:11px;color:#475569">${esc(item.shop_name)}</div>`)],
      ['销量 / 评价口径', (item) => cell(`<strong>${esc(item.sales_text)}</strong><div style="font-size:10.5px;color:#64748b;margin-top:3px">${esc(item.sales_metric)}</div>`)],
      ['店铺评分', (item) => cell(item.shop_rating !== null ? `<span class="rating-value">${item.shop_rating.toFixed(1)} / 5</span>` : '<span class="missing-value">未公开</span>', item.shop_rating !== null && item.shop_rating === maxRating)],
      ['性价比得分', (item) => cell(`<strong class="score-number">${Number(item.value_score).toFixed(1)}</strong><div class="mini-score-bar"><i style="width:${Math.min(100, item.value_score)}%"></i></div>`, item.value_score === maxScore)],
      ['原始价格展示', (item) => cell(`<span style="font-family:var(--mono);font-size:11px">${esc(item.raw_price)}</span>`)],
      ['数据质量备注', (item) => cell((item.quality_notes || []).length ? `<span style="font-size:11px;color:#92400e">${esc(item.quality_notes.join('；'))}</span>` : '<span class="missing-value">无异常提示</span>')],
      ['推荐标注', (item) => cell(badgesHtml(item.badges, 4))],
      ['外部链接', (item) => cell(safeUrl(item.url) ? `<a class="link-btn" href="${esc(safeUrl(item.url))}" target="_blank" rel="noopener noreferrer">打开商品页 ↗</a>` : '<span class="missing-value">链接不可用</span>')],
    ];
    container.innerHTML = `<table class="data-table matrix-table"><thead><tr><th class="matrix-metric-col">对比维度</th>${selected.map((item) => `<th class="matrix-product-head">${esc(item.title)}</th>`).join('')}</tr></thead><tbody>${rows.map(([label, render]) => `<tr><td class="matrix-metric-col">${esc(label)}</td>${selected.map(render).join('')}</tr>`).join('')}</tbody></table>${selected.length < 2 ? '<p class="small-muted" style="margin:8px 2px 0">提示：当前只选择了 1 件商品，可继续勾选其他商品形成横向对照。</p>' : ''}`;
  }

  function resetFilterControls() {
    state.filters = { query: '', platform: 'all', badge: 'all', maxPrice: '', sort: 'price_asc' };
    $('#filterQuery').value = '';
    $('#filterPlatform').value = 'all';
    $('#filterBadge').value = 'all';
    $('#filterMaxPrice').value = '';
    $('#filterSort').value = 'price_asc';
  }

  function renderItemsTable() {
    const allItems = state.report.items || [];
    const filters = state.filters;
    let items = allItems.filter((item) => {
      const query = filters.query.trim().toLowerCase();
      if (query && !`${item.title} ${item.shop_name}`.toLowerCase().includes(query)) return false;
      if (filters.platform !== 'all' && item.platform !== filters.platform) return false;
      if (filters.badge !== 'all' && !(item.badges || []).includes(filters.badge)) return false;
      if (filters.maxPrice !== '' && Number(filters.maxPrice) > 0 && item.price > Number(filters.maxPrice)) return false;
      return true;
    });
    const comparators = {
      price_asc: (a, b) => a.price - b.price || (b.shop_rating || 0) - (a.shop_rating || 0),
      price_desc: (a, b) => b.price - a.price,
      score_desc: (a, b) => b.value_score - a.value_score || a.price - b.price,
      sales_desc: (a, b) => (b.sales || 0) - (a.sales || 0) || a.price - b.price,
      rating_desc: (a, b) => (b.shop_rating || 0) - (a.shop_rating || 0) || a.price - b.price,
    };
    items = items.slice().sort(comparators[filters.sort] || comparators.price_asc);
    const sortLabels = { price_asc: '价格从低到高', price_desc: '价格从高到低', score_desc: '性价比从高到低', sales_desc: '销量/评价从高到低', rating_desc: '店铺评分从高到低' };
    $('#tableMeta').innerHTML = `<span>当前显示 <strong>${items.length}</strong> / ${allItems.length} 件有效商品</span><span>排序：${esc(sortLabels[filters.sort] || filters.sort)} · 勾选最多 4 件对比</span>`;

    $('#itemsBody').innerHTML = items.length ? items.map((item, index) => {
      const selected = state.selected.has(item.item_key);
      const note = (item.quality_notes || []).length ? `<span title="${esc(item.quality_notes.join('；'))}" style="color:#d97706;cursor:help;font-weight:800"> ⓘ</span>` : '';
      return `<tr class="${selected ? 'is-selected' : ''}" data-row-key="${esc(item.item_key)}">
        <td class="checkbox-col"><input type="checkbox" data-compare-check="${esc(item.item_key)}" ${selected ? 'checked' : ''} aria-label="对比 ${esc(item.title)}"></td>
        <td class="rank-col">${index + 1}</td>
        <td class="product-cell">
          <div class="product-name-line">${safeUrl(item.url) ? `<a class="product-title-link" href="${esc(safeUrl(item.url))}" target="_blank" rel="noopener noreferrer" title="${esc(item.title)}">${esc(item.title)}</a>` : `<span class="product-title-link" title="${esc(item.title)}">${esc(item.title)}</span>`}${note}</div>
          <div class="product-shop-line" title="${esc(item.shop_name)}">${esc(item.shop_name)}${item.merged_duplicates ? ` · 合并 ${item.merged_duplicates} 条重复` : ''}</div>
        </td>
        <td>${platformTag(item.platform)}</td>
        <td class="num-col"><span class="price-text">${fmtMoney(item.price)}</span>${item.price_vs_median_pct < 0 ? `<span class="price-subnote" style="color:#059669">低于中位 ${Math.abs(item.price_vs_median_pct).toFixed(1)}%</span>` : item.price_vs_median_pct > 0 ? `<span class="price-subnote">高于中位 ${item.price_vs_median_pct.toFixed(1)}%</span>` : ''}</td>
        <td><strong>${esc(item.sales_text)}</strong><span class="price-subnote">${esc(item.sales_metric)}</span></td>
        <td class="num-col">${item.shop_rating !== null ? `<span class="rating-value">${item.shop_rating.toFixed(1)}</span>` : '<span class="missing-value">暂无</span>'}</td>
        <td class="score-cell"><span class="score-number">${Number(item.value_score).toFixed(1)}</span><div class="mini-score-bar"><i style="width:${Math.min(100, item.value_score)}%"></i></div></td>
        <td style="max-width:190px">${badgesHtml(item.badges, 2)}</td>
        <td class="action-col"><div class="row-actions"><button type="button" class="link-btn compare-toggle-btn ${selected ? 'active' : ''}" data-toggle-compare="${esc(item.item_key)}">${selected ? '已选' : '对比'}</button>${safeUrl(item.url) ? `<a class="link-btn" href="${esc(safeUrl(item.url))}" target="_blank" rel="noopener noreferrer" title="在新标签打开商品链接">↗</a>` : ''}</div></td>
      </tr>`;
    }).join('') : `<tr><td colspan="10"><div class="empty-chart"><strong>没有符合当前筛选条件的商品</strong><span>尝试清空关键词、放宽最高价格或重置平台筛选。</span></div></td></tr>`;
  }

  function renderTrend() {
    const trend = state.report.trend || { dates: [], series: [] };
    const kindBadge = $('#trendKindBadge');
    kindBadge.textContent = trend.contains_simulated_history ? '演示趋势 · 含模拟历史点位' : '真实运行历史快照';
    kindBadge.classList.toggle('live', !trend.contains_simulated_history);

    const legendItems = trend.series.map((series) => ({ key: series.platform, label: series.short_name || series.name, color: series.color }));
    $('#trendLegend').innerHTML = legendItems.map((item) => `<button type="button" class="legend-btn" style="--c:${esc(item.color)}" data-trend-platform="${esc(item.key)}" aria-pressed="${!state.hiddenSeries.has(item.key)}"><i></i>${esc(item.label)}</button>`).join('');
    $('#trendMedianToggle').checked = state.showMedian;
    $('#trendNote').textContent = trend.note || '';

    renderTrendChart(trend);
    renderTrendInsights(trend);
  }

  function renderTrendChart(trend) {
    const container = $('#trendChart');
    const dates = trend.dates || [];
    const visibleSeries = (trend.series || []).filter((series) => !state.hiddenSeries.has(series.platform));
    const plotSeries = visibleSeries.map((series) => ({ ...series, dashed: false }));
    if (state.showMedian && (trend.overall_median || []).some((value) => value !== null)) {
      plotSeries.push({ platform: '__median__', name: '整体样本中位价', color: '#475569', data: trend.overall_median || [], dashed: true });
    }
    const hasValues = dates.length > 0 && plotSeries.some((series) => series.data.some((value) => value !== null));
    if (!hasValues) {
      container.innerHTML = '<div class="empty-chart"><strong>当前筛选没有可绘制的价格点</strong><span>打开上方平台图例，或多次运行实时采集以累积历史。</span></div>';
      $('#trendInsights').innerHTML = '';
      return;
    }

    const W = 820, H = 350, L = 62, R = 24, T = 22, B = 54;
    const plotW = W - L - R, plotH = H - T - B;
    const allValues = plotSeries.flatMap((series) => series.data.filter((value) => value !== null).map(Number));
    const rawMin = Math.min(...allValues), rawMax = Math.max(...allValues);
    const pad = (rawMax - rawMin) * 0.12 || Math.max(rawMax * 0.05, 5);
    const ticks = niceTicks(Math.max(0, rawMin - pad), rawMax + pad, 5);
    const minY = ticks[0], maxY = ticks[ticks.length - 1];
    const x = (index) => dates.length === 1 ? L + plotW / 2 : L + (index / (dates.length - 1)) * plotW;
    const y = (value) => T + plotH - ((value - minY) / Math.max(1e-9, maxY - minY)) * plotH;

    let svg = `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="${esc(state.report.keyword)} 价格趋势折线图">`;
    ticks.forEach((tick) => {
      const yy = y(tick);
      svg += `<line x1="${L}" y1="${yy}" x2="${W - R}" y2="${yy}" stroke="#e8eef6"/><text x="${L - 9}" y="${yy + 4}" text-anchor="end" font-size="10" fill="#64748b">¥${tick >= 10000 ? (tick / 10000) + '万' : Number(tick.toFixed(2))}</text>`;
    });

    const labelIndexes = [];
    const maxLabels = dates.length <= 8 ? dates.length : 8;
    for (let i = 0; i < maxLabels; i++) {
      const index = dates.length === 1 ? 0 : Math.round(i * (dates.length - 1) / (maxLabels - 1));
      if (!labelIndexes.includes(index)) labelIndexes.push(index);
    }
    labelIndexes.forEach((index) => {
      svg += `<text x="${x(index)}" y="${H - B + 21}" text-anchor="middle" font-size="10.5" fill="#64748b">${esc((trend.date_labels || [])[index] || dates[index].slice(5))}</text>`;
      svg += `<line x1="${x(index)}" y1="${H - B}" x2="${x(index)}" y2="${H - B + 5}" stroke="#cbd5e1"/>`;
    });
    svg += `<text x="${L + plotW / 2}" y="${H - 7}" text-anchor="middle" font-size="10.5" fill="#94a3b8">采集日期（按天汇总当日最新观测）</text>`;

    plotSeries.forEach((series) => {
      let path = '';
      let penDown = false;
      series.data.forEach((value, index) => {
        if (value === null || value === undefined) {
          penDown = false;
          return;
        }
        const px = x(index).toFixed(1), py = y(value).toFixed(1);
        path += `${penDown ? ' L' : ' M'}${px} ${py}`;
        penDown = true;
      });
      svg += `<path d="${path}" fill="none" stroke="${esc(series.color)}" stroke-width="${series.dashed ? 2 : 2.7}" stroke-linecap="round" stroke-linejoin="round" ${series.dashed ? 'stroke-dasharray="7 6"' : ''}/>`;
      series.data.forEach((value, index) => {
        if (value === null || value === undefined) return;
        svg += `<circle cx="${x(index).toFixed(1)}" cy="${y(value).toFixed(1)}" r="${series.dashed ? 2.4 : dates.length <= 20 ? 3.7 : 2.6}" fill="${series.dashed ? '#fff' : esc(series.color)}" stroke="${esc(series.color)}" stroke-width="1.8"><title>${esc(dates[index])} · ${esc(series.name)}：${fmtMoney(value)}</title></circle>`;
      });
    });

    svg += `<g id="trendHoverGroup" visibility="hidden"><line id="trendHoverLine" x1="0" y1="${T}" x2="0" y2="${H - B}" stroke="#0f172a" stroke-opacity=".45" stroke-dasharray="3 3"/></g>`;
    svg += `<rect id="trendHoverHit" x="${L}" y="${T}" width="${plotW}" height="${plotH}" fill="transparent" style="cursor:crosshair"/>`;
    svg += '</svg>';
    container.innerHTML = svg;

    const svgNode = $('svg', container);
    const hit = $('#trendHoverHit', container);
    const group = $('#trendHoverGroup', container);
    const line = $('#trendHoverLine', container);
    hit.addEventListener('pointermove', (event) => {
      const bounds = svgNode.getBoundingClientRect();
      const svgX = (event.clientX - bounds.left) * (W / Math.max(1, bounds.width));
      const ratio = Math.max(0, Math.min(1, (svgX - L) / plotW));
      const index = dates.length === 1 ? 0 : Math.round(ratio * (dates.length - 1));
      const xx = x(index);
      line.setAttribute('x1', xx.toFixed(1));
      line.setAttribute('x2', xx.toFixed(1));
      group.setAttribute('visibility', 'visible');
      const lines = [`<strong>${esc(dates[index])}</strong>`];
      plotSeries.forEach((series) => {
        const value = series.data[index];
        lines.push(`<span style="display:inline-block;width:7px;height:7px;border-radius:50%;background:${esc(series.color)};margin-right:5px"></span>${esc(series.name)}：<b>${value !== null && value !== undefined ? fmtMoney(value) : '无数据'}</b>`);
      });
      showTooltip(event, lines.join('<br>'));
    });
    hit.addEventListener('pointerleave', () => { hideTooltip(); group.setAttribute('visibility', 'hidden'); });
  }

  function renderTrendInsights(trend) {
    const container = $('#trendInsights');
    const mins = (trend.overall_min || []).map((value, index) => ({ value, index })).filter((entry) => entry.value !== null);
    const meds = (trend.overall_median || []).map((value, index) => ({ value, index })).filter((entry) => entry.value !== null);
    if (!mins.length || !meds.length) {
      container.innerHTML = '';
      return;
    }
    const lowestDay = mins.reduce((best, current) => current.value < best.value ? current : best, mins[0]);
    const firstMedian = meds[0], lastMedian = meds[meds.length - 1];
    const change = firstMedian.value ? (lastMedian.value - firstMedian.value) / firstMedian.value * 100 : 0;
    const currentPlatformBest = (state.report.items || [])[0];
    container.innerHTML = `
      <div class="insight-tile"><span>区间全网最低价</span><strong style="color:#059669">${fmtMoney(lowestDay.value)}</strong><small>${esc((trend.dates || [])[lowestDay.index] || '')}</small></div>
      <div class="insight-tile"><span>中位价区间变化</span><strong style="color:${change <= 0 ? '#059669' : '#d97706'}">${change > 0 ? '+' : ''}${change.toFixed(1)}%</strong><small>${esc(firstMedian.value ? fmtMoney(firstMedian.value) : '')} → ${esc(fmtMoney(lastMedian.value))}</small></div>
      <div class="insight-tile"><span>当前截面最低</span><strong>${currentPlatformBest ? fmtMoney(currentPlatformBest.price) : '—'}</strong><small>${currentPlatformBest ? esc((PLATFORM_META[currentPlatformBest.platform] || {}).label) : '暂无商品'}</small></div>
    `;
  }

  function renderDiagnostics() {
    const report = state.report;
    $('#diagnosticGrid').innerHTML = (report.platforms || []).map((platform) => {
      const meta = PLATFORM_META[platform.platform] || { color: '#64748b', label: platform.platform, short: '店' };
      const link = safeUrl(platform.source_url);
      return `<article class="card diagnostic-card ${esc(platform.status)}">
        <div class="diag-head"><div class="diag-platform"><span class="platform-mini-logo" style="background:${esc(meta.color)}">${esc(meta.short)}</span><span>${esc(platform.label || meta.label)}</span></div><span class="status-pill ${esc(platform.status)}">${esc(STATUS_LABELS[platform.status] || platform.status)}</span></div>
        <div class="diag-stats">
          <div><span>原始候选</span><strong>${platform.count || 0}</strong></div>
          <div><span>清洗后</span><strong>${platform.clean_count || 0}</strong></div>
          <div><span>耗时</span><strong>${Number(platform.elapsed_ms || 0).toLocaleString()} ms</strong></div>
          <div><span>请求数</span><strong>${platform.request_count || 0}</strong></div>
        </div>
        <div class="diag-message">${esc(platform.message || '无附加消息')}</div>
        <div class="diag-foot"><span>${platform.request_count ? '外部 HTTP 请求' : '本地样本生成'}</span>${link ? `<a class="text-link" href="${esc(link)}" target="_blank" rel="noopener noreferrer">查看入口 URL ↗</a>` : '<span>—</span>'}</div>
      </article>`;
    }).join('');

    const removed = report.stats.removed_examples || [];
    $('#removedExamples').innerHTML = removed.length ? removed.map((row) => `<div class="removed-row"><div><strong>${esc(truncate(row.title, 34))}</strong><small>${esc(row.reason)} · 第 ${esc(row.source_page)} 页</small></div><span class="removed-price">${esc(row.raw_price)}</span></div>`).join('') : '<div class="empty-chart" style="min-height:130px"><strong>本次没有整条剔除记录</strong><span>字段级缺失说明见商品行的 ⓘ 标记。</span></div>';
    const extraNotes = (report.score_model && report.score_model.description) ? [`性价比模型：${report.score_model.description}`] : [];
    $('#methodNotes').innerHTML = [...(report.method_notes || []), ...extraNotes].map((note) => `<li>${esc(note)}</li>`).join('');
  }

  function downloadBlob(content, filename, mimeType) {
    const blob = new Blob([content], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = filename;
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  function downloadReport(kind) {
    const report = state.report;
    const stem = `PriceLens_${String(report.keyword || 'report').replace(/[\\/:*?"<>|\s]+/g, '_').slice(0, 28)}_${report.run_id}`;
    if (kind === 'json') {
      const payload = { ...report };
      delete payload.raw_items;
      downloadBlob(JSON.stringify(payload, null, 2), `${stem}.json`, 'application/json;charset=utf-8');
      toast('已导出清洗后 JSON（原始记录保留在当前报告内存中）。', 'success');
      return;
    }
    const headers = ['序号', '平台', '商品名称', '价格(元)', '销量/评价数值', '销量口径', '店铺评分', '店铺名称', '性价比得分', '标签', '商品链接', '来源模式'];
    const cell = (value) => `"${String(value ?? '').replace(/"/g, '""')}"`;
    const rows = (report.items || []).map((item, index) => [
      index + 1, (PLATFORM_META[item.platform] || {}).label || item.platform, item.title, item.price.toFixed(2),
      item.sales ?? '', item.sales_metric, item.shop_rating ?? '', item.shop_name, item.value_score,
      (item.badges || []).join(' / '), item.url, report.mode,
    ].map(cell).join(','));
    downloadBlob('\ufeff' + headers.map(cell).join(',') + '\r\n' + rows.join('\r\n'), `${stem}.csv`, 'text/csv;charset=utf-8');
    toast(`已导出 ${report.items.length} 条清洗排序结果 CSV。`, 'success');
  }

  function showRunErrorBanner(message) {
    const existing = $('#lastRunError');
    if (existing) existing.remove();
    const node = document.createElement('div');
    node.id = 'lastRunError';
    node.className = 'source-banner warn';
    node.style.marginTop = '10px';
    node.innerHTML = `<span>▲</span><div><strong>本次运行请求未完成，下方仍保留上一次报告：</strong>${esc(message)}</div>`;
    $('#sourceBanner').before(node);
  }

  async function submitCollect(event) {
    event.preventDefault();
    if (state.running) return;
    const keyword = $('#keywordInput').value.trim();
    const platforms = $$('input[name="platforms"]:checked').map((input) => input.value);
    const mode = $('input[name="mode"]:checked').value;
    const transport = $('#transportSelect').value;
    if (!keyword) {
      toast('请输入商品关键词。', 'warn');
      $('#keywordInput').focus();
      return;
    }
    if (!platforms.length) {
      toast('请至少选择一个采集平台。', 'warn');
      return;
    }
    if (window.__STANDALONE_EXPORT__) {
      toast('当前打开的是离线导出报告，可直接浏览全部图表；输入关键词现场运行请执行 python3 price_tool.py serve --port 8000 后访问本地服务地址。', 'warn', 8500);
      $('#lastRunError') && $('#lastRunError').remove();
      showRunErrorBanner('当前文件由 CLI 静态导出，不连接本地后端。启动 python3 price_tool.py serve --port 8000 后，在 http://127.0.0.1:8000 输入关键词即可现场运行。');
      return;
    }

    const pages = Number($('#pagesSelect').value);
    const limit = Number($('#limitSelect').value);
    const timeout = Number($('#timeoutSelect').value);
    const enrich = $('#enrichCheckbox').checked;
    const payload = { keyword, platforms, mode, transport, pages, limit, timeout, enrich };

    state.running = true;
    $('#runBtn').disabled = true;
    $('#runBtnText').textContent = '正在现场运行…';
    $('#runProgress').hidden = false;
    $('#lastRunError') && $('#lastRunError').remove();
    hideTooltip();

    const started = performance.now();
    let phase = 0;
    const timer = window.setInterval(() => {
      const elapsed = (performance.now() - started) / 1000;
      $('#progressTimer').textContent = elapsed.toFixed(1) + 's';
      phase += 1;
      let text;
      if (mode === 'demo') {
        text = phase < 6 ? '正在生成确定性样本并执行字段标准化…' : '正在计算去重结果、性价比得分与趋势快照…';
      } else if (transport === 'browser') {
        text = phase < 30 ? '正在启动浏览器会话、渲染搜索页并捕获接口 JSON…' : '平台仍在加载或等待登录态，受请求超时保护约束…';
      } else {
        text = phase < 30 ? '正在并发请求所选平台，执行限速、重试与页面解析…' : '部分平台响应较慢或正在退避重试，请稍候…';
      }
      $('#progressStage').textContent = text;
    }, 120);

    const controller = new AbortController();
    const maxWaitMs = mode === 'demo' ? 25000 : Math.max(90000, timeout * pages * 3500 + 30000);
    const abortTimer = window.setTimeout(() => controller.abort(), maxWaitMs);

    try {
      const response = await fetch('/api/collect', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
        signal: controller.signal,
      });
      let data;
      try {
        data = await response.json();
      } catch (_) {
        throw new Error(`服务返回非 JSON 响应（HTTP ${response.status}）`);
      }
      if (!response.ok) throw new Error(data.message || `HTTP ${response.status}`);

      state.report = data;
      state.selected = new Set((data.default_compare_keys || []).slice(0, 4));
      state.hiddenSeries.clear();
      resetFilterControls();
      const hasDuplicate = (data.items || []).some((item) => item.merged_duplicates > 0);
      state.jsonScenario = hasDuplicate ? 'duplicate' : 'normal';
      renderAll();

      if (mode === 'demo') {
        toast(`演示运行完成：原始 ${data.stats.raw_count} 条 → 有效 ${data.stats.final_count} 条，已按价格升序。`, 'success');
      } else if (!data.items.length) {
        toast('实时采集未取得有效商品，已展示逐平台诊断；没有混入演示数据。', 'warn', 6500);
      } else {
        toast(`实时采集完成：获得 ${data.items.length} 条有效报价（状态：${data.status === 'partial' ? '部分成功' : '成功'}）。`, data.status === 'partial' ? 'warn' : 'success', 6000);
      }
      $('#overview').scrollIntoView({ behavior: 'smooth', block: 'start' });
    } catch (error) {
      const message = error && error.name === 'AbortError' ? `前端等待超过 ${Math.round(maxWaitMs / 1000)} 秒已中止，请缩小页数/上限或检查网络。` : (error.message || String(error));
      showRunErrorBanner(message);
      toast('运行失败：' + message, 'error', 7000);
    } finally {
      window.clearInterval(timer);
      window.clearTimeout(abortTimer);
      state.running = false;
      $('#runBtn').disabled = false;
      $('#runBtnText').textContent = '运行采集对比';
      $('#runProgress').hidden = true;
    }
  }

  function bindEvents() {
    $('#collectForm').addEventListener('submit', submitCollect);
    $('#clearKeywordBtn').addEventListener('click', () => { $('#keywordInput').value = ''; $('#keywordInput').focus(); });
    $('#downloadJsonBtn').addEventListener('click', () => downloadReport('json'));
    $('#downloadCsvBtn').addEventListener('click', () => downloadReport('csv'));
    $('#resetSampleBtn').addEventListener('click', () => {
      state.report = clone(initialTemplate);
      state.selected = new Set((initialTemplate.default_compare_keys || []).slice(0, 4));
      state.hiddenSeries.clear();
      state.exampleView = 'paired';
      state.jsonScenario = 'duplicate';
      resetFilterControls();
      $('#keywordInput').value = initialTemplate.keyword || '无线降噪耳机';
      $('input[name="mode"][value="demo"]').checked = true;
      $$('input[name="platforms"]').forEach((input) => { input.checked = true; });
      $('#lastRunError') && $('#lastRunError').remove();
      renderAll();
      toast('已恢复首屏初始示例及对应清洗结果。', 'success');
    });

    $$('input[name="mode"]').forEach((input) => input.addEventListener('change', () => {
      $('#liveHelpBanner').hidden = input.value !== 'live';
      if (input.value === 'live' && $('#transportSelect').value === 'browser' && !window.__STANDALONE_EXPORT__) {
        toast('已选择 Playwright 浏览器通道；若未安装依赖，平台状态会明确提示安装命令。', 'info');
      }
    }));
    $('#transportSelect').addEventListener('change', () => {
      const mode = $('input[name="mode"]:checked').value;
      if (mode === 'live') $('#liveHelpBanner').hidden = false;
    });

    $$('#exampleViewTabs button').forEach((button) => button.addEventListener('click', () => {
      state.exampleView = button.dataset.exampleView;
      renderExample();
    }));
    $('#jsonScenarioSelect').addEventListener('change', (event) => {
      state.jsonScenario = event.target.value;
      renderExample();
    });

    $('#presetPlatformMinBtn').addEventListener('click', () => {
      const keys = [];
      ['jd', 'taobao', 'pdd'].forEach((platform) => {
        const first = (state.report.items || []).find((item) => item.platform === platform);
        if (first) keys.push(first.item_key);
      });
      state.selected = new Set(keys.slice(0, 4));
      renderRecommendations();
      renderCompare();
      renderItemsTable();
    });
    $('#presetTopScoreBtn').addEventListener('click', () => {
      state.selected = new Set((state.report.recommendations || []).slice(0, 4).map((item) => item.item_key));
      renderRecommendations();
      renderCompare();
      renderItemsTable();
    });
    $('#clearCompareBtn').addEventListener('click', () => {
      state.selected.clear();
      renderRecommendations();
      renderCompare();
      renderItemsTable();
    });

    document.addEventListener('click', (event) => {
      const toggleButton = event.target.closest('[data-toggle-compare]');
      if (toggleButton) {
        toggleCompare(toggleButton.dataset.toggleCompare);
        renderRecommendations();
        return;
      }
      const removeButton = event.target.closest('[data-remove-compare]');
      if (removeButton) {
        toggleCompare(removeButton.dataset.removeCompare);
        renderRecommendations();
      }
    });

    document.addEventListener('change', (event) => {
      const checkbox = event.target.closest('[data-compare-check]');
      if (!checkbox) return;
      const before = new Set(state.selected);
      toggleCompare(checkbox.dataset.compareCheck);
      if (before.size === state.selected.size && !before.has(checkbox.dataset.compareCheck)) {
        checkbox.checked = false;
      }
      renderRecommendations();
    });

    $('#filterQuery').addEventListener('input', (event) => { state.filters.query = event.target.value; renderItemsTable(); });
    $('#filterPlatform').addEventListener('change', (event) => { state.filters.platform = event.target.value; renderItemsTable(); });
    $('#filterBadge').addEventListener('change', (event) => { state.filters.badge = event.target.value; renderItemsTable(); });
    $('#filterMaxPrice').addEventListener('input', (event) => { state.filters.maxPrice = event.target.value; renderItemsTable(); });
    $('#filterSort').addEventListener('change', (event) => { state.filters.sort = event.target.value; renderItemsTable(); });
    $('#resetFiltersBtn').addEventListener('click', () => { resetFilterControls(); renderItemsTable(); });

    $('#trendLegend').addEventListener('click', (event) => {
      const button = event.target.closest('[data-trend-platform]');
      if (!button) return;
      const key = button.dataset.trendPlatform;
      if (state.hiddenSeries.has(key)) state.hiddenSeries.delete(key);
      else state.hiddenSeries.add(key);
      renderTrend();
    });
    $('#trendMedianToggle').addEventListener('change', (event) => { state.showMedian = event.target.checked; renderTrendChart(state.report.trend || {}); });

    $$('.arch-tabs button').forEach((button) => button.addEventListener('click', () => {
      const key = button.dataset.archTab;
      $$('.arch-tabs button').forEach((tab) => {
        const active = tab === button;
        tab.classList.toggle('active', active);
        tab.setAttribute('aria-selected', active ? 'true' : 'false');
      });
      $$('[data-arch-panel]').forEach((panel) => { panel.hidden = panel.dataset.archPanel !== key; });
    }));

    $$('[data-copy]').forEach((button) => button.addEventListener('click', async () => {
      const text = button.dataset.copy;
      try {
        await navigator.clipboard.writeText(text);
        toast('命令已复制到剪贴板。', 'success');
      } catch (_) {
        toast('命令：' + text, 'info', 6000);
      }
    }));

    if (!window.__STANDALONE_EXPORT__) {
      fetch('/api/health', { cache: 'no-store' }).then((response) => response.ok ? response.json() : Promise.reject()).then((data) => {
        $('#serverState span').textContent = data.playwright_installed ? 'API 在线 · Playwright 已安装' : 'API 在线 · HTTP 通道就绪';
        $('#serverState').title = data.playwright_installed ? 'Playwright Python 包已安装；浏览器二进制仍需通过 playwright install chromium 安装' : '实时浏览器通道需安装 Playwright；演示模式无需安装';
      }).catch(() => {
        $('#serverState span').textContent = '本地 API 连接断开';
      });
    } else {
      $('#serverState span').textContent = '静态导出 · 离线查看';
    }
  }

  bindEvents();
  renderAll();
})();
