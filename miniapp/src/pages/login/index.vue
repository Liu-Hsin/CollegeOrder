<script setup>
import { reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

onShow(() => {
  // 已登录时直接回到点餐页
  if (auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/home/index' })
  }
})

async function submit() {
  if (!form.username.trim()) {
    uni.showToast({ title: '请输入用户名', icon: 'none' })
    return
  }
  if (!form.password) {
    uni.showToast({ title: '请输入密码', icon: 'none' })
    return
  }

  loading.value = true
  try {
    const account = await auth.login({ ...form })
    uni.showToast({ title: `欢迎回来，${account.nickname}`, icon: 'none' })
    setTimeout(() => {
      uni.reLaunch({ url: '/pages/home/index' })
    }, 600)
  } catch (error) {
    uni.showToast({ title: error.message, icon: 'none', duration: 2500 })
  } finally {
    loading.value = false
  }
}

function goRegister() {
  uni.navigateTo({ url: '/pages/register/index' })
}
</script>

<template>
  <view class="auth-page">
    <view class="auth-card">
      <view class="auth-brand">
        <text class="brand-mark">校</text>
        <view class="brand-text">
          <text class="brand-title">校园订餐</text>
          <text class="brand-sub">食堂档口在线下单，下课即取</text>
        </view>
      </view>

      <view class="field">
        <text class="field-label">用户名</text>
        <input
          v-model="form.username"
          class="field-input"
          type="text"
          placeholder="请输入用户名"
          placeholder-class="field-ph"
        />
      </view>

      <view class="field">
        <text class="field-label">密码</text>
        <input
          v-model="form.password"
          class="field-input"
          password
          placeholder="请输入密码"
          placeholder-class="field-ph"
          @confirm="submit"
        />
      </view>

      <button class="btn-primary submit" :loading="loading" :disabled="loading" @click="submit">
        {{ loading ? '登录中…' : '登录' }}
      </button>

      <view class="auth-footer">
        <text class="muted">还没有账号？</text>
        <text class="link" @click="goRegister">立即注册</text>
      </view>

      <view class="demo-tip">
        <text class="demo-title">演示账号</text>
        <text class="demo-line">学生 student1 / student123</text>
        <text class="demo-line">教师 teacher1 / teacher123</text>
      </view>
    </view>
  </view>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  padding: 60rpx 32rpx;
  background: #f5f6f8;
}

.auth-card {
  background: #ffffff;
  border-radius: 24rpx;
  padding: 48rpx 40rpx;
}

.auth-brand {
  display: flex;
  align-items: center;
  margin-bottom: 48rpx;
}

.brand-mark {
  width: 88rpx;
  height: 88rpx;
  line-height: 88rpx;
  text-align: center;
  border-radius: 20rpx;
  background: #2f6fed;
  color: #ffffff;
  font-size: 40rpx;
  font-weight: 500;
  margin-right: 24rpx;
}

.brand-text {
  display: flex;
  flex-direction: column;
}

.brand-title {
  font-size: 36rpx;
  font-weight: 500;
  color: #1f2329;
}

.brand-sub {
  font-size: 24rpx;
  color: #8a8f99;
  margin-top: 6rpx;
}

.field {
  margin-bottom: 32rpx;
}

.field-label {
  display: block;
  font-size: 26rpx;
  color: #4e5969;
  margin-bottom: 12rpx;
}

.field-input {
  height: 88rpx;
  background: #f5f6f8;
  border-radius: 12rpx;
  padding: 0 24rpx;
  font-size: 30rpx;
  color: #1f2329;
}

.field-ph {
  color: #b5b8bf;
  font-size: 28rpx;
}

.submit {
  margin-top: 8rpx;
  width: 100%;
}

.auth-footer {
  display: flex;
  align-items: center;
  justify-content: center;
  margin-top: 32rpx;
  font-size: 26rpx;
}

.link {
  color: #2f6fed;
  margin-left: 8rpx;
}

.demo-tip {
  margin-top: 48rpx;
  padding: 24rpx;
  background: #f0f6ff;
  border-radius: 12rpx;
  display: flex;
  flex-direction: column;
}

.demo-title {
  font-size: 24rpx;
  color: #2f6fed;
  font-weight: 500;
  margin-bottom: 8rpx;
}

.demo-line {
  font-size: 22rpx;
  color: #4e5969;
  line-height: 1.7;
}
</style>
