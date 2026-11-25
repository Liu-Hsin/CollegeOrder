<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi } from '../../api'

const loading = ref(false)
// 每个开关独立的保存态，避免一个在保存时另一个也被禁用
const saving = ref({ registrationEnabled: false, loginGuardEnabled: false })

const settings = ref({
  registrationEnabled: true,
  loginGuardEnabled: true,
  loginMaxAttempts: 5,
  loginLockMinutes: 10
})

async function load() {
  loading.value = true
  try {
    const data = await adminApi.settings()
    settings.value = { ...settings.value, ...data }
  } catch (e) {
    ElMessage.error(e.message || '加载系统设置失败')
  } finally {
    loading.value = false
  }
}

/**
 * 开关改动即刻提交，不设「保存」按钮——两个开关各自独立，
 * 多一步确认只会让人以为没生效。失败时把界面回滚到改动前的状态。
 */
async function toggle(key, value) {
  const previous = settings.value[key]
  settings.value[key] = value
  saving.value[key] = true
  try {
    const data = await adminApi.updateSettings({ [key]: value })
    settings.value = { ...settings.value, ...data }
    ElMessage.success(value ? '已开启' : '已关闭')
  } catch (e) {
    settings.value[key] = previous
    ElMessage.error(e.message || '保存失败，已还原')
  } finally {
    saving.value[key] = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">系统管理</h1>
        <p class="page-subtitle">这里的开关保存后立即生效，不需要重启服务</p>
      </div>
      <el-button :icon="'Refresh'" @click="load">刷新</el-button>
    </div>

    <el-card shadow="never" class="setting-card">
      <div class="setting-row">
        <div class="setting-text">
          <h3 class="setting-title">开放自助注册</h3>
          <p class="setting-desc">
            开启后任何人都能在注册页创建学生或教师账号（教师需管理员审核才享有教师权益）。
            关闭后注册接口直接拒绝，新账号只能由管理员在「账号管理」里创建。
          </p>
          <p class="setting-hint" :class="{ 'hint-warn': settings.registrationEnabled }">
            {{ settings.registrationEnabled ? '当前状态：开放，公网可自助注册' : '当前状态：已关闭，仅管理员可开户' }}
          </p>
        </div>
        <el-switch
          :model-value="settings.registrationEnabled"
          :loading="saving.registrationEnabled"
          active-text="开放"
          inactive-text="关闭"
          inline-prompt
          @change="(v) => toggle('registrationEnabled', v)"
        />
      </div>
    </el-card>

    <el-card shadow="never" class="setting-card">
      <div class="setting-row">
        <div class="setting-text">
          <h3 class="setting-title">登录失败限流</h3>
          <p class="setting-desc">
            同一用户名连续 {{ settings.loginMaxAttempts }} 次密码错误后锁定
            {{ settings.loginLockMinutes }} 分钟，期间返回 429。用于阻挡在线撞库。
          </p>
          <p class="setting-hint" :class="{ 'hint-warn': !settings.loginGuardEnabled }">
            {{ settings.loginGuardEnabled ? '当前状态：已开启' : '当前状态：已关闭，密码可被无限次尝试' }}
          </p>
        </div>
        <el-switch
          :model-value="settings.loginGuardEnabled"
          :loading="saving.loginGuardEnabled"
          active-text="开启"
          inactive-text="关闭"
          inline-prompt
          @change="(v) => toggle('loginGuardEnabled', v)"
        />
      </div>
    </el-card>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="两点说明"
    >
      <p class="alert-line">1. 限流计数保存在服务进程内存中，重启服务或换节点都会清零，多节点部署时需要网关层统一限流。</p>
      <p class="alert-line">2. 关闭限流只是关掉「按用户名锁定」这一层，接口本身没有频率限制，建议仅在排查误锁时临时关闭。</p>
    </el-alert>
  </div>
</template>

<style scoped>
.setting-card {
  margin-bottom: 16px;
}

.setting-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
}

.setting-text {
  flex: 1;
  min-width: 0;
}

.setting-title {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.setting-desc {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
}

.setting-hint {
  margin: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.hint-warn {
  color: var(--el-color-warning);
}

.alert-line {
  margin: 2px 0;
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 767px) {
  .setting-row {
    flex-direction: column;
    gap: 12px;
  }
}
</style>
