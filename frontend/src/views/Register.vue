<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { configApi } from '../api'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const formRef = ref(null)
const loading = ref(false)

// 注册开关由管理员控制。默认 true，取不到配置就照常展示表单——
// 后端 register 会做最终校验，前端这层只是减少无谓的填写。
const registrationEnabled = ref(true)
const registrationChecked = ref(false)

onMounted(async () => {
  try {
    const config = await configApi.appConfig()
    registrationEnabled.value = config.registrationEnabled !== false
  } catch {
    registrationEnabled.value = true
  } finally {
    registrationChecked.value = true
  }
})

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

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '用户名长度需在 3-50 之间', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6-64 之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.password) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  staffNo: [{ required: true, message: '请输入工号', trigger: 'blur' }],
  department: [{ required: true, message: '请输入所属部门', trigger: 'blur' }]
}

async function submit() {
  // 页面打开期间被管理员关掉了注册：拦在本地，省一次必然失败的请求
  if (!registrationEnabled.value) {
    ElMessage.warning('自助注册已关闭，请联系管理员开通账号')
    return
  }
  // 教师分支的三个认证字段只在选教师时校验
  const teacherRules = isTeacher.value
    ? { realName: rules.realName, staffNo: rules.staffNo, department: rules.department }
    : {}
  const valid = await formRef.value?.validate(teacherRules).catch(() => false)
  if (!valid) return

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
    ElMessage.success(
      isTeacher.value
        ? '注册成功，教师身份需管理员审核通过后生效'
        : '注册成功，已自动登录'
    )
    await router.replace(auth.homePath)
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
      <h1 class="title">注册账号</h1>
      <p class="subtitle">学生与教师可自助注册，商家账号请联系管理员开通</p>

      <!-- 管理员在「系统管理」里关掉注册后，这里直接告知，不用等填完再被拒 -->
      <el-alert
        v-if="registrationChecked && !registrationEnabled"
        type="warning"
        :closable="false"
        show-icon
        title="自助注册已关闭"
        description="当前不接受新账号注册，请联系管理员开通。已有账号可直接登录。"
      />

      <el-form
        v-if="registrationEnabled"
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
      >
        <el-form-item label="身份" prop="role">
          <el-radio-group v-model="form.role">
            <el-radio-button value="STUDENT">学生</el-radio-button>
            <el-radio-button value="TEACHER">教师</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <!-- 教师认证材料：管理员审核的依据 -->
        <template v-if="isTeacher">
          <el-alert
            type="warning"
            :closable="false"
            show-icon
            class="teacher-tip"
            title="教师身份需管理员审核"
            description="审核通过后才会开通教师折扣、预约取餐与教师专用餐厅；审核期间按学生权限使用。"
          />
          <el-form-item label="真实姓名" prop="realName">
            <el-input v-model="form.realName" maxlength="50" placeholder="与工号一致的真实姓名" />
          </el-form-item>
          <el-form-item label="工号" prop="staffNo">
            <el-input v-model="form.staffNo" maxlength="50" placeholder="例如：T20260123" />
          </el-form-item>
          <el-form-item label="所属部门" prop="department">
            <el-input v-model="form.department" maxlength="100" placeholder="例如：计算机学院" />
          </el-form-item>
        </template>

        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="字母、数字或下划线" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="显示在订单上的名字" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="选填" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            show-password
            placeholder="再次输入密码"
            @keyup.enter="submit"
          />
        </el-form-item>

        <el-button type="primary" class="submit" :loading="loading" @click="submit">注册</el-button>
      </el-form>

      <div class="auth-footer">
        已有账号？<router-link to="/login" class="link">去登录</router-link>
      </div>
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
  max-width: 460px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 16px;
  padding: 32px;
}

.title {
  font-size: 19px;
  margin: 0 0 6px;
  font-weight: 600;
}

.subtitle {
  margin: 0 0 22px;
  font-size: 13px;
  color: var(--color-muted);
}

.teacher-tip {
  margin-bottom: 16px;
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

  .auth-card :deep(.el-button) {
    min-height: 42px;
  }
}
</style>
