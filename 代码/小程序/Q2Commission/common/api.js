// Q2 统一接口封装：Token 鉴权 + 断网 Mock 降级
import config from './config.js';

let TOKEN = '';
export function setToken(t) { TOKEN = t || ''; try { uni.setStorageSync('q2_token', TOKEN); } catch (e) {} }
export function getToken() {
  if (!TOKEN) { try { TOKEN = uni.getStorageSync('q2_token') || ''; } catch (e) {} }
  return TOKEN;
}

const MOCK_RESULTS = [
  { org_name: '滑县', period: '2026-08', achieve_rate: 115, raw_commission: 9250, final_commission: 9250, adjust_flag: 'NORMAL', rule_version: 'v1' },
  { org_name: '汤阴', period: '2026-08', achieve_rate: 41.67, raw_commission: 0, final_commission: 0, adjust_flag: 'VETO', rule_version: 'v1' },
  { org_name: '林州', period: '2026-08', achieve_rate: 144.44, raw_commission: 13000, final_commission: 13000, adjust_flag: 'NORMAL', rule_version: 'v1' }
];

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
        if (res.statusCode === 200 && d.code === 0) resolve(d);
        else reject(new Error(d.message || ('请求失败 ' + res.statusCode)));
      },
      fail() {
        // 离线降级：保证四端演示不中断
        resolve({ code: 0, message: 'offline-mock', data: path.indexOf('results') >= 0 ? MOCK_RESULTS : [] });
      }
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

export function fetchResults(period) {
  return request('/api/data/results' + (period ? '?period=' + encodeURIComponent(period) : ''));
}

export function fetchRules() { return request('/api/admin/rules'); }
export function fetchLogs() { return request('/api/admin/logs'); }
export function recalculate(period) { return request('/api/data/recalculate', 'POST', { period }); }
