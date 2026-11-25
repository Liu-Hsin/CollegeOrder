<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { adminApi } from '../../api'
import { ROLE_LABELS, ROLE_TAG_TYPES, TEACHER_STATUS_LABELS } from '../../utils/roles'

const activeTab = ref('accounts')

const accounts = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref(null)

// 过滤条件（全部账号 Tab）
const filters = reactive({
  keyword: '',
  role: '',
  status: '',
  teacherStatus: ''
})

// 服务端排序：sort 必须是后端白名单里的列名
const sortBy = ref('createdAt')
const sortOrder = ref('desc')

// 教师认证审核
const applications = ref([])
const appTotal = ref(0)
const appPage = ref(1)
const appStatus = ref('PENDING')
const appLoading = ref(false)
const reviewingId = ref(null)

const form = reactive({ username: '', password: '', nickname: '', phone: '' })

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '用户名长度需在 3-50 之间', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6-64 之间', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const data = await adminApi.accounts({
      page: page.value,
      size,
      keyword: filters.keyword || undefined,
      role: filters.role || undefined,
      status: filters.status || undefined,
      teacherStatus: filters.teacherStatus || undefined,
      sort: sortBy.value,
      order: sortOrder.value
    })
    accounts.value = data.items
    total.value = data.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

/** 过滤条件变化后回到第一页重新查 */
function applyFilters() {
  page.value = 1
  load()
}

function resetFilters() {
  filters.keyword = ''
  filters.role = ''
  filters.status = ''
  filters.teacherStatus = ''
  sortBy.value = 'createdAt'
  sortOrder.value = 'desc'
  applyFilters()
}

/** 表格列排序：交后端做，避免只排当前页 */
function handleSortChange({ prop, order }) {
  if (!order) {
    sortBy.value = 'createdAt'
    sortOrder.value = 'desc'
  } else {
    sortBy.value = prop
    sortOrder.value = order === 'ascending' ? 'asc' : 'desc'
  }
  page.value = 1
  load()
}

function openCreate() {
  Object.assign(form, { username: '', password: '', nickname: '', phone: '' })
  dialogVisible.value = true
}

async function save() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await adminApi.createMerchant({ ...form })
    ElMessage.success('商家账号已开通')
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    saving.value = false
  }
}

async function toggleStatus(account) {
  const target = account.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (account.role === 'ADMIN' && target === 'DISABLED') {
    ElMessage.warning('不允许禁用管理员账号')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定${target === 'DISABLED' ? '禁用' : '启用'}「${account.nickname}」吗？`,
      '账号状态',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await adminApi.changeAccountStatus(account.id, target)
    ElMessage.success('状态已更新')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

function changePage(next) {
  page.value = next
  load()
}

/** 载入教师认证申请列表 */
async function loadApplications() {
  appLoading.value = true
  try {
    const data = await adminApi.teacherApplications(appStatus.value, appPage.value, size)
    applications.value = data.items
    appTotal.value = data.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    appLoading.value = false
  }
}

/** 切换认证状态筛选 */
function changeAppStatus() {
  appPage.value = 1
  loadApplications()
}

/** 审核通过 */
async function approve(row) {
  try {
    await ElMessageBox.confirm(
      `确认通过「${row.realName || row.nickname}」的教师认证申请吗？通过后该账号立即获得教师权限。`,
      '教师认证审核',
      { confirmButtonText: '通过', cancelButtonText: '取消', type: 'success' }
    )
  } catch {
    return
  }
  reviewingId.value = row.id
  try {
    await adminApi.reviewTeacher(row.id, true, null)
    ElMessage.success('已通过认证，该账号已成为教师')
    await loadApplications()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    reviewingId.value = null
  }
}

/** 驳回：必须填原因，原因会展示给用户 */
async function reject(row) {
  let note = ''
  try {
    const result = await ElMessageBox.prompt('请填写驳回原因，用户会看到这段说明', '驳回教师认证', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：工号与人事系统不一致',
      inputValidator: (value) => (value && value.trim() ? true : '请填写驳回原因')
    })
    note = result.value
  } catch {
    return
  }
  reviewingId.value = row.id
  try {
    await adminApi.reviewTeacher(row.id, false, note)
    ElMessage.success('已驳回，用户可修改信息后重新申请')
    await loadApplications()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    reviewingId.value = null
  }
}

function changeAppPage(next) {
  appPage.value = next
  loadApplications()
}

onMounted(() => {
  load()
  loadApplications()
})
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">账号管理</h1>
        <p class="page-subtitle">共 {{ total }} 个账号</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">开通商家账号</el-button>
    </div>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="全部账号" name="accounts">
        <!-- 过滤条件 -->
        <div class="filter-bar">
          <el-input
            v-model="filters.keyword"
            class="filter-keyword"
            size="small"
            placeholder="用户名 / 昵称 / 手机号"
            clearable
            @keyup.enter="applyFilters"
            @clear="applyFilters"
          />
          <el-select v-model="filters.role" class="filter-select" size="small" placeholder="全部角色" clearable @change="applyFilters">
            <el-option label="学生" value="STUDENT" />
            <el-option label="教师" value="TEACHER" />
            <el-option label="商家" value="MERCHANT" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
          <el-select v-model="filters.status" class="filter-select" size="small" placeholder="全部状态" clearable @change="applyFilters">
            <el-option label="正常" value="ACTIVE" />
            <el-option label="已禁用" value="DISABLED" />
          </el-select>
          <el-select
            v-model="filters.teacherStatus"
            class="filter-select"
            size="small"
            placeholder="全部认证状态"
            clearable
            @change="applyFilters"
          >
            <el-option label="未申请" value="NONE" />
            <el-option label="审核中" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" />
          </el-select>
          <el-button size="small" @click="resetFilters">重置</el-button>
          <span class="filter-count muted">共 {{ total }} 个账号</span>
        </div>

        <div v-loading="loading">
          <el-table
            :data="accounts"
            border
            stripe
            :default-sort="{ prop: 'createdAt', order: 'descending' }"
            @sort-change="handleSortChange"
          >
            <el-table-column prop="id" label="ID" width="70" align="center" sortable="custom" />
            <el-table-column prop="username" label="用户名" min-width="120" sortable="custom" />
            <el-table-column prop="nickname" label="昵称" min-width="120" sortable="custom" />
            <el-table-column prop="phone" label="手机号" width="130" />
            <el-table-column prop="role" label="角色" width="100" align="center" sortable="custom">
              <template #default="{ row }">
                <el-tag :type="ROLE_TAG_TYPES[row.role] || 'info'" size="small" effect="light">
                  {{ ROLE_LABELS[row.role] || row.role }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="teacherStatus" label="教师认证" width="112" align="center" sortable="custom">
              <template #default="{ row }">
                <el-tag
                  v-if="row.teacherStatus && row.teacherStatus !== 'NONE'"
                  :type="row.teacherStatus === 'APPROVED' ? 'success' : row.teacherStatus === 'PENDING' ? 'warning' : 'danger'"
                  size="small"
                  effect="plain"
                >
                  {{ TEACHER_STATUS_LABELS[row.teacherStatus] || row.teacherStatus }}
                </el-tag>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100" align="center" sortable="custom">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small" effect="plain">
                  {{ row.status === 'ACTIVE' ? '正常' : '已禁用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createdAt" label="注册时间" width="160" sortable="custom">
              <template #default="{ row }">
                <span class="muted">{{ new Date(row.createdAt).toLocaleString('zh-CN') }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120" align="right" fixed="right">
              <template #default="{ row }">
                <el-button
                  size="small"
                  text
                  :type="row.status === 'ACTIVE' ? 'danger' : 'primary'"
                  :disabled="row.role === 'ADMIN'"
                  @click="toggleStatus(row)"
                >
                  {{ row.status === 'ACTIVE' ? '禁用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="total > size" class="pager">
            <el-pagination
              layout="prev, pager, next"
              :total="total"
              :page-size="size"
              :current-page="page"
              @current-change="changePage"
            />
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane name="teacher">
        <template #label>
          <span class="tab-label">
            教师认证审核
            <el-badge v-if="appTotal > 0" :value="appTotal" class="tab-badge" />
          </span>
        </template>

        <div v-loading="appLoading">
          <div class="filter-bar">
            <el-select v-model="appStatus" size="small" style="width: 150px" @change="changeAppStatus">
              <el-option label="待审核" value="PENDING" />
              <el-option label="已通过" value="APPROVED" />
              <el-option label="已驳回" value="REJECTED" />
              <el-option label="未申请" value="NONE" />
            </el-select>
            <span class="filter-count muted">共 {{ appTotal }} 条记录</span>
          </div>

          <el-table :data="applications" border stripe>
            <el-table-column prop="id" label="ID" width="70" align="center" />
            <el-table-column prop="username" label="用户名" min-width="120" />
            <el-table-column prop="nickname" label="昵称" min-width="110" />
            <el-table-column prop="realName" label="真实姓名" min-width="110" />
            <el-table-column prop="staffNo" label="工号" min-width="130" />
            <el-table-column prop="department" label="所属部门" min-width="140" show-overflow-tooltip />
            <el-table-column label="申请时间" width="150">
              <template #default="{ row }">
                <span class="muted">{{ new Date(row.createdAt).toLocaleString('zh-CN') }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150" align="right">
              <template #default="{ row }">
                <template v-if="row.teacherStatus === 'PENDING'">
                  <el-button
                    size="small"
                    text
                    type="primary"
                    :loading="reviewingId === row.id"
                    @click="approve(row)"
                  >
                    通过
                  </el-button>
                  <el-button
                    size="small"
                    text
                    type="danger"
                    :loading="reviewingId === row.id"
                    @click="reject(row)"
                  >
                    驳回
                  </el-button>
                </template>
                <span v-else class="muted">已处理</span>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="applications.length === 0 && !appLoading" class="empty-block">
            暂无待审核的教师认证申请
          </div>

          <div v-if="appTotal > size" class="pager">
            <el-pagination
              layout="prev, pager, next"
              :total="appTotal"
              :page-size="size"
              :current-page="appPage"
              @current-change="changeAppPage"
            />
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="dialogVisible" title="开通商家账号" width="min(460px, 92vw)" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" maxlength="50" placeholder="商家登录用" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password maxlength="64" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" maxlength="50" placeholder="例如：川味小厨·张老板" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="11" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">开通</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pager {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

/* 过滤栏：一行放不下就换行，控件宽度固定不跳动 */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.filter-keyword {
  width: 220px;
}

/* el-select 在 flex 容器里会被拉伸到整行，必须给固定宽度 */
.filter-select {
  width: 150px;
  flex: 0 0 auto;
}

.filter-count {
  font-size: 12px;
}

.tab-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.tab-badge :deep(.el-badge__content) {
  position: static;
  transform: none;
}

.empty-block {
  padding: 32px 0;
  text-align: center;
  font-size: 13px;
  color: var(--color-muted);
}
</style>
