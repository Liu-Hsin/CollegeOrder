<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { userApi } from '../../api'

const addresses = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)

const form = reactive({
  contactName: '',
  contactPhone: '',
  area: '',
  building: '',
  room: '',
  defaultAddress: false
})

const rules = {
  contactName: [{ required: true, message: '请输入收件人', trigger: 'blur' }],
  contactPhone: [
    { required: true, message: '请输入联系电话', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  area: [{ required: true, message: '请输入校区或区域', trigger: 'blur' }],
  building: [{ required: true, message: '请输入宿舍楼', trigger: 'blur' }],
  room: [{ required: true, message: '请输入房间号', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    addresses.value = await userApi.addresses()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    contactName: '',
    contactPhone: '',
    area: '',
    building: '',
    room: '',
    defaultAddress: addresses.value.length === 0
  })
  dialogVisible.value = true
}

function openEdit(address) {
  editingId.value = address.id
  Object.assign(form, {
    contactName: address.contactName,
    contactPhone: address.contactPhone,
    area: address.area,
    building: address.building,
    room: address.room,
    defaultAddress: address.defaultAddress
  })
  dialogVisible.value = true
}

async function save() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    if (editingId.value) {
      await userApi.updateAddress(editingId.value, { ...form })
    } else {
      await userApi.createAddress({ ...form })
    }
    ElMessage.success('地址已保存')
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    saving.value = false
  }
}

async function remove(address) {
  try {
    await ElMessageBox.confirm(`确定删除「${address.fullAddress}」吗？`, '删除地址', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await userApi.deleteAddress(address.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function setDefault(address) {
  try {
    await userApi.setDefaultAddress(address.id)
    ElMessage.success('已设为默认地址')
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
        <h1 class="page-title">地址管理</h1>
        <p class="page-subtitle">最多可保存 20 条收货地址</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增地址</el-button>
    </div>

    <div v-if="addresses.length === 0 && !loading" class="empty-block">
      还没有收货地址，添加一条后就能配送到宿舍
    </div>

    <div v-else class="address-grid">
      <article v-for="addr in addresses" :key="addr.id" class="address-card">
        <div class="address-head">
          <strong>{{ addr.contactName }}</strong>
          <span class="muted">{{ addr.contactPhone }}</span>
          <el-tag v-if="addr.defaultAddress" size="small" type="success" effect="plain">默认</el-tag>
        </div>
        <p class="address-text">{{ addr.fullAddress }}</p>
        <div class="address-actions">
          <el-button size="small" text @click="openEdit(addr)">编辑</el-button>
          <el-button v-if="!addr.defaultAddress" size="small" text @click="setDefault(addr)">
            设为默认
          </el-button>
          <el-button size="small" text type="danger" @click="remove(addr)">删除</el-button>
        </div>
      </article>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑地址' : '新增地址'"
      width="min(480px, 92vw)"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="收件人" prop="contactName">
          <el-input v-model="form.contactName" maxlength="50" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="form.contactPhone" maxlength="11" />
        </el-form-item>
        <el-form-item label="校区/区域" prop="area">
          <el-input v-model="form.area" placeholder="例如：东校区" maxlength="50" />
        </el-form-item>
        <el-form-item label="宿舍楼" prop="building">
          <el-input v-model="form.building" placeholder="例如：紫荆公寓 6 号楼" maxlength="50" />
        </el-form-item>
        <el-form-item label="房间号" prop="room">
          <el-input v-model="form.room" placeholder="例如：412" maxlength="50" />
        </el-form-item>
        <el-form-item label="默认地址">
          <el-switch v-model="form.defaultAddress" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.address-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
}

.address-card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.address-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}

.address-text {
  margin: 0;
  font-size: 13px;
  color: #4a453f;
  line-height: 1.6;
  min-height: 42px;
}

.address-actions {
  display: flex;
  gap: 4px;
  padding-top: 10px;
  border-top: 1px dashed var(--color-line);
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .address-grid {
    grid-template-columns: 1fr;
    gap: 10px;
  }

  .address-card {
    padding: 14px;
    border-radius: 12px;
    gap: 8px;
  }

  .address-head {
    flex-wrap: wrap;
    font-size: 13px;
  }

  /* 卡片内地址文字无需为对齐预留高度 */
  .address-text {
    min-height: 0;
    font-size: 12px;
  }

  .address-actions {
    gap: 0;
    padding-top: 8px;
  }

  .address-actions :deep(.el-button) {
    min-height: 34px;
    padding: 0 12px;
  }
}
</style>
