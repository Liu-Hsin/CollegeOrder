<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../../api'
import { useAuthStore } from '../../stores/auth'
import { ROLE_LABELS, TEACHER_STATUS_LABELS, TEACHER_STATUS_TAG_TYPES } from '../../utils/roles'

const auth = useAuthStore()
const router = useRouter()
const profileRef = ref(null)
const passwordRef = ref(null)
const savingProfile = ref(false)
const savingPassword = ref(false)
const loading = ref(false)
const applyingTeacher = ref(false)
const refreshingIdentity = ref(false)

const profileForm = reactive({ nickname: '', phone: '', email: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const teacherForm = reactive({ realName: '', staffNo: '', department: '' })
const teacherFormRef = ref(null)

/** 认证状态：未申请 / 审核中 / 已通过 / 已驳回 */
const teacherStatus = ref('NONE')
const teacherNote = ref('')

const teacherStatusText = computed(() => TEACHER_STATUS_LABELS[teacherStatus.value] || teacherStatus.value)
const teacherStatusType = computed(() => TEACHER_STATUS_TAG_TYPES[teacherStatus.value] || 'info')
const isTeacher = computed(() => auth.role === 'TEACHER')
const canApplyTeacher = computed(() => !isTeacher.value && teacherStatus.value !== 'PENDING')
/** 审核已通过但当前令牌还是旧角色：提示用户点一下立即生效 */
const needsIdentityRefresh = computed(
  () => teacherStatus.value === 'APPROVED' && auth.role !== 'TEACHER'
)

const teacherRules = {
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  staffNo: [{ required: true, message: '请输入工号', trigger: 'blur' }],
  department: [{ required: true, message: '请输入所属部门', trigger: 'blur' }]
}

const profileRules = {
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

const passwordRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6-64 之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== passwordForm.newPassword) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

async function load() {
  loading.value = true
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
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

/** 刷新身份：审核通过后立即拿到教师角色 */
async function refreshIdentity() {
  refreshingIdentity.value = true
  try {
    await auth.refreshIdentity()
    await load()
    ElMessage.success('身份已更新，教师权益已开通')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    refreshingIdentity.value = false
  }
}

/** 提交 / 重新提交教师认证申请 */
async function applyTeacher() {
  const valid = await teacherFormRef.value?.validate().catch(() => false)
  if (!valid) return
  applyingTeacher.value = true
  try {
    const data = await userApi.applyTeacher({ ...teacherForm })
    teacherStatus.value = data.teacherStatus || 'PENDING'
    teacherNote.value = data.teacherReviewNote || ''
    await auth.reloadProfile()
    ElMessage.success('认证申请已提交，请等待管理员审核')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    applyingTeacher.value = false
  }
}

async function saveProfile() {
  const valid = await profileRef.value?.validate().catch(() => false)
  if (!valid) return
  savingProfile.value = true
  try {
    await userApi.updateProfile({ ...profileForm })
    await auth.reloadProfile()
    ElMessage.success('资料已更新')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    savingProfile.value = false
  }
}

async function savePassword() {
  const valid = await passwordRef.value?.validate().catch(() => false)
  if (!valid) return
  savingPassword.value = true
  try {
    await userApi.changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    // 服务端改完密码会吊销该账号全部刷新令牌，本地会话必须同步清掉：
    // 否则界面仍显示已登录，等到下次刷新令牌时才会被踢，体验上像是"莫名掉线"。
    ElMessage.success('密码已修改，请用新密码重新登录')
    auth.clearSession()
    router.replace('/login')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    savingPassword.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">个人信息</h1>
        <p class="page-subtitle">账号 {{ auth.account?.username }} · {{ ROLE_LABELS[auth.role] }}</p>
      </div>
    </div>

    <div class="profile-grid">
      <section class="card">
        <h2 class="section-title">基本资料</h2>
        <el-form ref="profileRef" :model="profileForm" :rules="profileRules" label-width="72px">
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="profileForm.nickname" maxlength="50" />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="profileForm.phone" placeholder="选填" />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <el-input v-model="profileForm.email" placeholder="选填" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存</el-button>
          </el-form-item>
        </el-form>
      </section>

      <section class="card">
        <h2 class="section-title">
          教师认证
          <el-tag :type="teacherStatusType" size="small" effect="light" class="status-tag">
            {{ teacherStatusText }}
          </el-tag>
        </h2>

        <p v-if="isTeacher" class="review-hint">
          已通过教师认证，可享受教师折扣、预约取餐与教师专用餐厅。
        </p>
        <el-alert
          v-else-if="needsIdentityRefresh"
          type="success"
          :closable="false"
          show-icon
          class="review-hint"
          title="教师认证已通过"
          description="点击下方按钮刷新身份即可开通教师折扣、预约取餐与教师专用餐厅。"
        >
          <el-button type="primary" size="small" :loading="refreshingIdentity" @click="refreshIdentity">
            立即生效
          </el-button>
        </el-alert>
        <p v-else-if="teacherStatus === 'PENDING'" class="review-hint">
          认证申请已提交，管理员审核中。审核通过后重新登录即可使用教师权益。
        </p>
        <el-alert
          v-else-if="teacherStatus === 'REJECTED'"
          type="error"
          :closable="false"
          show-icon
          class="review-hint"
          title="认证被驳回"
          :description="teacherNote || '请修正材料后重新提交申请'"
        />

        <el-form
          v-if="canApplyTeacher"
          ref="teacherFormRef"
          :model="teacherForm"
          :rules="teacherRules"
          label-width="80px"
          class="teacher-form"
        >
          <el-form-item label="真实姓名" prop="realName">
            <el-input v-model="teacherForm.realName" maxlength="50" placeholder="与工号一致的真实姓名" />
          </el-form-item>
          <el-form-item label="工号" prop="staffNo">
            <el-input v-model="teacherForm.staffNo" maxlength="50" placeholder="例如：T20260123" />
          </el-form-item>
          <el-form-item label="所属部门" prop="department">
            <el-input v-model="teacherForm.department" maxlength="100" placeholder="例如：计算机学院" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="applyingTeacher" @click="applyTeacher">
              {{ teacherStatus === 'REJECTED' ? '重新提交申请' : '申请教师认证' }}
            </el-button>
          </el-form-item>
        </el-form>
      </section>

      <section class="card">
        <h2 class="section-title">修改密码</h2>        <el-form ref="passwordRef" :model="passwordForm" :rules="passwordRules" label-width="88px">
          <el-form-item label="原密码" prop="oldPassword">
            <el-input v-model="passwordForm.oldPassword" type="password" show-password />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="passwordForm.newPassword" type="password" show-password />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirmPassword">
            <el-input v-model="passwordForm.confirmPassword" type="password" show-password />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingPassword" @click="savePassword">
              更新密码
            </el-button>
          </el-form-item>
        </el-form>
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
  gap: 18px;
  align-items: start;
}

.card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 20px;
}

.status-tag {
  margin-left: 8px;
  vertical-align: 2px;
}

.review-hint {
  margin: 0 0 14px;
  font-size: 13px;
  color: var(--color-muted);
  line-height: 1.6;
}

.teacher-form {
  margin-top: 4px;
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .profile-grid {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .card {
    padding: 16px 14px;
    border-radius: 12px;
  }

  /* 保存按钮给足点击面积 */
  .card :deep(.el-button) {
    min-height: 38px;
    padding: 0 20px;
  }
}
</style>
