/* Q2 乡镇负责人计提测算系统前端 */
let TOKEN = '';
let PENDING = null;
let USER = null;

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
    const cls = c.cls ? c.cls(r) : '';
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
  if (name === 'result') loadResults();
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

async function loadResults(period = '') {
  try {
    const rows = await api('/api/data/results' + (period ? '?period=' + encodeURIComponent(period) : ''));
    table($('resultTable'), rows, [
      { label: '期间', key: 'period' }, { label: '分公司', key: 'org_name' },
      { label: '目标(万)', key: 'target_value' }, { label: '完成(万)', key: 'actual_value' },
      { label: '达成率', get: r => (Number(r.achieve_rate) * 100).toFixed(1) + '%' },
      { label: '阶梯计提(元)', key: 'raw_commission' },
      { label: '最终计提(元)', key: 'final_commission', cls: () => 'good' },
      { label: '调整标记', key: 'adjust_flag' }, { label: '规则版本', key: 'rule_version' }
    ]);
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
