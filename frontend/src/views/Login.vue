<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const formRef = ref(null)
const loading = ref(false)
const form = reactive({ username: '', password: '' })

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const account = await auth.login({ ...form })
    ElMessage.success(`欢迎回来，${account.nickname}`)
    const redirect = route.query.redirect
    await router.replace(typeof redirect === 'string' && redirect ? redirect : auth.homePath)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div class="auth-card">
      <div class="auth-brand">
        <span class="brand-mark">校</span>
        <div>
          <h1>校园订餐</h1>
          <p>食堂档口在线下单，下课即取</p>
        </div>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" size="large" placeholder="请输入用户名" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            size="large"
            show-password
            placeholder="请输入密码"
            autocomplete="current-password"
            @keyup.enter="submit"
          />
        </el-form-item>

        <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>

      <div class="auth-footer">
        还没有账号？<router-link to="/register" class="link">立即注册</router-link>
      </div>

      <el-alert type="info" :closable="false" class="demo-tip">
        <template #title>
          <span class="demo-title">演示账号（需开启 SEED_ENABLED=true）</span>
        </template>
        <div class="demo-list">
          <span>学生 student1 / student123</span>
          <span>教师 teacher1 / teacher123</span>
          <span>商家 merchant1 / merchant123</span>
          <span>管理员 admin / admin123</span>
        </div>
      </el-alert>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100%;
  display: grid;
  place-items: center;
  padding: 40px 16px;
  background: radial-gradient(circle at 15% 15%, #fdece3 0%, transparent 45%),
    radial-gradient(circle at 85% 80%, #eef4ea 0%, transparent 45%), var(--color-canvas);
}

.auth-card {
  width: 100%;
  max-width: 420px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 16px;
  padding: 32px;
}

.auth-brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 26px;
}

.brand-mark {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--color-brand);
  color: #fff;
  display: grid;
  place-items: center;
  font-size: 20px;
  font-weight: 600;
}

.auth-brand h1 {
  font-size: 19px;
  margin: 0;
  font-weight: 600;
}

.auth-brand p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--color-muted);
}

.submit {
  width: 100%;
  margin-top: 6px;
}

.auth-footer {
  margin-top: 18px;
  text-align: center;
  font-size: 13px;
  color: var(--color-muted);
}

.link {
  color: var(--color-brand);
  font-weight: 500;
}

.demo-tip {
  margin-top: 22px;
}

.demo-title {
  font-size: 12px;
  font-weight: 500;
}

.demo-list {
  display: grid;
  gap: 3px;
  font-size: 12px;
  color: var(--color-muted);
  font-variant-numeric: tabular-nums;
}
/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .auth-page {
    padding: 24px 14px;
  }

  .auth-card {
    padding: 22px 18px;
    border-radius: 14px;
  }

  .auth-brand {
    gap: 12px;
    margin-bottom: 20px;
  }

  .brand-mark {
    width: 40px;
    height: 40px;
    font-size: 18px;
    border-radius: 10px;
  }

  .auth-brand h1 {
    font-size: 17px;
  }

  /* 登录按钮给足点击高度 */
  .auth-card :deep(.el-button) {
    min-height: 42px;
  }

  .demo-tip {
    margin-top: 16px;
  }

  .demo-list {
    font-size: 11px;
  }
}
</style>
