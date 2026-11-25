<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '../../api'

const shops = ref([])
const restaurants = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const auditFilter = ref('PENDING')

// 过滤条件
const keyword = ref('')
const restaurantId = ref(null)

// 服务端排序
const sortBy = ref('createdAt')
const sortOrder = ref('desc')

// 编辑弹窗
const editVisible = ref(false)
const editSaving = ref(false)
const editFormRef = ref(null)
const editForm = reactive({ id: null, restaurantId: null, name: '', description: '' })

const filters = [
  { value: '', label: '全部' },
  { value: 'PENDING', label: '待审核' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' }
]

const auditTag = {
  PENDING: { type: 'warning', label: '待审核' },
  APPROVED: { type: 'success', label: '已通过' },
  REJECTED: { type: 'danger', label: '已驳回' }
}

const editRules = {
  restaurantId: [{ required: true, message: '请选择所属餐厅', trigger: 'change' }],
  name: [{ required: true, message: '请输入店铺名称', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const data = await adminApi.shops({
      page: page.value,
      size,
      keyword: keyword.value || undefined,
      auditStatus: auditFilter.value || undefined,
      restaurantId: restaurantId.value || undefined,
      sort: sortBy.value,
      order: sortOrder.value
    })
    shops.value = data.items
    total.value = data.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

async function loadRestaurants() {
  try {
    restaurants.value = await adminApi.restaurants()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

function changeFilter(value) {
  auditFilter.value = value
  page.value = 1
  load()
}

/** 关键词 / 餐厅筛选 */
function applyFilters() {
  page.value = 1
  load()
}

function resetFilters() {
  keyword.value = ''
  restaurantId.value = null
  auditFilter.value = 'PENDING'
  sortBy.value = 'createdAt'
  sortOrder.value = 'desc'
  page.value = 1
  load()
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

function changePage(next) {
  page.value = next
  load()
}

/** 打开编辑弹窗：改归属餐厅是主要用途 */
function openEdit(row) {
  Object.assign(editForm, {
    id: row.id,
    restaurantId: row.restaurantId,
    name: row.name,
    description: row.description || ''
  })
  editVisible.value = true
}

async function saveEdit() {
  const valid = await editFormRef.value?.validate().catch(() => false)
  if (!valid) return
  editSaving.value = true
  try {
    await adminApi.updateShop(editForm.id, {
      restaurantId: editForm.restaurantId,
      name: editForm.name,
      description: editForm.description || null
    })
    ElMessage.success('店铺资料已更新')
    editVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    editSaving.value = false
  }
}

async function audit(shop, approved) {
  let remark = ''
  if (!approved) {
    try {
      const result = await ElMessageBox.prompt('请填写驳回原因', '驳回申请', {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：资料不完整'
      })
      remark = result.value
    } catch {
      return
    }
  } else {
    try {
      await ElMessageBox.confirm(`通过「${shop.name}」的审核并上架？`, '审核通过', {
        confirmButtonText: '通过并上架',
        cancelButtonText: '取消'
      })
    } catch {
      return
    }
  }

  try {
    await adminApi.auditShop(shop.id, approved, remark)
    ElMessage.success(approved ? '已通过审核并上架' : '已驳回')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function toggleShelf(shop) {
  try {
    await adminApi.setShelf(shop.id, !shop.onShelf)
    ElMessage.success(shop.onShelf ? '已下架' : '已上架')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

onMounted(() => {
  load()
  loadRestaurants()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">店铺审核</h1>
        <p class="page-subtitle">审核通过并上架后，店铺才会出现在学生端点餐页</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div class="filter-bar">
      <el-radio-group v-model="auditFilter" @change="changeFilter">
        <el-radio-button v-for="f in filters" :key="f.value" :value="f.value">
          {{ f.label }}
        </el-radio-button>
      </el-radio-group>

      <el-input
        v-model="keyword"
        class="filter-keyword"
        size="small"
        placeholder="店铺名 / 简介 / 电话"
        clearable
        @keyup.enter="applyFilters"
        @clear="applyFilters"
      />

      <el-select
        v-model="restaurantId"
        class="filter-select"
        size="small"
        placeholder="全部餐厅"
        clearable
        filterable
        @change="applyFilters"
      >
        <el-option v-for="r in restaurants" :key="r.id" :label="r.name" :value="r.id" />
      </el-select>

      <el-button size="small" @click="resetFilters">重置</el-button>
      <span class="filter-count muted">共 {{ total }} 个店铺</span>
    </div>

    <div v-if="shops.length === 0 && !loading" class="empty-block">该状态下暂无店铺</div>

    <el-table
      v-else
      :data="shops"
      border
      stripe
      :default-sort="{ prop: 'createdAt', order: 'descending' }"
      @sort-change="handleSortChange"
    >
      <el-table-column prop="id" label="ID" width="70" align="center" sortable="custom" />
      <el-table-column prop="name" label="店铺" min-width="140" sortable="custom" />
      <el-table-column prop="restaurantId" label="所属餐厅" min-width="130" sortable="custom">
        <template #default="{ row }">
          {{ row.restaurantName || '未知餐厅' }}
        </template>
      </el-table-column>
      <el-table-column prop="businessHours" label="营业时间" width="130" />
      <el-table-column prop="auditStatus" label="审核" width="100" align="center" sortable="custom">
        <template #default="{ row }">
          <el-tag :type="auditTag[row.auditStatus]?.type" size="small" effect="light">
            {{ auditTag[row.auditStatus]?.label || row.auditStatus }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="onShelf" label="上架" width="90" align="center" sortable="custom">
        <template #default="{ row }">
          <el-tag :type="row.onShelf ? 'success' : 'info'" size="small" effect="plain">
            {{ row.onShelf ? '已上架' : '未上架' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="营业" width="90" align="center">
        <template #default="{ row }">
          {{ row.status === 'OPEN' ? '营业中' : '休息中' }}
        </template>
      </el-table-column>
      <el-table-column prop="auditRemark" label="审核备注" min-width="120" show-overflow-tooltip />
      <el-table-column prop="createdAt" label="创建时间" width="160" sortable="custom">
        <template #default="{ row }">
          <span class="muted">{{ new Date(row.createdAt).toLocaleString('zh-CN') }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="250" align="right" fixed="right">
        <template #default="{ row }">
          <el-button size="small" text @click="openEdit(row)">编辑</el-button>
          <template v-if="row.auditStatus === 'PENDING'">
            <el-button size="small" type="primary" @click="audit(row, true)">通过</el-button>
            <el-button size="small" @click="audit(row, false)">驳回</el-button>
          </template>
          <template v-else-if="row.auditStatus === 'APPROVED'">
            <el-button size="small" @click="toggleShelf(row)">
              {{ row.onShelf ? '下架' : '上架' }}
            </el-button>
          </template>
          <el-button v-else size="small" text @click="audit(row, true)">重新通过</el-button>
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

    <!-- 编辑店铺：改归属餐厅 / 名称 / 简介 -->
    <el-dialog
      v-model="editVisible"
      title="编辑店铺"
      width="min(460px, 92vw)"
      destroy-on-close
    >
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="80px">
        <el-form-item label="所属餐厅" prop="restaurantId">
          <el-select v-model="editForm.restaurantId" filterable placeholder="选择餐厅" style="width: 100%">
            <el-option v-for="r in restaurants" :key="r.id" :label="r.name" :value="r.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="店铺名称" prop="name">
          <el-input v-model="editForm.name" maxlength="50" />
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="editForm.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
        <p class="edit-tip muted">修改所属餐厅后，档口会立即归到新餐厅下；若目标餐厅处于停业状态，该档口将不可下单。</p>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}

/* el-select 在 flex 容器里会被拉伸到整行，必须给固定宽度 */
.filter-select {
  width: 170px;
  flex: 0 0 auto;
}

.filter-keyword {
  width: 200px;
}

.filter-count {
  font-size: 12px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 18px;
}

.edit-tip {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
}
</style>
