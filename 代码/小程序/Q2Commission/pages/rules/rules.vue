<template>
  <view class="page">
    <view class="title">规则配置（{{ rules.length }} 个版本）</view>
    <view v-for="(r, i) in rules" :key="i" class="row">
      <view class="row-head"><text class="ver">{{ r.rule_version || r.version || ('版本' + (i + 1)) }}</text><text class="state">{{ r.enabled ? '启用' : '停用' }}</text></view>
      <view class="line">生效期间：{{ r.effective_from || '-' }} ~ {{ r.effective_to || '-' }}</view>
      <view class="line">阶梯：{{ r.ladders || r.description || '见后台配置' }}</view>
      <view class="line">封顶 / 保底 / 否决项：{{ r.cap_amount || '-' }} / {{ r.floor_amount || '-' }} / {{ r.veto_threshold || '-' }}</view>
    </view>
    <view v-if="!rules.length" class="empty">暂无规则数据（离线演示模式）</view>

    <view class="title" style="margin-top:30rpx">操作日志（{{ logs.length }} 条）</view>
    <view v-for="(l, i) in logs" :key="'l'+i" class="row">
      <view class="row-head"><text class="ver">{{ l.action || l.operation || '操作' }}</text><text class="state">{{ l.result || 'OK' }}</text></view>
      <view class="line">{{ l.username || l.operator || '-' }} · {{ l.detail || l.target || '' }}</view>
      <view class="line">{{ l.created_at || l.op_time || '' }}</view>
    </view>
  </view>
</template>

<script>
import { fetchRules, fetchLogs } from '../../common/api.js';

export default {
  data() { return { rules: [], logs: [] }; },
  onShow() {
    fetchRules().then(r => { this.rules = Array.isArray(r.data) ? r.data : []; }).catch(() => {});
    fetchLogs().then(r => { this.logs = Array.isArray(r.data) ? r.data : []; }).catch(() => {});
  }
};
</script>

<style scoped>
.page { min-height: 100vh; padding: 24rpx; background: #F5F3FA; }
.title { font-size: 30rpx; font-weight: 700; color: #1F2937; margin-bottom: 16rpx; }
.row { background: #fff; border-radius: 14rpx; padding: 20rpx; margin-bottom: 14rpx; }
.row-head { display: flex; justify-content: space-between; margin-bottom: 10rpx; }
.ver { font-size: 28rpx; font-weight: 700; color: #722ED1; }
.state { font-size: 22rpx; color: #237804; background: #E8F7EE; padding: 4rpx 12rpx; border-radius: 8rpx; }
.line { font-size: 24rpx; color: #555; padding: 4rpx 0; }
.empty { text-align: center; color: #999; font-size: 26rpx; padding: 40rpx 0; }
</style>
