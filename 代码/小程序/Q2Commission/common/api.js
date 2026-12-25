// Q2 统一接口封装：Token 鉴权 + 真实后端数据
// 重要：网络失败时不再静默返回伪造的 MOCK 数据，避免「上传后看到的还是旧数据」。
// 只有 config.USE_MOCK 显式置为 true 才走内置演示数据。
import config from './config.js';

let TOKEN = '';
export function setToken(t) { TOKEN = t || ''; try { uni.setStorageSync('q2_token', TOKEN); } catch (e) {} }
export function getToken() {
  if (!TOKEN) { try { TOKEN = uni.getStorageSync('q2_token') || ''; } catch (e) {} }
  return TOKEN;
}

// 口径与后端一致：achieve_rate 为小数（1.15 表示 115%）
const MOCK_RESULTS = [
  { org_name: '滑县', period: '2026-08', achieve_rate: 1.15, raw_commission: 9250, final_commission: 9250, adjust_flag: 'NORMAL', rule_version: 'v1' },
  { org_name: '汤阴', period: '2026-08', achieve_rate: 0.4167, raw_commission: 0, final_commission: 0, adjust_flag: 'VETO', rule_version: 'v1' },
  { org_name: '林州', period: '2026-08', achieve_rate: 1.4444, raw_commission: 13000, final_commission: 13000, adjust_flag: 'NORMAL', rule_version: 'v1' }
];

function offlineError() {
  return new Error('无法连接后端 ' + config.BASE_URL +
    '，请确认服务已启动、且手机与电脑在同一局域网');
}

function request(path, method = 'GET', body = null) {
  if (config.USE_MOCK) {
    return Promise.resolve({ code: 0, message: 'mock', data: path.indexOf('results') >= 0 ? MOCK_RESULTS : [] });
  }
  return new Promise((resolve, reject) => {
    uni.request({
      url: config.BASE_URL + path,
      method,
      timeout: 8000,
      header: Object.assign({ 'Content-Type': 'application/json' }, getToken() ? { 'X-Token': getToken() } : {}),
      data: body || undefined,
      success(res) {
        const d = res.data || {};
        if (res.statusCode === 401) { setToken(''); reject(new Error('登录已过期，请重新登录')); return; }
        if (res.statusCode === 200 && d.code === 0) resolve(d);
        else reject(new Error(d.message || ('请求失败 ' + res.statusCode)));
      },
      fail() { reject(offlineError()); }
    });
  });
}

export function login(username, password) {
  if (config.USE_MOCK) {
    setToken('MOCK_TOKEN');
    return Promise.resolve({ code: 0, data: { token: 'MOCK_TOKEN', role: 'admin', orgName: '演示数据' } });
  }
  return request('/api/auth/login', 'POST', { username, password }).then(d => {
    setToken(d.data && d.data.token);
    return d;
  });
}

/** 一步式上传：选择文件后直接解析、入库、自动测算（各端统一入口） */
export function uploadImport(filePath, importType, period) {
  if (config.USE_MOCK) {
    return Promise.resolve({ code: 0, message: 'mock 上传完成',
      data: { successCount: 3, failCount: 0, totalRows: 3, recalculated: 3 } });
  }
  return new Promise((resolve, reject) => {
    uni.uploadFile({
      url: config.BASE_URL + '/api/data/import/upload',
      filePath: filePath,
      name: 'file',
      header: getToken() ? { 'X-Token': getToken() } : {},
      formData: { importType: importType, period: period || '' },
      success(res) {
        let d = {};
        try { d = JSON.parse(res.data || '{}'); } catch (e) { reject(new Error('服务返回格式异常')); return; }
        if (res.statusCode === 401) { setToken(''); reject(new Error('登录已过期，请重新登录')); return; }
        if (res.statusCode === 200 && d.code === 0) resolve(d);
        else reject(new Error(d.message || ('上传失败 ' + res.statusCode)));
      },
      fail() { reject(offlineError()); }
    });
  });
}

export function fetchResults(period) {
  return request('/api/data/results' + (period ? '?period=' + encodeURIComponent(period) : ''));
}
export function fetchTargets(period) {
  return request('/api/data/targets' + (period ? '?period=' + encodeURIComponent(period) : ''));
}
export function fetchActuals(period) {
  return request('/api/data/actuals' + (period ? '?period=' + encodeURIComponent(period) : ''));
}
export function fetchBatches() { return request('/api/data/batches'); }

export function fetchRules() { return request('/api/admin/rules'); }
export function fetchLogs() { return request('/api/admin/logs'); }
export function recalculate(period) { return request('/api/data/recalculate', 'POST', { period }); }
