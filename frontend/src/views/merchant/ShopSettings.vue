<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { catalogApi, merchantApi } from '../../api'
import ImageUploader from '../../components/ImageUploader.vue'

const shop = ref(null)
const restaurants = ref([])
const loading = ref(false)
const saving = ref(false)
const formRef = ref(null)

const form = reactive({
  restaurantId: null,
  name: '',
  description: '',
  logo: '',
  phone: '',
  businessHours: '',
  autoSchedule: true,
  autoAccept: false,
  acceptTimeoutMinutes: 15
})

const rules = {
  restaurantId: [{ required: true, message: '请选择所属餐厅', trigger: 'change' }],
  name: [{ required: true, message: '请输入店铺名称', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  businessHours: [
    {
      pattern: /^$|^\d{1,2}:\d{2}\s*-\s*\d{1,2}:\d{2}$/,
      message: '格式应为 07:00-21:00',
      trigger: 'blur'
    }
  ]
}

async function load() {
  loading.value = true
  try {
    const [myShop, restaurantList] = await Promise.all([
      merchantApi.myShop(),
      catalogApi.restaurants()
    ])
    shop.value = myShop
    restaurants.value = restaurantList
    if (myShop) {
      Object.assign(form, {
        restaurantId: myShop.restaurantId,
        name: myShop.name,
        description: myShop.description || '',
        logo: myShop.logo || '',
        phone: myShop.phone || '',
        businessHours: myShop.businessHours || '',
        autoSchedule: myShop.autoSchedule !== false,
        autoAccept: myShop.autoAccept === true,
        acceptTimeoutMinutes: myShop.acceptTimeoutMinutes ?? 15
      })
    } else if (restaurantList.length > 0) {
      form.restaurantId = restaurantList[0].id
    }
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

async function save() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (form.autoSchedule && !form.businessHours.trim()) {
    ElMessage.warning('开启自动开关店前请先填写营业时间')
    return
  }
  // 后端同样会校验，这里先拦一次省一个来回
  if (form.acceptTimeoutMinutes !== 0 && form.acceptTimeoutMinutes < 5) {
    ElMessage.warning('接单超时至少 5 分钟，或填 0 表示不自动取消')
    return
  }
  saving.value = true
  try {
    if (shop.value) {
      shop.value = await merchantApi.updateShop({
        name: form.name.trim(),
        description: form.description || null,
        logo: form.logo || null,
        phone: form.phone || null,
        businessHours: form.businessHours || null,
        autoSchedule: form.autoSchedule,
        autoAccept: form.autoAccept,
        acceptTimeoutMinutes: form.acceptTimeoutMinutes
      })
      ElMessage.success('店铺资料已更新')
    } else {
      shop.value = await merchantApi.createShop({
        restaurantId: form.restaurantId,
        name: form.name.trim(),
        description: form.description || null,
        logo: form.logo || null,
        phone: form.phone || null,
        businessHours: form.businessHours || null,
        autoSchedule: form.autoSchedule
      })
      ElMessage.success('开店申请已提交，等待管理员审核')
    }
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">{{ shop ? '店铺设置' : '申请开店' }}</h1>
        <p class="page-subtitle">
          {{ shop ? '修改店铺基本信息，审核状态由管理员维护' : '提交后需管理员审核通过并上架' }}
        </p>
      </div>
    </div>

    <el-alert
      v-if="shop?.auditStatus === 'PENDING'"
      type="warning"
      :closable="false"
      class="status-alert"
      title="开店申请已提交，请耐心等待管理员审核"
    />
    <el-alert
      v-else-if="shop?.auditStatus === 'REJECTED'"
      type="error"
      :closable="false"
      class="status-alert"
      :title="`审核未通过：${shop.auditRemark || '未填写原因'}`"
    />

    <section class="card">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" class="shop-form">
        <el-form-item label="所属餐厅" prop="restaurantId">
          <el-select
            v-model="form.restaurantId"
            placeholder="选择餐厅"
            :disabled="Boolean(shop)"
            style="width: 100%"
          >
            <el-option
              v-for="r in restaurants"
              :key="r.id"
              :label="`${r.name}（${r.location}）`"
              :value="r.id"
            />
          </el-select>
          <div v-if="shop" class="field-hint">所属餐厅不可自行变更，如需调整请联系管理员</div>
        </el-form-item>

        <el-form-item label="店铺名称" prop="name">
          <el-input v-model="form.name" maxlength="50" placeholder="例如：川味小厨" />
        </el-form-item>

        <el-form-item label="店铺简介">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="255"
            placeholder="主打菜品、特色等（选填）"
          />
        </el-form-item>

        <el-form-item label="联系电话" prop="phone">
          <el-input v-model="form.phone" maxlength="11" placeholder="选填" />
        </el-form-item>

        <el-form-item label="营业时间" prop="businessHours">
          <el-input v-model="form.businessHours" maxlength="50" placeholder="例如：07:00-21:00" />
          <div class="field-hint">
            格式固定为「开始-结束」，支持跨零点（如 17:00-02:00）；填了别的写法自动开关店不会生效
          </div>
        </el-form-item>

        <el-form-item label="自动开关店">
          <el-switch v-model="form.autoSchedule" active-text="按营业时间" inactive-text="手动" />
          <div class="field-hint">
            开启后每分钟按营业时间自动切换营业状态，概览页的手动开关会被禁用；
            需要临时停业（例如备料）请先关掉这里再用概览页手动暂停。
          </div>
        </el-form-item>

        <el-form-item label="自动接单">
          <el-switch v-model="form.autoAccept" active-text="付款后自动接单" inactive-text="手动接单" />
          <div class="field-hint">
            开启后顾客付款成功的瞬间即自动接单并生成取餐码，不需要到订单页点一次。
            外卖/堂食混合、出餐节奏不稳的店铺建议保持手动。
          </div>
        </el-form-item>

        <el-form-item label="接单超时">
          <el-input-number
            v-model="form.acceptTimeoutMinutes"
            :min="0"
            :max="180"
            :step="5"
            controls-position="right"
            style="width: 160px"
          />
          <span class="unit">分钟</span>
          <div class="field-hint">
            付款后超过该时长仍未接单，系统自动取消订单并原路退款、回补库存。
            填 <strong>0</strong> 表示不自动取消（备餐特别慢的店可以关掉）。
            最短 5 分钟，因为低于这个时长商家连看一眼的机会都没有。
          </div>
        </el-form-item>

        <el-form-item label="店铺 Logo">
          <ImageUploader v-model="form.logo" :name="form.name" :size="88" />
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="saving" @click="save">
            {{ shop ? '保存修改' : '提交开店申请' }}
          </el-button>
        </el-form-item>
      </el-form>
    </section>
  </div>
</template>

<style scoped>
.card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 24px;
  max-width: 640px;
}

.status-alert {
  margin-bottom: 16px;
  max-width: 640px;
}

.field-hint {
  font-size: 12px;
  color: var(--color-muted);
  line-height: 1.6;
  margin-top: 4px;
}

.unit {
  margin-left: 8px;
  font-size: 13px;
  color: var(--color-muted);
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .card {
    padding: 16px 14px;
    border-radius: 12px;
    max-width: none;
  }

  .status-alert {
    margin-bottom: 12px;
  }

  /* 保存按钮拉满宽度，便于单手操作 */
  .card :deep(.el-button) {
    width: 100%;
    min-height: 40px;
  }
}
</style>
