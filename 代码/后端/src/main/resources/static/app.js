/* Q2 乡镇负责人计提测算系统前端 */
let TOKEN = '';
let PENDING = null;
let USER = null;
let ALL_RESULTS = [];          // 全量计提结果（用于期间筛选与图表）
const CHARTS = {};             // ECharts 实例，便于 resize

const FLAG_MAP = {
  NORMAL: { text: '正常', cls: 'badge-ok', color: '#16a34a' },
  VETO:   { text: '否决', cls: 'badge-bad', color: '#dc2626' },
  CAP:    { text: '封顶', cls: 'badge-warn', color: '#f59e0b' },
  FLOOR:  { text: '保底', cls: 'badge-info', color: '#0891b2' }
};
const FLAG_OF = f => FLAG_MAP[f] || { text: f || '-', cls: 'badge-mute', color: '#94a3b8' };
const NUM = v => Number(v) || 0;
function fmtAmount(v) {
  v = NUM(v);
  return v >= 10000 ? (v / 10000).toFixed(1) + '万' : v.toLocaleString('zh-CN', { maximumFractionDigits: 0 });
}
function fmtFull(v) { return NUM(v).toLocaleString('zh-CN', { maximumFractionDigits: 2 }); }

function $(id) { return document.getElementById(id); }
function showErr(id, msg) { $(id).textContent = msg || ''; }

// 上传状态提示：必须放在预览面板之外（面板默认 hidden），
// 否则解析失败时错误被隐藏，页面看起来像「点击上传没反应」。
function showUpload(msg, color) {
  const el = $('uploadMsg');
  el.textContent = msg || '';
  el.style.color = color || '#64748b';
  el.style.display = msg ? 'block' : 'none';
  el.style.background = color === '#16a34a' ? '#f0fdf4' : (color === '#dc2626' ? '#fef2f2' : '#f6f9ff');
}

async function api(path, options = {}) {
  options.headers = Object.assign({ 'X-Token': TOKEN }, options.headers || {});
  if (options.body && typeof options.body === 'object' && !(options.body instanceof FormData)) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(options.body);
  }
  const r = await fetch(path, options);
  let j;
  try { j = await r.json(); } catch (e) { throw new Error('服务返回格式异常'); }
  if (r.status === 401) { logout(); throw new Error('登录已过期'); }
  if (j.code !== 0) throw new Error(j.message || '请求失败');
  return j.data;
}

function table(el, rows, cols) {
  if (!rows || !rows.length) { el.innerHTML = '<tr><td colspan="10" style="text-align:center;color:#94a3b8;padding:24px">暂无数据</td></tr>'; return; }
  const head = '<thead><tr>' + cols.map(c => `<th>${c.label}</th>`).join('') + '</tr></thead>';
  const body = '<tbody>' + rows.map(r => '<tr>' + cols.map(c => {
    let v = c.get ? c.get(r) : (r[c.key] ?? '');
    if (v === null || v === undefined) v = '';
    const cls = (c.cls ? c.cls(r) : '') + (c.num ? ' num' : '');
    return `<td class="${cls}">${v}</td>`;
  }).join('') + '</tr>').join('') + '</tbody>';
  el.innerHTML = head + body;
}

async function doLogin() {
  try {
    const d = await api('/api/auth/login', { method: 'POST', body: { username: $('u').value, password: $('p').value } });
    TOKEN = d.token; USER = d;
    $('login').classList.add('hidden');
    $('main').classList.remove('hidden');
    $('who').textContent = `${d.displayName}（${d.role}${d.orgName ? ' / ' + d.orgName : ''}）`;
    switchTab('import');
    loadResults();
  } catch (e) { showErr('loginMsg', e.message); }
}

function quickLogin(u) { $('u').value = u; $('p').value = '123456'; doLogin(); }
function logout() { TOKEN = ''; USER = null; $('main').classList.add('hidden'); $('login').classList.remove('hidden'); }

$('btnLogin').onclick = doLogin;
$('btnLogout').onclick = logout;

function switchTab(name) {
  document.querySelectorAll('.tabs button').forEach(b => b.classList.toggle('active', b.dataset.tab === name));
  document.querySelectorAll('main .panel').forEach(p => p.classList.add('hidden'));
  $('tab-' + name).classList.remove('hidden');
  if (name === 'import') loadBatches();
  if (name === 'result') { loadResults(); setTimeout(resizeCharts, 60); }
  if (name === 'targets') loadTargets();
  if (name === 'rules') loadRules();
  if (name === 'logs') loadLogs();
}
document.querySelectorAll('.tabs button').forEach(b => b.onclick = () => switchTab(b.dataset.tab));

// 拖入上传 + 预览
document.querySelectorAll('.drop').forEach(box => {
  const input = box.querySelector('input');
  // 修复：input.click() 触发的 click 会冒泡回 box.onclick 造成无限递归，
  // 导致「点击选择文件」无响应或浏览器卡死。
  input.onclick = e => e.stopPropagation();
  box.onclick = e => { if (e.target !== input) input.click(); };
  input.onchange = e => e.target.files[0] && uploadPreview(e.target.files[0], box.dataset.type);
  box.ondragover = e => { e.preventDefault(); box.classList.add('over'); };
  box.ondragleave = () => box.classList.remove('over');
  box.ondrop = e => {
    e.preventDefault(); box.classList.remove('over');
    if (e.dataTransfer.files[0]) uploadPreview(e.dataTransfer.files[0], box.dataset.type);
  };
});

async function uploadPreview(file, importType) {
  const fd = new FormData();
  fd.append('file', file);
  fd.append('importType', importType);
  fd.append('period', $('period').value);
  showUpload('正在解析 ' + file.name + ' ...', '#64748b');
  try {
    const d = await api('/api/data/import/preview', { method: 'POST', body: fd });
    if (!d.rows || !d.rows.length) throw new Error('文件解析后没有数据行，请检查表头与内容');
    PENDING = { importType, fileName: d.fileName, defaultPeriod: d.defaultPeriod, rows: d.rows };
    $('preview').classList.remove('hidden');
    $('previewTitle').textContent = `解析预览 · ${importType === 'TARGET' ? '目标' : '完成值'}`;
    $('previewMeta').textContent = `共 ${d.totalRows} 行，异常 ${d.errorRows} 行`;
    $('mapping').textContent = '字段映射：' + Object.entries(d.headerMapping || {}).map(([k, v]) => `${k} → ${v}`).join('；');
    table($('previewTable'), d.rows, [
      { label: '行号', key: 'rowNo' }, { label: '分公司/乡镇', key: 'orgName' },
      { label: '期间', key: 'period' }, { label: '数值', key: 'value' },
      { label: '校验结果', get: r => (r.errors || []).length ? (r.errors || []).join('; ') : '通过',
        cls: r => (r.errors || []).length ? 'bad' : 'good' }
    ]);
    showErr('importMsg', '');
    showUpload('解析完成：共 ' + d.totalRows + ' 行，异常 ' + d.errorRows + ' 行。请核对下方预览后点「确认导入并自动测算」。', '#16a34a');
  } catch (e) {
    showErr('importMsg', e.message);
    showUpload('上传失败：' + e.message, '#dc2626');
  }
}

$('btnCancel').onclick = () => { PENDING = null; $('preview').classList.add('hidden'); showUpload('', ''); };
$('btnConfirm').onclick = async () => {
  if (!PENDING) return;
  try {
    const d = await api('/api/data/import/confirm', { method: 'POST', body: PENDING });
    const msg = `导入成功 ${d.successCount} 行、失败 ${d.failCount} 行，自动重算 ${d.recalculated} 条（批次 ${d.batchNo}）`;
    showErr('importMsg', msg);
    showErr('resultMsg', msg);
    showUpload(msg, '#16a34a');
    $('importMsg').style.color = d.successCount ? '#16a34a' : '#dc2626';
    PENDING = null; $('preview').classList.add('hidden');
    // 上传后立即刷新全部只读数据，避免停留在导入页误以为「没有拿到数据」
    loadResults();
    loadTargets();
    loadBatches();
  } catch (e) {
    showErr('importMsg', e.message); $('importMsg').style.color = '#dc2626';
    showUpload('导入失败：' + e.message, '#dc2626');
  }
};

/* ---------------- 计提结果看板：KPI + 离线 ECharts 图表 ---------------- */
function ensureChart(id) {
  if (CHARTS[id]) return CHARTS[id];
  const el = $(id);
  if (!el || !window.echarts || !el.clientWidth) return null;
  CHARTS[id] = window.echarts.init(el);
  return CHARTS[id];
}
function resizeCharts() { Object.keys(CHARTS).forEach(k => { try { CHARTS[k].resize(); } catch (e) {} }); }
window.addEventListener('resize', resizeCharts);

function fillPeriodOptions(rows) {
  const sel = $('resultPeriod'), cur = sel.value;
  const periods = [...new Set(rows.map(r => String(r.period || '')))].filter(Boolean).sort().reverse();
  sel.innerHTML = '<option value="">全部期间</option>' +
    periods.map(p => `<option value="${p}">${p}</option>`).join('');
  sel.value = periods.includes(cur) ? cur : '';
}

function renderKpi(rows) {
  const total = rows.reduce((s, r) => s + NUM(r.final_commission), 0);
  const avg = rows.length ? rows.reduce((s, r) => s + NUM(r.achieve_rate), 0) / rows.length : 0;
  $('kpiOrgs').textContent = rows.length;
  $('kpiTotal').textContent = fmtAmount(total);
  $('kpiTotalSub').textContent = '最终计提 ' + fmtFull(total) + ' 元';
  $('kpiRate').textContent = (avg * 100).toFixed(1) + '%';
  $('kpiRateSub').textContent = '按 ' + rows.length + ' 个单位算术平均';
  $('kpiVeto').textContent = rows.filter(r => r.adjust_flag === 'VETO').length;
  $('kpiAdjust').textContent = rows.filter(r => r.adjust_flag === 'CAP' || r.adjust_flag === 'FLOOR').length;
}

function renderResultTable(rows) {
  table($('resultTable'), rows, [
    { label: '期间', key: 'period' },
    { label: '分公司 / 乡镇', key: 'org_name' },
    { label: '目标(万)', num: true, get: r => fmtFull(r.target_value) },
    { label: '完成(万)', num: true, get: r => fmtFull(r.actual_value) },
    { label: '达成率', get: r => {
        const v = NUM(r.achieve_rate) * 100;
        const c = v < 60 ? 'low' : (v >= 100 ? 'high' : '');
        return `<div class="rate-cell ${c}"><span>${v.toFixed(1)}%</span>` +
               `<span class="rate-bar"><i style="width:${Math.min(v, 150) / 1.5}%"></i></span></div>`;
      } },
    { label: '阶梯计提(元)', num: true, get: r => fmtFull(r.raw_commission) },
    { label: '最终计提(元)', num: true, get: r => `<b class="good">${fmtFull(r.final_commission)}</b>` },
    { label: '调整标记', get: r => { const f = FLAG_OF(r.adjust_flag); return `<span class="badge ${f.cls}">${f.text}</span>`; } },
    { label: '规则版本', key: 'rule_version' }
  ]);
}

function renderCharts(rows) {
  const c1 = ensureChart('chartCompare'), c2 = ensureChart('chartRank'), c3 = ensureChart('chartFlags');
  if (!c1 || !c2 || !c3) return;
  const orgs = rows.map(r => r.org_name);
  const font = { fontFamily: 'Microsoft YaHei, sans-serif' };
  const empty = { title: { text: '暂无数据', left: 'center', top: 'center', textStyle: { color: '#94a3b8', fontSize: 13 } } };

  // 1) 目标 vs 完成 + 达成率折线（双轴）
  c1.setOption(rows.length ? {
    textStyle: font,
    color: ['#93c5fd', '#2563eb', '#f59e0b'],
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { data: ['目标(万)', '完成(万)', '达成率'], top: 0, textStyle: { fontSize: 11 } },
    grid: { left: 56, right: 58, top: 36, bottom: orgs.length > 6 ? 70 : 42 },
    xAxis: { type: 'category', data: orgs,
      axisLabel: { rotate: orgs.length > 6 ? 32 : 0, fontSize: 10, interval: 0 }, axisTick: { alignWithLabel: true } },
    yAxis: [
      { type: 'value', name: '万元', nameTextStyle: { fontSize: 10 }, axisLabel: { fontSize: 10 }, splitLine: { lineStyle: { color: '#eef2f8' } } },
      { type: 'value', name: '达成率%', nameTextStyle: { fontSize: 10 }, axisLabel: { fontSize: 10, formatter: '{value}%' }, splitLine: { show: false } }
    ],
    series: [
      { name: '目标(万)', type: 'bar', barMaxWidth: 22, itemStyle: { borderRadius: [3, 3, 0, 0] }, data: rows.map(r => NUM(r.target_value)) },
      { name: '完成(万)', type: 'bar', barMaxWidth: 22, itemStyle: { borderRadius: [3, 3, 0, 0] }, data: rows.map(r => NUM(r.actual_value)) },
      { name: '达成率', type: 'line', yAxisIndex: 1, smooth: true, symbolSize: 6, lineStyle: { width: 2.5 },
        data: rows.map(r => +(NUM(r.achieve_rate) * 100).toFixed(1)) }
    ]
  } : empty, true);

  // 2) 最终计提金额排行（降序，否决项标红）
  const sorted = rows.slice().sort((a, b) => NUM(b.final_commission) - NUM(a.final_commission)).reverse();
  c2.setOption(sorted.length ? {
    textStyle: font,
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, formatter: p => `${p[0].name}<br/>最终计提：${fmtFull(p[0].value)} 元` },
    grid: { left: 96, right: 66, top: 12, bottom: 22 },
    xAxis: { type: 'value', axisLabel: { fontSize: 10, formatter: v => v >= 10000 ? (v / 10000) + '万' : v }, splitLine: { lineStyle: { color: '#eef2f8' } } },
    yAxis: { type: 'category', data: sorted.map(r => r.org_name), axisLabel: { fontSize: 10.5 } },
    series: [{ type: 'bar', barMaxWidth: 18,
      data: sorted.map(r => ({ value: NUM(r.final_commission), itemStyle: { color: FLAG_OF(r.adjust_flag).color, borderRadius: [0, 4, 4, 0] } })),
      label: { show: true, position: 'right', fontSize: 10, formatter: p => fmtAmount(p.value) } }]
  } : empty, true);

  // 3) 调整标记分布（环形）
  const groups = {};
  rows.forEach(r => { const f = FLAG_OF(r.adjust_flag); groups[f.text] = (groups[f.text] || 0) + 1; });
  const palette = Object.fromEntries(Object.values(FLAG_MAP).map(f => [f.text, f.color]));
  c3.setOption(rows.length ? {
    textStyle: font,
    tooltip: { trigger: 'item', formatter: '{b}：{c} 个 ({d}%)' },
    legend: { bottom: 0, textStyle: { fontSize: 11 } },
    series: [{ type: 'pie', radius: ['42%', '66%'], center: ['50%', '45%'],
      data: Object.entries(groups).map(([k, v]) => ({ name: k, value: v, itemStyle: { color: palette[k] || '#94a3b8' } })),
      label: { fontSize: 11, formatter: '{b}\n{c} 个' },
      emphasis: { itemStyle: { shadowBlur: 10, shadowColor: 'rgba(0,0,0,.2)' } } }]
  } : empty, true);
}

function applyResultView() {
  const p = $('resultPeriod').value;
  const rows = p ? ALL_RESULTS.filter(r => String(r.period) === p) : ALL_RESULTS;
  renderKpi(rows);
  renderResultTable(rows);
  if (!$('tab-result').classList.contains('hidden')) renderCharts(rows);
}
$('resultPeriod').onchange = applyResultView;

async function loadResults() {
  try {
    ALL_RESULTS = await api('/api/data/results');
    fillPeriodOptions(ALL_RESULTS);
    applyResultView();
  } catch (e) { showErr('resultMsg', e.message); }
}

$('btnRecalc').onclick = async () => {
  try {
    const d = await api('/api/data/recalculate', { method: 'POST', body: { period: $('period').value } });
    showErr('resultMsg', `重算完成：${d.recalculated} 条（规则变更已生效）`);
    $('resultMsg').style.color = '#16a34a';
    loadResults();
  } catch (e) { showErr('resultMsg', e.message); $('resultMsg').style.color = '#dc2626'; }
};

async function loadBatches() {
  try {
    const rows = await api('/api/data/batches');
    $('batchList').textContent = (rows && rows.length)
      ? '最近导入批次：' + rows.slice(0, 3).map(b =>
          `${b.batch_no}（${b.import_type} 成功 ${b.success_count} 行 / 失败 ${b.fail_count} 行）`).join('；')
      : '暂无导入批次，拖入文件后这里会显示入库结果';
  } catch (e) { $('batchList').textContent = '批次信息加载失败：' + e.message; }
}

async function loadTargets() {
  let t, a;
  try { [t, a] = await Promise.all([api('/api/data/targets'), api('/api/data/actuals')]); }
  catch (e) { showErr('resultMsg', e.message); return; }
  table($('targetTable'), t, [
    { label: '期间', key: 'period' }, { label: '分公司', key: 'org_name' },
    { label: '目标值(万)', key: 'target_value' }, { label: '负责人', key: 'manager_name' },
    { label: '录入人', key: 'operator' }
  ]);
  table($('actualTable'), a, [
    { label: '期间', key: 'period' }, { label: '分公司', key: 'org_name' },
    { label: '完成值(万)', key: 'actual_value' }, { label: '负责人', key: 'manager_name' },
    { label: '录入人', key: 'operator' }
  ]);
}

async function loadRules() {
  try {
    const rows = await api('/api/admin/rules');
    $('ruleList').innerHTML = rows.map(r => `<div class="rule-card">
      <b>${r.version_name}</b> ｜ 生效 ${r.effective_from} ~ ${r.effective_to} ｜ 模式 ${r.calc_mode}
      ｜ 封顶 ${r.cap_amount} 元 ｜ 保底 ${r.floor_amount} 元 ｜ 否决阈值 ${r.veto_rate}
      ｜ ${r.enabled ? '<span class="good">启用中</span>' : '<span class="bad">已停用</span>'}
      <div style="margin-top:6px;color:#64748b">阶梯：` +
      (r.ladders || []).map(l => `${l.lower_bound}~${l.upper_bound}万:${(Number(l.rate)*100).toFixed(2)}%`).join('，') + `</div>
    </div>`).join('');
  } catch (e) { $('ruleList').textContent = e.message; }
}

$('btnAddRule').onclick = async () => {
  try {
    const body = {
      versionName: $('rName').value, effectiveFrom: $('rFrom').value, effectiveTo: $('rTo').value,
      calcMode: $('rMode').value, capAmount: $('rCap').value, floorAmount: $('rFloor').value,
      vetoRate: $('rVeto').value, ladders: JSON.parse($('rLadders').value)
    };
    await api('/api/admin/rules', { method: 'POST', body });
    showErr('ruleMsg', '规则版本已保存，点击「计提结果 → 按当前规则重算」即生效');
    $('ruleMsg').style.color = '#16a34a';
    loadRules();
  } catch (e) { showErr('ruleMsg', e.message); $('ruleMsg').style.color = '#dc2626'; }
};

async function loadLogs() {
  try {
    const rows = await api('/api/admin/logs');
    table($('logTable'), rows, [
      { label: '时间', key: 'created_at' }, { label: '操作人', key: 'operator' },
      { label: '角色', key: 'role' }, { label: '动作', key: 'action' },
      { label: '对象', key: 'target' }, { label: '详情', key: 'detail' },
      { label: '结果', key: 'result', cls: r => r.result === 'DENIED' ? 'bad' : 'good' }
    ]);
  } catch (e) { $('logTable').innerHTML = `<tr><td>${e.message}</td></tr>`; }
}
$('btnRefreshLogs').onclick = loadLogs;
