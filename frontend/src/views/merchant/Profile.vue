<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../../api'
import { useAuthStore } from '../../stores/auth'
import { ROLE_LABELS } from '../../utils/roles'

const auth = useAuthStore()
const router = useRouter()
const passwordRef = ref(null)
const saving = ref(false)

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const rules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6-64 之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

async function savePassword() {
  const valid = await passwordRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await userApi.changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword
    })
    // 服务端会吊销该账号的全部刷新令牌，本地会话也要同步清掉，
    // 否则界面还显示已登录，直到下次刷新才被踢，体验像是莫名掉线。
    ElMessage.success('密码已修改，请用新密码重新登录')
    auth.clearSession()
    router.replace('/login')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">账号安全</h1>
        <p class="page-subtitle">账号 {{ auth.account?.username }} · {{ ROLE_LABELS[auth.role] }}</p>
      </div>
    </div>

    <section class="card">
      <h2 class="section-title">修改密码</h2>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="tip"
        title="修改后需要重新登录"
        description="出于安全考虑，修改密码会吊销当前账号的全部登录会话。"
      />
      <el-form ref="passwordRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="form.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" show-password maxlength="64" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            show-password
            maxlength="64"
            @keyup.enter="savePassword"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" @click="savePassword">更新密码</el-button>
        </el-form-item>
      </el-form>
    </section>
  </div>
</template>

<style scoped>
.card {
  max-width: 560px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 20px;
}

.tip {
  margin-bottom: 18px;
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .card {
    padding: 16px 14px;
    border-radius: 12px;
  }

  .card :deep(.el-button) {
    min-height: 38px;
    padding: 0 20px;
  }
}
</style>
