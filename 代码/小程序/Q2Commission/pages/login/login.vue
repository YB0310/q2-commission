<template>
  <view class="page">
    <view class="hero">乡镇负责人计提测算 · 登录</view>
    <view class="box">
      <input class="ipt" v-model="username" placeholder="用户名（branch1 / city / admin）" />
      <input class="ipt" v-model="password" password placeholder="密码" />
      <button class="btn primary" @tap="doLogin">登录</button>
      <view class="tip">演示账号（密码均为 123456）：</view>
      <view class="accounts">
        <text class="acc" @tap="fill('branch1')">branch1 分公司</text>
        <text class="acc" @tap="fill('city')">city 市公司管理员</text>
        <text class="acc" @tap="fill('admin')">admin 系统管理员</text>
      </view>
    </view>
  </view>
</template>

<script>
import { login } from '../../common/api.js';

export default {
  data() { return { username: 'city', password: '123456' }; },
  methods: {
    fill(u) { this.username = u; this.password = '123456'; },
    doLogin() {
      login(this.username, this.password).then(res => {
        uni.setStorageSync('q2_token', res.data.token);
        uni.setStorageSync('q2_username', this.username);
        uni.showToast({ title: '登录成功', icon: 'success' });
        setTimeout(() => uni.reLaunch({ url: '/pages/index/index' }), 400);
      }).catch(e => uni.showModal({ title: '登录失败', content: e.message, showCancel: false }));
    }
  }
};
</script>

<style scoped>
.page { min-height: 100vh; padding: 24rpx; background: #F5F3FA; }
.hero { background: #722ED1; color: #fff; border-radius: 18rpx; padding: 32rpx; font-size: 36rpx; font-weight: 700; }
.box { background: #fff; border-radius: 16rpx; padding: 28rpx; margin-top: 24rpx; }
.ipt { background: #F5F3FA; border-radius: 10rpx; padding: 16rpx 20rpx; font-size: 26rpx; margin-bottom: 18rpx; }
.btn { font-size: 28rpx; border-radius: 12rpx; }
.btn.primary { background: #722ED1; color: #fff; }
.tip { font-size: 24rpx; color: #666; margin-top: 24rpx; }
.accounts { display: flex; flex-wrap: wrap; margin-top: 12rpx; }
.acc { background: #F0E6FF; color: #531DAB; font-size: 22rpx; padding: 10rpx 16rpx; border-radius: 8rpx; margin: 0 12rpx 12rpx 0; }
</style>
