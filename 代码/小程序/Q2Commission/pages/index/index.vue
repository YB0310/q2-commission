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
      <view class="line"><text>达成率</text><text>{{ r.achieve_rate }}%</text></view>
      <view class="line"><text>阶梯计提</text><text>{{ r.raw_commission }} 元</text></view>
      <view class="line"><text>最终计提</text><text class="final">{{ r.final_commission }} 元</text></view>
      <view class="line"><text>规则版本</text><text>{{ r.rule_version }}</text></view>
    </view>
    <view v-if="!rows.length" class="empty">暂无计提结果，请先在 Web 端导入数据并测算</view>

    <view class="actions">
      <button class="btn ghost" @tap="goRules">查看规则与日志</button>
      <button class="btn primary" @tap="doRecalc">按当前规则重算</button>
      <button class="btn ghost" @tap="goLogin">切换账号</button>
    </view>
    <view class="foot">四端同构：微信小程序 / H5 / Android / 桌面 exe</view>
  </view>
</template>

<script>
import { fetchResults, recalculate, getToken } from '../../common/api.js';

export default {
  data() {
    return {
      period: '2026-08', periods: ['2026-08', '2026-07', '2026-06'],
      rows: [], username: ''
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
  },
  methods: {
    flagText(f) { return f === 'VETO' ? '否决项' : (f === 'CAPPED' ? '封顶' : (f === 'FLOOR' ? '保底' : '正常')); },
    onPeriod(e) { this.period = this.periods[e.detail.value]; this.loadData(); },
    loadData() {
      fetchResults(this.period).then(res => { this.rows = Array.isArray(res.data) ? res.data : []; })
        .catch(e => uni.showToast({ title: e.message, icon: 'none' }));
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
.toolbar { display: flex; margin-top: 20rpx; gap: 16rpx; }
.pick { flex: 1; background: #fff; border-radius: 12rpx; padding: 16rpx 20rpx; font-size: 26rpx; }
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
