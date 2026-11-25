<script setup>
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { userApi } from '../../api'
import { useAuthStore } from '../../stores/auth'
import { confirmAction } from '../../utils/dialog'
import { requireSession } from '../../utils/session'
import {
  ROLE_LABELS,
  TEACHER_STATUS_COLORS,
  TEACHER_STATUS_LABELS
} from '../../utils/roles'

const auth = useAuthStore()
const savingProfile = ref(false)
const savingPassword = ref(false)
const applyingTeacher = ref(false)
const refreshingIdentity = ref(false)

const profileForm = reactive({ nickname: '', phone: '', email: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const teacherForm = reactive({ realName: '', staffNo: '', department: '' })

const teacherStatus = ref('NONE')
const teacherNote = ref('')

const teacherStatusText = computed(
  () => TEACHER_STATUS_LABELS[teacherStatus.value] || teacherStatus.value
)
const teacherStatusColor = computed(
  () => TEACHER_STATUS_COLORS[teacherStatus.value] || '#8a8f99'
)
const isTeacher = computed(() => auth.role === 'TEACHER')
const canApplyTeacher = computed(() => !isTeacher.value && teacherStatus.value !== 'PENDING')
/** 审核已通过但当前令牌还是旧角色 */
const needsIdentityRefresh = computed(
  () => teacherStatus.value === 'APPROVED' && auth.role !== 'TEACHER'
)

function toast(title, icon = 'none') {
  uni.showToast({ title, icon, duration: 2200 })
}

async function load() {
  try {
    const data = await userApi.profile()
    profileForm.nickname = data.nickname || ''
    profileForm.phone = data.phone || ''
    profileForm.email = data.email || ''
    teacherStatus.value = data.teacherStatus || 'NONE'
    teacherNote.value = data.teacherReviewNote || ''
    teacherForm.realName = data.realName || ''
    teacherForm.staffNo = data.staffNo || ''
    teacherForm.department = data.department || ''
  } catch (error) {
    toast(error.message)
  }
}

async function refreshIdentity() {
  refreshingIdentity.value = true
  try {
    await auth.refreshIdentity()
    await load()
    toast('身份已更新，教师权益已开通', 'success')
  } catch (error) {
    toast(error.message)
  } finally {
    refreshingIdentity.value = false
  }
}

async function applyTeacher() {
  if (!teacherForm.realName.trim() || !teacherForm.staffNo.trim() || !teacherForm.department.trim()) {
    toast('请填写真实姓名、工号与所属部门')
    return
  }
  applyingTeacher.value = true
  try {
    const data = await userApi.applyTeacher({ ...teacherForm })
    teacherStatus.value = data.teacherStatus || 'PENDING'
    teacherNote.value = data.teacherReviewNote || ''
    await auth.reloadProfile()
    toast('认证申请已提交，请等待管理员审核', 'success')
  } catch (error) {
    toast(error.message)
  } finally {
    applyingTeacher.value = false
  }
}

async function saveProfile() {
  if (!profileForm.nickname.trim()) {
    toast('请输入昵称')
    return
  }
  if (profileForm.phone && !/^1[3-9]\d{9}$/.test(profileForm.phone)) {
    toast('手机号格式不正确')
    return
  }
  savingProfile.value = true
  try {
    await userApi.updateProfile({ ...profileForm })
    await auth.reloadProfile()
    toast('资料已更新', 'success')
  } catch (error) {
    toast(error.message)
  } finally {
    savingProfile.value = false
  }
}

async function savePassword() {
  if (!passwordForm.oldPassword) {
    toast('请输入原密码')
    return
  }
  if (passwordForm.newPassword.length < 6) {
    toast('新密码至少 6 位')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirmPassword) {
    toast('两次输入的新密码不一致')
    return
  }
  savingPassword.value = true
  try {
    await userApi.changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
    toast('密码已修改', 'success')
  } catch (error) {
    toast(error.message)
  } finally {
    savingPassword.value = false
  }
}

function goAddresses() {
  uni.navigateTo({ url: '/pages/addresses/index' })
}

async function logout() {
  const ok = await confirmAction({
    title: '退出登录',
    content: '确定要退出当前账号吗？',
    confirmText: '退出',
    cancelText: '取消'
  })
  if (!ok) return
  await auth.logout()
  uni.reLaunch({ url: '/pages/login/index' })
}

onShow(async () => {
  if (!(await requireSession())) return
  load()
})
</script>

<template>
  <view class="page">
    <view class="page-header">
      <text class="page-title">个人信息</text>
      <text class="page-subtitle">
        账号 {{ auth.account?.username }} · {{ ROLE_LABELS[auth.role] || '学生' }}
      </text>
    </view>

    <!-- 教师认证 -->
    <view class="card">
      <view class="teacher-head">
        <text class="section-title">教师认证</text>
        <text class="teacher-status" :style="{ color: teacherStatusColor }">
          {{ teacherStatusText }}
        </text>
      </view>

      <text v-if="isTeacher" class="review-hint">
        已通过教师认证，可享受教师折扣、预约取餐与教师专用餐厅。
      </text>
      <text v-else-if="teacherStatus === 'PENDING'" class="review-hint">
        认证申请已提交，管理员审核通过后自动开通教师权益。
      </text>
      <text v-else-if="teacherStatus === 'REJECTED'" class="review-hint danger">
        认证被驳回：{{ teacherNote || '请核对信息后重新提交' }}
      </text>
      <text v-else class="review-hint">
        提交工号与所属部门，管理员审核通过后即可开通教师权益。
      </text>

      <view v-if="needsIdentityRefresh" class="identity-tip">
        <text class="identity-text">审核已通过，点击下方按钮立即生效</text>
        <button class="mini-btn primary" :loading="refreshingIdentity" @click="refreshIdentity">
          立即生效
        </button>
      </view>

      <view v-if="canApplyTeacher" class="teacher-form">
        <view class="field">
          <text class="field-label">真实姓名</text>
          <input v-model="teacherForm.realName" class="field-input" maxlength="50" placeholder="与工号一致" placeholder-class="field-ph" />
        </view>
        <view class="field">
          <text class="field-label">工号</text>
          <input v-model="teacherForm.staffNo" class="field-input" maxlength="50" placeholder="例如：T20260123" placeholder-class="field-ph" />
        </view>
        <view class="field">
          <text class="field-label">所属部门</text>
          <input v-model="teacherForm.department" class="field-input" maxlength="100" placeholder="例如：计算机学院" placeholder-class="field-ph" />
        </view>
        <button class="btn-primary apply-btn" :loading="applyingTeacher" :disabled="applyingTeacher" @click="applyTeacher">
          {{ teacherStatus === 'REJECTED' ? '重新提交申请' : '提交认证申请' }}
        </button>
      </view>
    </view>

    <!-- 基本资料 -->
    <view class="card">
      <text class="section-title">基本资料</text>
      <view class="field">
        <text class="field-label">昵称</text>
        <input v-model="profileForm.nickname" class="field-input" maxlength="50" placeholder-class="field-ph" />
      </view>
      <view class="field">
        <text class="field-label">手机号</text>
        <input v-model="profileForm.phone" class="field-input" type="number" maxlength="11" placeholder="选填" placeholder-class="field-ph" />
      </view>
      <view class="field">
        <text class="field-label">邮箱</text>
        <input v-model="profileForm.email" class="field-input" maxlength="100" placeholder="选填" placeholder-class="field-ph" />
      </view>
      <button class="btn-primary save-btn" :loading="savingProfile" :disabled="savingProfile" @click="saveProfile">
        保存资料
      </button>
    </view>

    <!-- 地址管理入口 -->
    <view class="card link-card" @click="goAddresses">
      <text class="section-title">地址管理</text>
      <text class="link-arrow">›</text>
    </view>

    <!-- 修改密码 -->
    <view class="card">
      <text class="section-title">修改密码</text>
      <view class="field">
        <text class="field-label">原密码</text>
        <input v-model="passwordForm.oldPassword" class="field-input" password placeholder="请输入原密码" placeholder-class="field-ph" />
      </view>
      <view class="field">
        <text class="field-label">新密码</text>
        <input v-model="passwordForm.newPassword" class="field-input" password maxlength="64" placeholder="至少 6 位" placeholder-class="field-ph" />
      </view>
      <view class="field">
        <text class="field-label">确认新密码</text>
        <input v-model="passwordForm.confirmPassword" class="field-input" password maxlength="64" placeholder="再次输入新密码" placeholder-class="field-ph" />
      </view>
      <button class="btn-plain save-btn" :loading="savingPassword" :disabled="savingPassword" @click="savePassword">
        修改密码
      </button>
    </view>

    <view class="logout-wrap">
      <button class="btn-plain logout-btn" @click="logout">退出登录</button>
    </view>
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 60rpx;
}

.page-header {
  padding: 32rpx 32rpx 8rpx;
}

.page-title {
  display: block;
  font-size: 40rpx;
  font-weight: 500;
  color: #1f2329;
}

.page-subtitle {
  display: block;
  font-size: 24rpx;
  color: #8a8f99;
  margin-top: 8rpx;
}

.card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 32rpx;
  margin: 24rpx 32rpx;
}

.section-title {
  font-size: 30rpx;
  font-weight: 500;
  color: #1f2329;
}

.teacher-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 16rpx;
}

.teacher-status {
  font-size: 26rpx;
  font-weight: 500;
}

.review-hint {
  display: block;
  font-size: 24rpx;
  color: #8a8f99;
  line-height: 1.6;
}

.review-hint.danger {
  color: #d9480f;
}

.identity-tip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 20rpx;
  padding: 20rpx;
  background: #eef4ff;
  border-radius: 12rpx;
}

.identity-text {
  font-size: 24rpx;
  color: #2f6fed;
  flex: 1;
}

.teacher-form {
  margin-top: 24rpx;
}

.field {
  margin-bottom: 24rpx;
}

.field-label {
  display: block;
  font-size: 26rpx;
  color: #4e5969;
  margin-bottom: 10rpx;
}

.field-input {
  height: 84rpx;
  background: #f5f6f8;
  border-radius: 12rpx;
  padding: 0 24rpx;
  font-size: 28rpx;
  color: #1f2329;
}

.field-ph {
  color: #b5b8bf;
  font-size: 28rpx;
}

.apply-btn,
.save-btn {
  margin-top: 8rpx;
  line-height: 84rpx;
  font-size: 28rpx;
}

.mini-btn {
  padding: 0 28rpx;
  height: 60rpx;
  line-height: 58rpx;
  font-size: 24rpx;
  border-radius: 30rpx;
  border: 1rpx solid #dcdfe6;
  background: #ffffff;
  color: #4e5969;
}

.mini-btn::after {
  border: none;
}

.mini-btn.primary {
  background: #2f6fed;
  border-color: #2f6fed;
  color: #ffffff;
}

.link-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.link-arrow {
  font-size: 40rpx;
  color: #c9cdd4;
}

.logout-wrap {
  padding: 16rpx 32rpx 40rpx;
}

.logout-btn {
  width: 100%;
  line-height: 84rpx;
  font-size: 28rpx;
  color: #d9480f;
  border-color: #f0c4bb;
}
</style>
