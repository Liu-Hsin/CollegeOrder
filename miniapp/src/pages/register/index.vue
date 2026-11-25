<script setup>
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const loading = ref(false)

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
  phone: '',
  role: 'STUDENT',
  realName: '',
  staffNo: '',
  department: ''
})

const isTeacher = computed(() => form.role === 'TEACHER')

onShow(() => {
  // 已登录时直接回到点餐页
  if (auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/home/index' })
  }
})

function toast(title) {
  uni.showToast({ title, icon: 'none', duration: 2200 })
}

function validate() {
  if (!/^[a-zA-Z0-9_]{3,50}$/.test(form.username)) {
    return '用户名需为 3-50 位字母、数字或下划线'
  }
  if (!form.password || form.password.length < 6 || form.password.length > 64) {
    return '密码长度需在 6-64 之间'
  }
  if (form.password !== form.confirmPassword) {
    return '两次输入的密码不一致'
  }
  if (!form.nickname.trim()) {
    return '请输入昵称'
  }
  if (form.phone && !/^1[3-9]\d{9}$/.test(form.phone)) {
    return '手机号格式不正确'
  }
  if (isTeacher.value) {
    if (!form.realName.trim()) return '请输入真实姓名'
    if (!form.staffNo.trim()) return '请输入工号'
    if (!form.department.trim()) return '请输入所属部门'
  }
  return null
}

async function submit() {
  const error = validate()
  if (error) {
    toast(error)
    return
  }

  loading.value = true
  try {
    await auth.register({
      username: form.username,
      password: form.password,
      nickname: form.nickname,
      phone: form.phone,
      role: form.role,
      realName: isTeacher.value ? form.realName : null,
      staffNo: isTeacher.value ? form.staffNo : null,
      department: isTeacher.value ? form.department : null
    })
    toast(
      isTeacher.value
        ? '注册成功，教师身份需管理员审核'
        : '注册成功，已自动登录'
    )
    setTimeout(() => {
      uni.reLaunch({ url: '/pages/home/index' })
    }, 900)
  } catch (e) {
    toast(e.message)
  } finally {
    loading.value = false
  }
}

function goLogin() {
  uni.navigateBack({
    fail: () => {
      uni.reLaunch({ url: '/pages/login/index' })
    }
  })
}
</script>

<template>
  <view class="auth-page">
    <view class="auth-card">
      <text class="title">注册账号</text>
      <text class="subtitle">学生与教师可自助注册，商家账号请联系管理员开通</text>

      <view class="field">
        <text class="field-label">身份</text>
        <view class="role-switch">
          <view
            class="role-item"
            :class="{ active: form.role === 'STUDENT' }"
            @click="form.role = 'STUDENT'"
          >
            学生
          </view>
          <view
            class="role-item"
            :class="{ active: form.role === 'TEACHER' }"
            @click="form.role = 'TEACHER'"
          >
            教师
          </view>
        </view>
      </view>

      <view v-if="isTeacher" class="teacher-tip">
        <text class="teacher-tip-title">教师身份需管理员审核</text>
        <text class="teacher-tip-desc">
          审核通过后才会开通教师折扣、预约取餐与教师专用餐厅；审核期间按学生权限使用。
        </text>
      </view>

      <view v-if="isTeacher" class="field">
        <text class="field-label">真实姓名</text>
        <input v-model="form.realName" class="field-input" maxlength="50" placeholder="与工号一致的真实姓名" placeholder-class="field-ph" />
      </view>

      <view v-if="isTeacher" class="field">
        <text class="field-label">工号</text>
        <input v-model="form.staffNo" class="field-input" maxlength="50" placeholder="例如：T20260123" placeholder-class="field-ph" />
      </view>

      <view v-if="isTeacher" class="field">
        <text class="field-label">所属部门</text>
        <input v-model="form.department" class="field-input" maxlength="100" placeholder="例如：计算机学院" placeholder-class="field-ph" />
      </view>

      <view class="field">
        <text class="field-label">用户名</text>
        <input v-model="form.username" class="field-input" maxlength="50" placeholder="字母、数字或下划线" placeholder-class="field-ph" />
      </view>

      <view class="field">
        <text class="field-label">昵称</text>
        <input v-model="form.nickname" class="field-input" maxlength="50" placeholder="显示在订单上的名字" placeholder-class="field-ph" />
      </view>

      <view class="field">
        <text class="field-label">手机号</text>
        <input v-model="form.phone" class="field-input" type="number" maxlength="11" placeholder="选填" placeholder-class="field-ph" />
      </view>

      <view class="field">
        <text class="field-label">密码</text>
        <input v-model="form.password" class="field-input" password maxlength="64" placeholder="至少 6 位" placeholder-class="field-ph" />
      </view>

      <view class="field">
        <text class="field-label">确认密码</text>
        <input v-model="form.confirmPassword" class="field-input" password maxlength="64" placeholder="再次输入密码" placeholder-class="field-ph" @confirm="submit" />
      </view>

      <button class="btn-primary submit" :loading="loading" :disabled="loading" @click="submit">
        {{ loading ? '注册中…' : '注册' }}
      </button>

      <view class="auth-footer">
        <text class="muted">已有账号？</text>
        <text class="link" @click="goLogin">去登录</text>
      </view>
    </view>
  </view>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  padding: 40rpx 32rpx;
  background: #f5f6f8;
}

.auth-card {
  background: #ffffff;
  border-radius: 24rpx;
  padding: 40rpx;
}

.title {
  display: block;
  font-size: 36rpx;
  font-weight: 500;
  color: #1f2329;
}

.subtitle {
  display: block;
  font-size: 24rpx;
  color: #8a8f99;
  margin: 12rpx 0 36rpx;
}

.field {
  margin-bottom: 28rpx;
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

.role-switch {
  display: flex;
  background: #f5f6f8;
  border-radius: 12rpx;
  padding: 6rpx;
}

.role-item {
  flex: 1;
  text-align: center;
  padding: 18rpx 0;
  border-radius: 10rpx;
  font-size: 28rpx;
  color: #4e5969;
}

.role-item.active {
  background: #ffffff;
  color: #2f6fed;
  font-weight: 500;
  box-shadow: 0 2rpx 8rpx rgba(31, 35, 41, 0.08);
}

.teacher-tip {
  background: #fff8ec;
  border-radius: 12rpx;
  padding: 20rpx 24rpx;
  margin-bottom: 28rpx;
}

.teacher-tip-title {
  display: block;
  font-size: 26rpx;
  color: #d97706;
  font-weight: 500;
  margin-bottom: 6rpx;
}

.teacher-tip-desc {
  font-size: 22rpx;
  color: #8a6d3b;
  line-height: 1.6;
}

.submit {
  margin-top: 8rpx;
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
</style>
