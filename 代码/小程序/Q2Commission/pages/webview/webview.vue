<template>
  <view class="wrap">
    <web-view :src="url"></web-view>
  </view>
</template>

<script>
// APP 端通过内置网页端完成 Excel/CSV 导入（与 Web、桌面端共用同一套上传页面），
// 导入后返回首页点「刷新」即可看到真实入库数据。
export default {
  data() { return { url: '' }; },
  onLoad(options) {
    this.url = options && options.url ? decodeURIComponent(options.url) : '';
  }
};
</script>

<style scoped>
.wrap { width: 100%; height: 100%; }
</style>
