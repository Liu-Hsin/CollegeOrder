<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { orderApi } from '../../api'
import { statusMeta } from '../../utils/orderStatus'

const route = useRoute()
const router = useRouter()
const order = ref(null)
const loading = ref(false)
const nowMs = ref(Date.now())

let tickTimer = null
let pollTimer = null

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    order.value = await orderApi.detail(route.params.id)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    if (!silent) loading.value = false
  }
}

/** 剩余支付时间（毫秒），非待支付订单为 null */
const payRemaining = computed(() => {
  if (!order.value?.payDeadline) return null
  return Math.max(0, new Date(order.value.payDeadline).getTime() - nowMs.value)
})

const payExpired = computed(() => payRemaining.value === 0)

const payRemainingText = computed(() => {
  if (payRemaining.value == null) return ''
  const total = Math.floor(payRemaining.value / 1000)
  const mm = String(Math.floor(total / 60)).padStart(2, '0')
  const ss = String(total % 60).padStart(2, '0')
  return `${mm}:${ss}`
})

/**
 * 归零后订单不会立刻变成已取消（定时任务一分钟才跑一轮），
 * 这里静默轮询几次，等后端真正取消后把状态刷出来。
 */
function startExpiryPoll() {
  if (pollTimer) return
  let attempts = 0
  pollTimer = setInterval(async () => {
    attempts += 1
    await load(true)
    if (order.value?.status !== 'PENDING_PAYMENT' || attempts >= 8) {
      clearInterval(pollTimer)
      pollTimer = null
    }
  }, 10_000)
}

watch(payRemaining, (value, oldValue) => {
  if (value === 0 && oldValue > 0) startExpiryPoll()
})

function formatPickup(iso) {
  const d = new Date(iso)
  const today = new Date()
  const sameDay = d.toDateString() === today.toDateString()
  const hm = `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  return sameDay ? `今天 ${hm}` : d.toLocaleString('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' })
}

async function pay() {
  try {
    order.value = await orderApi.pay(order.value.id)
    ElMessage.success('支付成功（模拟）')
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function cancel() {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请填写取消原因（选填）', '取消订单', {
      confirmButtonText: '确认取消',
      cancelButtonText: '再想想'
    })
    reason = result.value
  } catch {
    return
  }
  try {
    order.value = await orderApi.cancel(order.value.id, reason)
    ElMessage.success('订单已取消')
  } catch (error) {
    ElMessage.error(error.message)
  }
}

onMounted(async () => {
  await load()
  tickTimer = setInterval(() => {
    nowMs.value = Date.now()
  }, 1000)
})

onBeforeUnmount(() => {
  clearInterval(tickTimer)
  clearInterval(pollTimer)
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">订单详情</h1>
        <p class="page-subtitle" v-if="order">{{ order.orderNo }}</p>
      </div>
      <el-button @click="router.back()">返回</el-button>
    </div>

    <div v-if="order" class="detail-grid">
      <div class="detail-main">
        <section class="card status-card">
          <div class="status-head">
            <el-tag :type="statusMeta(order.status).type" size="large" effect="light">
              {{ statusMeta(order.status).label }}
            </el-tag>
            <span class="status-hint">{{ statusMeta(order.status).hint }}</span>
          </div>

          <p
            v-if="order.status === 'PENDING_PAYMENT' && payRemaining !== null"
            class="pay-countdown"
            :class="{ expired: payExpired }"
          >
            <template v-if="payExpired">支付已超时，系统正在自动取消该订单…</template>
            <template v-else>
              请于 <strong>{{ payRemainingText }}</strong> 内完成支付，超时订单将自动取消并释放库存
            </template>
          </p>
          <div v-if="order.pickupCode && ['ACCEPTED', 'READY'].includes(order.status)" class="pickup">
            <span class="muted">取餐码</span>
            <strong class="pickup-code">{{ order.pickupCode }}</strong>
          </div>
          <!-- 已付款、尚未接单：取餐码还没生成，说明一下免得顾客找号 -->
          <div v-else-if="order.status === 'PAID'" class="pickup">
            <span class="muted">商家接单后生成取餐码</span>
          </div>
        </section>

        <section class="card">
          <h2 class="section-title">餐品明细</h2>
          <ul class="item-list">
            <li v-for="item in order.items" :key="item.dishId" class="item-row">
              <span class="item-name">{{ item.dishName }}</span>
              <span class="muted">¥{{ Number(item.dishPrice).toFixed(2) }} × {{ item.quantity }}</span>
              <span class="price">¥{{ Number(item.subtotal).toFixed(2) }}</span>
            </li>
          </ul>
          <div class="total-row">
            <span>合计</span>
            <span class="price total">¥{{ Number(order.totalAmount).toFixed(2) }}</span>
          </div>
          <div v-if="Number(order.discountAmount) > 0" class="total-row discount-row">
            <span>教师优惠</span>
            <span class="price discount">-¥{{ Number(order.discountAmount).toFixed(2) }}</span>
          </div>
        </section>

        <section class="card">
          <h2 class="section-title">订单信息</h2>
          <dl class="info-list">
            <div><dt>店铺</dt><dd>{{ order.shopName }}</dd></div>
            <div><dt>取餐方式</dt><dd>{{ order.orderTypeLabel }}</dd></div>
            <div v-if="order.addressSnapshot"><dt>配送地址</dt><dd>{{ order.addressSnapshot }}</dd></div>
            <div><dt>下单时间</dt><dd>{{ new Date(order.createdAt).toLocaleString('zh-CN') }}</dd></div>
            <div v-if="order.expectedPickupAt">
              <dt>预约取餐</dt>
              <dd>{{ formatPickup(order.expectedPickupAt) }}</dd>
            </div>
            <div v-if="order.remark"><dt>备注</dt><dd>{{ order.remark }}</dd></div>
          </dl>
        </section>
      </div>

      <aside
        v-if="['PENDING_PAYMENT', 'PAID'].includes(order.status)"
        class="detail-side"
      >
        <el-button
          v-if="order.status === 'PENDING_PAYMENT'"
          type="primary"
          size="large"
          class="side-btn"
          :disabled="payExpired"
          @click="pay"
        >
          立即支付
        </el-button>
        <el-button
          v-if="['PENDING_PAYMENT', 'PAID'].includes(order.status)"
          size="large"
          class="side-btn"
          @click="cancel"
        >
          取消订单
        </el-button>
        <p v-if="order.status === 'PAID'" class="side-tip">
          已支付，商家接单后将无法自助取消
        </p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.detail-grid {
  display: grid;
  grid-template-columns: 1fr 260px;
  gap: 20px;
  align-items: start;
}

.detail-main {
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

.status-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.status-hint {
  font-size: 13px;
  color: var(--color-muted);
}

.pay-countdown {
  margin: 14px 0 0;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--color-brand-soft);
  color: #8a4a2c;
  font-size: 13px;
  line-height: 1.6;
}

.pay-countdown strong {
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  color: var(--color-brand);
}

.pay-countdown.expired {
  background: #f4f1ee;
  color: var(--color-muted);
}

.pickup {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--color-line);
}

.pickup-code {
  font-size: 26px;
  letter-spacing: 4px;
  color: var(--color-brand);
  font-variant-numeric: tabular-nums;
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

.total-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--color-line);
  font-size: 14px;
}

.total {
  font-size: 18px;
}

.discount-row {
  margin-top: -2px;
  font-size: 13px;
}

.price.discount {
  font-size: 14px;
  color: var(--color-danger, #d93025);
}

.info-list {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 13px;
}

.info-list > div {
  display: grid;
  grid-template-columns: 84px 1fr;
  gap: 12px;
}

.info-list dt {
  color: var(--color-muted);
}

.info-list dd {
  margin: 0;
}

.detail-side {
  position: sticky;
  top: 80px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

/* 选择器带上 .detail-side 以保证压过 Element Plus 的
   `.el-button + .el-button { margin-left: 12px }`；
   纵向排列时这条外边距会把第二个按钮挤窄，导致左右边缘对不齐 */
.detail-side .side-btn {
  width: 100%;
  margin: 0;
}

.side-tip {
  font-size: 12px;
  color: var(--color-muted);
  line-height: 1.6;
  margin: 0;
}

@media (max-width: 900px) {
  .detail-grid {
    grid-template-columns: 1fr;
  }

  .detail-side {
    position: static;
  }
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .page {
    padding-bottom: calc(80px + var(--safe-bottom));
  }

  .card {
    padding: 14px;
    border-radius: 12px;
  }

  .detail-main {
    gap: 12px;
  }

  .status-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  /* 取餐码是到店后的第一信息，放大到一眼可见 */
  .pickup-code {
    font-size: 34px;
    letter-spacing: 6px;
  }

  /* 明细：名称与单价一行、小计靠右跨两行 */
  .item-row {
    grid-template-columns: 1fr auto;
    gap: 2px 10px;
  }

  .item-row .muted {
    grid-column: 1;
    grid-row: 2;
    font-size: 11px;
  }

  .item-row .price {
    grid-column: 2;
    grid-row: 1 / span 2;
    align-self: center;
  }

  .info-list > div {
    grid-template-columns: 74px 1fr;
    gap: 8px;
    font-size: 12px;
  }

  /* 支付 / 取消操作固定在底部，拇指可达 */
  .detail-side {
    position: fixed;
    /* 必须显式重置桌面 sticky 的 top:80px，否则会被拉伸成整屏高 */
    top: auto;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 35;
    flex-direction: row-reverse;
    gap: 8px;
    padding: 10px 14px calc(10px + var(--safe-bottom));
    background: var(--color-surface);
    border-top: 1px solid var(--color-line);
    box-shadow: 0 -4px 16px rgba(60, 40, 25, 0.08);
  }

  .side-btn {
    flex: 1;
    width: auto;
    height: 44px;
    margin: 0;
    border-radius: 22px;
  }

  .side-tip {
    display: none;
  }
}
</style>
