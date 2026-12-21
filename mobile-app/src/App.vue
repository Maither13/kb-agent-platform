<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app'
onLaunch(() => {
  const token = uni.getStorageSync('kb_token')
  if (!token) {
    uni.reLaunch({ url: '/pages/login/login' })
  }
})
</script>
<style>
page {
  background-color: #f4f6f9;
  color: #0f172a;
  font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif;
}
.card {
  background: #ffffff;
  border-radius: 12px;
  padding: 14px;
  margin-bottom: 12px;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.04);
}
</style>
