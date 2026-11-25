<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { adminApi } from '../../api'
import ImageUploader from '../../components/ImageUploader.vue'

const restaurants = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const editingId = ref(null)
const formRef = ref(null)

const form = reactive({
  name: '',
  location: '',
  description: '',
  image: '',
  status: 'OPEN',
  sortOrder: 0,
  teacherOnly: false
})

const rules = {
  name: [{ required: true, message: '请输入餐厅名称', trigger: 'blur' }],
  location: [{ required: true, message: '请输入位置', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    restaurants.value = await adminApi.restaurants()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    name: '',
    location: '',
    description: '',
    image: '',
    status: 'OPEN',
    sortOrder: restaurants.value.length,
    teacherOnly: false
  })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    name: row.name,
    location: row.location,
    description: row.description || '',
    image: row.image || '',
    status: row.status,
    sortOrder: row.sortOrder,
    teacherOnly: Boolean(row.teacherOnly)
  })
  dialogVisible.value = true
}

async function save() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      location: form.location.trim(),
      description: form.description || null,
      image: form.image || null,
      status: form.status,
      sortOrder: form.sortOrder,
      teacherOnly: form.teacherOnly
    }
    if (editingId.value) {
      await adminApi.updateRestaurant(editingId.value, payload)
    } else {
      await adminApi.createRestaurant(payload)
    }
    ElMessage.success('餐厅已保存')
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除餐厅「${row.name}」吗？`, '删除餐厅', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await adminApi.deleteRestaurant(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">餐厅管理</h1>
        <p class="page-subtitle">共 {{ restaurants.length }} 个餐厅，餐厅是店铺的上级归属</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增餐厅</el-button>
    </div>

    <el-table :data="restaurants" border stripe>
      <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
      <el-table-column prop="name" label="餐厅名称" min-width="140" />
      <el-table-column prop="location" label="位置" min-width="180" />
      <el-table-column prop="description" label="简介" min-width="200" show-overflow-tooltip />
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 'OPEN' ? 'success' : 'info'" size="small" effect="light">
            {{ row.status === 'OPEN' ? '开放' : '关闭' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="教师专用" width="90" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.teacherOnly" type="warning" size="small" effect="plain">教师</el-tag>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="right">
        <template #default="{ row }">
          <el-button size="small" text @click="openEdit(row)">编辑</el-button>
          <el-button size="small" text type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑餐厅' : '新增餐厅'"
      width="min(520px, 92vw)"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="50" placeholder="例如：第一食堂" />
        </el-form-item>
        <el-form-item label="位置" prop="location">
          <el-input v-model="form.location" maxlength="100" placeholder="例如：东校区生活区 1 号楼" />
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
        <el-form-item label="图片">
          <ImageUploader v-model="form.image" :name="form.name" :size="88" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio-button value="OPEN">开放</el-radio-button>
            <el-radio-button value="CLOSED">关闭</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="教师专用">
          <el-switch v-model="form.teacherOnly" active-text="仅教师可见可下单" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="999" controls-position="right" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
