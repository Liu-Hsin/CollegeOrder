<script setup>
import { onLaunch } from '@dcloudio/uni-app'
import { setUnauthorizedHandler } from './api/request'
import { useAuthStore } from './stores/auth'

onLaunch(async () => {
  const auth = useAuthStore()

  // 多个请求同时 401 时会各触发一次，这里做去重，避免连发 reLaunch
  let redirecting = false

  // 刷新令牌也失效时统一清会话回登录页，页面里不再各写一遍，也不会停在原地只弹个 toast
  setUnauthorizedHandler(() => {
    if (redirecting) return
    redirecting = true
    auth.clearSession()
    uni.reLaunch({
      url: '/pages/login/index',
      complete: () => {
        redirecting = false
      }
    })
  })

  // 冷启动时用本地存储的刷新令牌换一个新的访问令牌，实现静默登录。
  // 注意：onLaunch 是 async，uni 不会等它返回；页面守卫必须自己 await ensureSession()
  // （见 utils/session.js），否则会抢在续期完成之前把已登录用户判成未登录。
  await auth.bootstrap()
})
</script>

<style>
/* 全局样式：小程序端 rpx 单位，750rpx = 屏幕宽度 */
page {
  background-color: #f5f6f8;
  font-size: 28rpx;
  color: #1f2329;
  font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Helvetica Neue', Arial, sans-serif;
}

.card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 32rpx;
  margin: 24rpx;
}

.muted {
  color: #8a8f99;
  font-size: 24rpx;
}

.price {
  color: #d9480f;
  font-weight: 500;
}

.btn-primary {
  background: #2f6fed;
  color: #ffffff;
  border-radius: 44rpx;
  font-size: 30rpx;
  line-height: 88rpx;
  text-align: center;
  border: none;
}

.btn-primary::after {
  border: none;
}

.btn-plain {
  background: #ffffff;
  color: #2f6fed;
  border: 1rpx solid #2f6fed;
  border-radius: 44rpx;
  font-size: 30rpx;
  line-height: 86rpx;
  text-align: center;
}

.btn-plain::after {
  border: none;
}

.btn-disabled {
  opacity: 0.5;
}
</style>
