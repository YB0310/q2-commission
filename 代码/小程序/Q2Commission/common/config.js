// Q2 乡镇负责人计提测算 · 四端统一配置
// 手机/微信开发者工具真机演示时把 BASE_URL 改为电脑局域网 IP；断网演示把 USE_MOCK 改为 true
const LAN_IP = '10.92.249.1';

// #ifdef MP-WEIXIN
const DEFAULT_BASE = 'http://' + LAN_IP + ':8081';
// #endif
// #ifndef MP-WEIXIN
const DEFAULT_BASE = 'http://127.0.0.1:8081';
// #endif

export default {
  USE_MOCK: false,
  BASE_URL: DEFAULT_BASE,
  LAN_URL: 'http://' + LAN_IP + ':8081',
  APP_NAME: 'Q2 计提测算系统'
};
