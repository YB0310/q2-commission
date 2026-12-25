<template>
  <view class="page">
    <view class="hero">
      <view class="hero-title">乡镇负责人计提测算</view>
      <view class="hero-sub">当前账号：{{ username || '未登录' }} · 期间 {{ period }}</view>
    </view>

    <view class="toolbar">
      <picker mode="selector" :range="periods" @change="onPeriod">
        <view class="pick">期间：{{ period }} ▾</view>
      </picker>
      <button class="btn ghost" @tap="loadData">刷新</button>
      <button class="btn ghost" @tap="toggleImport">{{ showImport ? '收起' : '导入' }}</button>
    </view>

    <view v-if="showImport" class="import-box">
      <view class="ipt-title">导入类型</view>
      <view class="seg">
        <view class="seg-item" :class="importType === 'TARGET' ? 'on' : ''" @tap="importType = 'TARGET'">目标（分公司）</view>
        <view class="seg-item" :class="importType === 'ACTUAL' ? 'on' : ''" @tap="importType = 'ACTUAL'">完成值（市公司）</view>
      </view>
      <!-- #ifdef H5 || MP-WEIXIN -->
      <button class="btn primary" @tap="chooseAndUpload">选择 Excel / CSV 并上传</button>
      <!-- #endif -->
      <!-- #ifdef APP-PLUS -->
      <button class="btn primary" @tap="openWebImport">打开网页端导入数据</button>
      <!-- #endif -->
      <view class="tip">上传后自动识别表头、校验入库并触发测算；期间 {{ period }}</view>
      <view v-if="lastBatch" class="tip ok">{{ lastBatch }}</view>
    </view>

    <view class="cards">
      <view class="card"><view class="num">{{ rows.length }}</view><view class="lbl">单位数</view></view>
      <view class="card"><view class="num">{{ totalCommission }}</view><view class="lbl">计提合计(元)</view></view>
      <view class="card"><view class="num warn">{{ vetoCount }}</view><view class="lbl">否决项</view></view>
    </view>

    <view v-for="(r, i) in rows" :key="i" class="row">
      <view class="row-head">
        <text class="org">{{ r.org_name }}</text>
        <text class="flag" :class="r.adjust_flag === 'VETO' ? 'veto' : 'normal'">{{ flagText(r.adjust_flag) }}</text>
      </view>
      <view class="line"><text>达成率</text><text>{{ rateText(r.achieve_rate) }}%</text></view>
      <view class="line"><text>阶梯计提</text><text>{{ r.raw_commission }} 元</text></view>
      <view class="line"><text>最终计提</text><text class="final">{{ r.final_commission }} 元</text></view>
      <view class="line"><text>规则版本</text><text>{{ r.rule_version }}</text></view>
    </view>
    <view v-if="!rows.length" class="empty">暂无计提结果：请先导入目标与完成值，或检查后端连接与期间</view>

    <view class="actions">
      <button class="btn ghost" @tap="goRules">查看规则与日志</button>
      <button class="btn primary" @tap="doRecalc">按当前规则重算</button>
      <button class="btn ghost" @tap="goLogin">切换账号</button>
    </view>
    <view class="foot">四端同构：微信小程序 / H5 / Android / 桌面 exe</view>
  </view>
</template>

<script>
import { fetchResults, fetchBatches, recalculate, uploadImport, getToken } from '../../common/api.js';
import config from '../../common/config.js';

export default {
  data() {
    return {
      period: '2026-08', periods: ['2026-08', '2026-07', '2026-06'],
      rows: [], username: '', showImport: false, importType: 'TARGET',
      lastBatch: '', uploading: false
    };
  },
  computed: {
    totalCommission() { return this.rows.reduce((s, r) => s + Number(r.final_commission || 0), 0); },
    vetoCount() { return this.rows.filter(r => r.adjust_flag === 'VETO').length; }
  },
  onShow() {
    this.username = uni.getStorageSync('q2_username') || '';
    if (!getToken() && !uni.getStorageSync('q2_token')) {
      uni.redirectTo({ url: '/pages/login/login' });
      return;
    }
    this.loadData();
    this.loadBatches();
  },
  methods: {
    // 后端 achieve_rate 是小数（1.15 = 115%），统一口径
    rateText(v) { return (Number(v || 0) * 100).toFixed(1); },
    flagText(f) { return f === 'VETO' ? '否决项' : (f === 'CAPPED' ? '封顶' : (f === 'FLOOR' ? '保底' : '正常')); },
    toggleImport() { this.showImport = !this.showImport; },
    onPeriod(e) { this.period = this.periods[e.detail.value]; this.loadData(); },
    loadData() {
      fetchResults(this.period).then(res => { this.rows = Array.isArray(res.data) ? res.data : []; })
        .catch(e => uni.showModal({ title: '数据获取失败', content: e.message, showCancel: false }));
    },
    loadBatches() {
      fetchBatches().then(res => {
        const rows = Array.isArray(res.data) ? res.data : [];
        if (rows.length) {
          const b = rows[0];
          this.lastBatch = `最近批次 ${b.batch_no}：${b.import_type} 成功 ${b.success_count} 行 / 失败 ${b.fail_count} 行`;
        }
      }).catch(() => {});
    },
    chooseAndUpload() {
      // #ifdef H5
      uni.chooseFile({
        count: 1, extension: ['.xlsx', '.xls', '.csv'],
        success: res => {
          const f = res.tempFiles && res.tempFiles[0];
          if (f) this.doUpload(f.path || (res.tempFilePaths || [])[0]);
        },
        fail: () => uni.showToast({ title: '已取消选择', icon: 'none' })
      });
      // #endif
      // #ifdef MP-WEIXIN
      wx.chooseMessageFile({
        count: 1, type: 'file', extension: ['xlsx', 'xls', 'csv'],
        success: res => {
          const f = res.tempFiles && res.tempFiles[0];
          if (f) this.doUpload(f.path);
        },
        fail: () => uni.showToast({ title: '已取消选择', icon: 'none' })
      });
      // #endif
    },
    openWebImport() {
      uni.navigateTo({ url: '/pages/webview/webview?url=' + encodeURIComponent(config.BASE_URL) });
    },
    doUpload(filePath) {
      if (this.uploading || !filePath) return;
      this.uploading = true;
      uni.showLoading({ title: '上传并测算中' });
      uploadImport(filePath, this.importType, this.period).then(res => {
        uni.hideLoading();
        this.uploading = false;
        const d = res.data || {};
        this.lastBatch = `批次 ${d.batchNo || '-'}：成功 ${d.successCount} 行，失败 ${d.failCount} 行，重算 ${d.recalculated} 条`;
        uni.showModal({ title: '上传完成', content: res.message || this.lastBatch, showCancel: false });
        this.loadData();
        this.loadBatches();
      }).catch(e => {
        uni.hideLoading();
        this.uploading = false;
        uni.showModal({ title: '上传失败', content: e.message, showCancel: false });
      });
    },
    doRecalc() {
      recalculate(this.period).then(() => {
        uni.showToast({ title: '重算完成', icon: 'success' });
        this.loadData();
      }).catch(e => uni.showModal({ title: '重算失败', content: e.message, showCancel: false }));
    },
    goRules() { uni.navigateTo({ url: '/pages/rules/rules' }); },
    goLogin() { uni.navigateTo({ url: '/pages/login/login' }); }
  }
};
</script>

<style scoped>
.page { min-height: 100vh; padding: 24rpx; background: #F5F3FA; }
.hero { background: linear-gradient(120deg, #722ED1, #531DAB); border-radius: 20rpx; padding: 32rpx; color: #fff; }
.hero-title { font-size: 38rpx; font-weight: 700; }
.hero-sub { font-size: 24rpx; opacity: .85; margin-top: 10rpx; }
.toolbar { display: flex; margin-top: 20rpx; gap: 12rpx; }
.pick { flex: 1; background: #fff; border-radius: 12rpx; padding: 16rpx 20rpx; font-size: 26rpx; }
.import-box { background: #fff; border-radius: 14rpx; padding: 22rpx; margin-top: 20rpx; }
.ipt-title { font-size: 26rpx; color: #333; margin-bottom: 12rpx; }
.seg { display: flex; margin-bottom: 18rpx; }
.seg-item { flex: 1; text-align: center; font-size: 25rpx; padding: 14rpx 0; background: #F5F3FA; color: #666; }
.seg-item:first-child { border-radius: 10rpx 0 0 10rpx; }
.seg-item:last-child { border-radius: 0 10rpx 10rpx 0; }
.seg-item.on { background: #722ED1; color: #fff; }
.tip { font-size: 22rpx; color: #888; margin-top: 14rpx; line-height: 1.6; }
.tip.ok { color: #237804; }
.cards { display: flex; margin: 20rpx 0; }
.card { flex: 1; margin-right: 12rpx; background: #fff; border-radius: 14rpx; padding: 22rpx; }
.card .num { font-size: 38rpx; font-weight: 700; color: #722ED1; }
.card .num.warn { color: #CF1322; }
.card .lbl { font-size: 22rpx; color: #666; margin-top: 6rpx; }
.row { background: #fff; border-radius: 14rpx; padding: 22rpx; margin-bottom: 16rpx; }
.row-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14rpx; }
.org { font-size: 30rpx; font-weight: 700; color: #1F2937; }
.flag { font-size: 22rpx; padding: 6rpx 14rpx; border-radius: 8rpx; }
.flag.normal { background: #E8F7EE; color: #237804; }
.flag.veto { background: #FFF1E6; color: #CF1322; }
.line { display: flex; justify-content: space-between; font-size: 25rpx; color: #555; padding: 6rpx 0; }
.final { color: #722ED1; font-weight: 700; }
.actions { margin-top: 20rpx; }
.btn { font-size: 26rpx; border-radius: 12rpx; margin-bottom: 14rpx; }
.btn.primary { background: #722ED1; color: #fff; }
.btn.ghost { background: #fff; color: #722ED1; }
.empty { text-align: center; color: #999; font-size: 26rpx; padding: 50rpx 0; }
.foot { text-align: center; font-size: 22rpx; color: #999; padding: 20rpx 0; }
</style>
