<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { orderApi, userApi, configApi } from '../../api'
import { useAuthStore } from '../../stores/auth'
import { useCartStore } from '../../stores/cart'

const router = useRouter()
const cart = useCartStore()
const auth = useAuthStore()

const addresses = ref([])
const orderType = ref('PICKUP')
const addressId = ref(null)
const remark = ref('')
const submitting = ref(false)
const loadingAddresses = ref(false)
const expectedPickupAt = ref(null) // 教师预约取餐时间，null = 尽快出餐

/**
 * 教师折扣率以 /api/public/app-config 下发的值为准（后端 app.order-policy.teacher-discount-rate）。
 * 这里的 0.95 只是接口未返回时的兜底，避免首屏先按学生价显示再跳变。
 * 结算页展示的是「预估」，最终金额仍由服务端计算。
 */
const FALLBACK_DISCOUNT_RATE = 0.95
const discountRate = ref(FALLBACK_DISCOUNT_RATE)

const isTeacher = computed(() => auth.role === 'TEACHER')
const estimatedDiscount = computed(() => {
  if (!isTeacher.value) return 0
  return Math.round(cart.total * (1 - discountRate.value) * 100) / 100
})
const estimatedPayable = computed(() =>
  Math.max(cart.total - estimatedDiscount.value, 0))

/** 预约取餐候选：从下一个整 10 分钟到最多 2 小时后，供教师选择。 */
const pickupSlots = computed(() => {
  const slots = []
  const now = new Date()
  const start = new Date(now)
  // 至少提前 10 分钟起步（后端最小 5 分钟，留出提交耗时）
  start.setMinutes(Math.ceil((now.getMinutes() + 10) / 10) * 10, 0, 0)
  for (let i = 0; i < 12; i++) {
    const t = new Date(start.getTime() + i * 10 * 60 * 1000)
    const iso = formatLocalIso(t)
    const label = `${String(t.getHours()).padStart(2, '0')}:${String(t.getMinutes()).padStart(2, '0')}`
    slots.push({ value: iso, label })
  }
  return slots
})

function formatLocalIso(date) {
  const p = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${p(date.getMonth() + 1)}-${p(date.getDate())}T${p(date.getHours())}:${p(date.getMinutes())}:00`
}

const canSubmit = computed(() => {
  if (cart.isEmpty) return false
  if (orderType.value === 'DELIVERY' && !addressId.value) return false
  return true
})

async function loadAddresses() {
  loadingAddresses.value = true
  try {
    addresses.value = await userApi.addresses()
    const preferred = addresses.value.find((a) => a.defaultAddress) || addresses.value[0]
    if (preferred) addressId.value = preferred.id
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loadingAddresses.value = false
  }
}

/** 折扣率来自后端配置；取不到就沿用兜底值，不阻塞下单 */
async function loadAppConfig() {
  try {
    const config = await configApi.appConfig()
    const rate = Number(config?.teacherDiscountRate)
    if (rate > 0 && rate <= 1) {
      discountRate.value = rate
    }
  } catch {
    // 配置接口失败不影响提交订单，服务端仍会按真实配置计算
  }
}

async function submit() {
  if (!canSubmit.value) {
    ElMessage.warning(orderType.value === 'DELIVERY' ? '请选择收货地址' : '购物车是空的')
    return
  }
  submitting.value = true
  try {
    const order = await orderApi.create({
      shopId: cart.shopId,
      items: cart.items.map((i) => ({ dishId: i.dishId, quantity: i.quantity })),
      orderType: orderType.value,
      addressId: orderType.value === 'DELIVERY' ? addressId.value : null,
      remark: remark.value || null,
      expectedPickupAt: isTeacher.value ? expectedPickupAt.value : null
    })
    cart.clear()
    ElMessage.success('订单已创建，请完成支付')
    router.replace(`/orders/${order.id}`)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (cart.isEmpty) {
    ElMessage.warning('购物车是空的，先去选餐吧')
    router.replace('/')
    return
  }
  await Promise.all([loadAddresses(), loadAppConfig()])
})
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">确认订单</h1>
        <p class="page-subtitle">{{ cart.shopName }} · 共 {{ cart.count }} 件</p>
      </div>
    </div>

    <div class="checkout-grid">
      <div class="checkout-main">
        <section class="card">
          <h2 class="section-title">取餐方式</h2>
          <el-radio-group v-model="orderType">
            <el-radio-button value="PICKUP">到店自提</el-radio-button>
            <el-radio-button value="DELIVERY">配送至宿舍</el-radio-button>
          </el-radio-group>

          <div v-if="orderType === 'DELIVERY'" class="address-block" v-loading="loadingAddresses">
            <div v-if="addresses.length === 0" class="address-empty">
              还没有收货地址，
              <router-link to="/addresses" class="link">去添加</router-link>
            </div>
            <el-radio-group v-else v-model="addressId" class="address-list">
              <el-radio v-for="addr in addresses" :key="addr.id" :value="addr.id" class="address-item">
                <div class="address-line">
                  <strong>{{ addr.contactName }}</strong>
                  <span class="muted">{{ addr.contactPhone }}</span>
                  <el-tag v-if="addr.defaultAddress" size="small" type="success" effect="plain">
                    默认
                  </el-tag>
                </div>
                <div class="muted">{{ addr.fullAddress }}</div>
              </el-radio>
            </el-radio-group>
          </div>
        </section>

        <section class="card">
          <h2 class="section-title">餐品清单</h2>
          <ul class="item-list">
            <li v-for="item in cart.items" :key="item.dishId" class="item-row">
              <span class="item-name">{{ item.name }}</span>
              <span class="muted">× {{ item.quantity }}</span>
              <span class="price">¥{{ (Number(item.price) * item.quantity).toFixed(2) }}</span>
            </li>
          </ul>
        </section>

        <section v-if="isTeacher" class="card">
          <h2 class="section-title">预约取餐时间</h2>
          <p class="pickup-tip muted">教师账号可预约出餐时间，档口将按预约时间备餐</p>
          <el-select v-model="expectedPickupAt" placeholder="尽快出餐（默认）" clearable style="width: 200px">
            <el-option
              v-for="slot in pickupSlots"
              :key="slot.value"
              :label="slot.label"
              :value="slot.value"
            />
          </el-select>
        </section>

        <section class="card">
          <h2 class="section-title">备注</h2>
          <el-input
            v-model="remark"
            type="textarea"
            :rows="2"
            maxlength="200"
            show-word-limit
            placeholder="口味偏好、餐具需求等（选填）"
          />
        </section>
      </div>

      <aside class="summary">
        <div class="summary-row row-total">
          <span class="muted">餐品合计</span>
          <span class="price">¥{{ cart.total.toFixed(2) }}</span>
        </div>
        <div v-if="isTeacher" class="summary-row row-discount">
          <span class="muted">教师优惠（{{ (discountRate * 10).toFixed(1).replace(/\.0$/, '') }} 折，预估）</span>
          <span class="discount">-¥{{ estimatedDiscount.toFixed(2) }}</span>
        </div>
        <div class="summary-row row-count">
          <span class="muted">共 {{ cart.count }} 件</span>
          <span v-if="isTeacher" class="price">应付 ¥{{ estimatedPayable.toFixed(2) }}</span>
        </div>
        <el-button
          type="primary"
          size="large"
          class="submit-btn"
          :loading="submitting"
          :disabled="!canSubmit"
          @click="submit"
        >
          提交订单
        </el-button>
        <p class="tip">提交后需在订单详情页完成支付（当前为模拟支付）</p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.checkout-grid {
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: 24px;
  align-items: start;
}

.checkout-main {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 18px;
}

.address-block {
  margin-top: 16px;
}

.address-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
}

.address-item {
  width: 100%;
  height: auto;
  padding: 10px 0;
  align-items: flex-start;
}

.address-line {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.address-empty {
  font-size: 13px;
  color: var(--color-muted);
}

.link {
  color: var(--color-brand);
}

.item-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.item-row {
  display: grid;
  grid-template-columns: 1fr auto auto;
  gap: 14px;
  align-items: center;
  font-size: 13px;
}

.item-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.summary {
  position: sticky;
  top: 80px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 18px;
}

.summary-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  font-size: 14px;
}

.submit-btn {
  width: 100%;
  margin-top: 8px;
}

.tip {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--color-muted);
  line-height: 1.6;
}

.pickup-tip {
  margin: 0 0 10px;
  font-size: 12px;
}

.discount {
  color: var(--color-danger, #d93025);
  font-weight: 600;
}

@media (max-width: 900px) {
  .checkout-grid {
    grid-template-columns: 1fr;
  }

  .summary {
    position: static;
  }
}

/* ===== 移动端：结算区变底部固定操作栏 ===== */
@media (max-width: 767px) {
  .page {
    padding-bottom: calc(78px + var(--safe-bottom));
  }

  .card {
    padding: 14px;
    border-radius: 12px;
  }

  .checkout-main {
    gap: 12px;
  }

  .address-line {
    flex-wrap: wrap;
    gap: 6px;
  }

  /* 金额与件数收进左列，提交按钮固定在右下 */
  .summary {
    position: fixed;
    /* 必须显式重置桌面 sticky 的 top:80px：
       fixed 下 top 与 bottom 同时非 auto 会把元素拉伸成整屏高，遮住全部内容 */
    top: auto;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 35;
    display: grid;
    grid-template-columns: 1fr auto;
    grid-template-areas:
      'total btn'
      'disc btn'
      'count btn';
    align-items: center;
    column-gap: 12px;
    row-gap: 2px;
    padding: 10px 14px calc(10px + var(--safe-bottom));
    border: none;
    border-top: 1px solid var(--color-line);
    border-radius: 0;
    box-shadow: 0 -4px 16px rgba(60, 40, 25, 0.08);
  }

  .summary-row {
    justify-content: flex-start;
    align-items: baseline;
    gap: 6px;
    margin: 0;
    font-size: 13px;
  }

  .row-total {
    grid-area: total;
  }

  .row-discount {
    grid-area: disc;
  }

  .row-count {
    grid-area: count;
  }

  .submit-btn {
    grid-area: btn;
    width: auto;
    min-width: 116px;
    height: 42px;
    margin: 0;
    border-radius: 21px;
    font-size: 15px;
  }

  .tip {
    display: none;
  }
}
</style>
