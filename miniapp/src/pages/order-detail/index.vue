<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onUnload, onPullDownRefresh } from '@dcloudio/uni-app'
import { orderApi } from '../../api'
import { statusColor, statusMeta } from '../../utils/orderStatus'
import { requireSession } from '../../utils/session'

const order = ref(null)
const loading = ref(true)
const nowMs = ref(Date.now())
/** 首次数据是否已就位；用于区分「首次 onShow」与「从别的页面返回」 */
const loaded = ref(false)

let tickTimer = null
let pollTimer = null

function toast(title, icon = 'none') {
  uni.showToast({ title, icon, duration: 2200 })
}

async function load(silent = false) {
  if (!order.value?.id) return // 订单 id 还没就位（如下拉刷新早于 onLoad），直接跳过
  if (!silent) loading.value = true
  try {
    order.value = await orderApi.detail(order.value.id)
  } catch (error) {
    toast(error.message)
  } finally {
    if (!silent) loading.value = false
  }
}

/** 剩余支付时间（毫秒） */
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

/** 倒计时归零后静默轮询，等后端定时任务真正取消订单 */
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
  }, 10000)
}

function formatPickup(iso) {
  const d = new Date(iso)
  const today = new Date()
  const sameDay = d.toDateString() === today.toDateString()
  const p = (n) => String(n).padStart(2, '0')
  const hm = `${p(d.getHours())}:${p(d.getMinutes())}`
  return sameDay ? `今天 ${hm}` : `${d.getMonth() + 1}/${d.getDate()} ${hm}`
}

function formatTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

async function pay() {
  if (payExpired.value) {
    // 倒计时归零后后端定时任务正在取消订单，这里直接拦住，避免拿到「订单当前状态不可支付」
    toast('支付已超时，订单即将自动取消')
    return
  }
  try {
    order.value = await orderApi.pay(order.value.id)
    toast('支付成功（模拟）', 'success')
  } catch (error) {
    toast(error.message)
  }
}

/** 商家接单前都能自助取消：未支付转已取消，已支付转已退款（与后端 OrderService 一致） */
const canCancel = computed(() => ['PENDING_PAYMENT', 'PAID'].includes(order.value?.status))

function cancel() {
  const paid = order.value.status === 'PAID'
  uni.showModal({
    title: paid ? '取消并退款' : '取消订单',
    content: paid
      ? '订单已支付、商家还未接单，取消后款项将原路退回。确定取消吗？'
      : '确定要取消这笔订单吗？库存会自动回补。',
    confirmText: paid ? '取消并退款' : '确认取消',
    cancelText: '再想想',
    success: async (res) => {
      if (!res.confirm) return
      try {
        order.value = await orderApi.cancel(order.value.id, '用户取消')
        toast(paid ? '订单已取消，款项将原路退回' : '订单已取消')
      } catch (error) {
        toast(error.message)
      }
    }
  })
}

onLoad(async (options) => {
  const id = options?.id
  if (!id) {
    toast('缺少订单参数')
    return
  }
  if (!(await requireSession())) return
  order.value = { id }
  await load()
  loaded.value = true
  tickTimer = setInterval(() => {
    nowMs.value = Date.now()
    if (payExpired.value && !pollTimer) startExpiryPoll()
  }, 1000)
})

/** 从别的页面返回时静默刷新：商家接单 / 出餐后不必退出重进才能看到状态变化 */
onShow(() => {
  if (loaded.value) load(true)
})

onPullDownRefresh(async () => {
  await load(true)
  uni.stopPullDownRefresh()
})

onUnload(() => {
  if (tickTimer) clearInterval(tickTimer)
  if (pollTimer) clearInterval(pollTimer)
})
</script>

<template>
  <view class="page">
    <view v-if="loading" class="empty-block">加载中…</view>

    <view v-else-if="!order || !order.orderNo" class="empty-block">订单不存在</view>

    <view v-else>
      <view class="page-header">
        <text class="page-title">订单详情</text>
        <text class="page-subtitle">{{ order.orderNo }}</text>
      </view>

      <!-- 状态卡 -->
      <view class="card status-card">
        <view class="status-head">
          <text class="status-tag" :style="{ color: statusColor(order.status) }">
            {{ statusMeta(order.status).label }}
          </text>
          <text class="status-hint">{{ statusMeta(order.status).hint }}</text>
        </view>

        <view
          v-if="order.status === 'PENDING_PAYMENT' && payRemaining !== null"
          class="pay-countdown"
          :class="{ expired: payExpired }"
        >
          <text v-if="payExpired">支付已超时，系统正在自动取消该订单…</text>
          <text v-else>请于 {{ payRemainingText }} 内完成支付，超时订单将自动取消并释放库存</text>
        </view>

        <view v-if="order.pickupCode && ['ACCEPTED', 'READY'].includes(order.status)" class="pickup">
          <text class="muted">取餐码</text>
          <text class="pickup-code">{{ order.pickupCode }}</text>
        </view>
      </view>

      <!-- 餐品明细 -->
      <view class="card">
        <text class="section-title">餐品明细</text>
        <view v-for="item in order.items" :key="item.dishId" class="item-row">
          <text class="item-name">{{ item.dishName }}</text>
          <text class="item-qty">×{{ item.quantity }}</text>
          <text class="item-price">¥{{ Number(item.subtotal).toFixed(2) }}</text>
        </view>

        <view class="total-row">
          <text>合计</text>
          <text class="price total">¥{{ Number(order.totalAmount).toFixed(2) }}</text>
        </view>
        <view v-if="Number(order.discountAmount) > 0" class="discount-row">
          <text class="muted">教师优惠</text>
          <text class="discount">-¥{{ Number(order.discountAmount).toFixed(2) }}</text>
        </view>
      </view>

      <!-- 订单信息 -->
      <view class="card">
        <text class="section-title">订单信息</text>
        <view class="info-row">
          <text class="muted">取餐方式</text>
          <text>{{ order.orderTypeLabel }}</text>
        </view>
        <view v-if="order.addressSnapshot" class="info-row">
          <text class="muted">配送地址</text>
          <text>{{ order.addressSnapshot }}</text>
        </view>
        <view class="info-row">
          <text class="muted">档口</text>
          <text>{{ order.shopName }}</text>
        </view>
        <view class="info-row">
          <text class="muted">下单时间</text>
          <text>{{ formatTime(order.createdAt) }}</text>
        </view>
        <view v-if="order.expectedPickupAt" class="info-row">
          <text class="muted">预约取餐</text>
          <text class="pickup-mark">{{ formatPickup(order.expectedPickupAt) }}</text>
        </view>
        <view v-if="order.remark" class="info-row">
          <text class="muted">备注</text>
          <text>{{ order.remark }}</text>
        </view>
      </view>

      <!-- 操作：商家接单前都可自助取消，已支付的取消即退款 -->
      <view v-if="canCancel" class="action-bar">
        <button class="btn-plain action-btn" @click="cancel">
          {{ order.status === 'PAID' ? '取消并退款' : '取消订单' }}
        </button>
        <button
          v-if="order.status === 'PENDING_PAYMENT'"
          class="btn-primary action-btn"
          :disabled="payExpired"
          :class="{ 'btn-disabled': payExpired }"
          @click="pay"
        >
          {{ payExpired ? '支付已超时' : '去支付' }}
        </button>
      </view>
      <text v-if="order.status === 'PAID'" class="side-tip">
        已支付，商家接单后将无法自助取消
      </text>
    </view>
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 60rpx;
}

.page-header {
  padding: 32rpx 32rpx 8rpx;
}

.page-title {
  display: block;
  font-size: 40rpx;
  font-weight: 500;
  color: #1f2329;
}

.page-subtitle {
  display: block;
  font-size: 24rpx;
  color: #8a8f99;
  margin-top: 8rpx;
}

.card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 32rpx;
  margin: 24rpx 32rpx;
}

.section-title {
  display: block;
  font-size: 30rpx;
  font-weight: 500;
  color: #1f2329;
  margin-bottom: 16rpx;
}

.status-head {
  display: flex;
  align-items: center;
}

.status-tag {
  font-size: 30rpx;
  font-weight: 500;
  margin-right: 20rpx;
}

.status-hint {
  flex: 1;
  font-size: 24rpx;
  color: #8a8f99;
}

.pay-countdown {
  margin-top: 20rpx;
  padding: 20rpx;
  background: #fff8ec;
  border-radius: 12rpx;
  font-size: 24rpx;
  color: #8a6d3b;
  line-height: 1.6;
}

.pay-countdown.expired {
  background: #fdeeee;
  color: #a33a3a;
}

.pickup {
  display: flex;
  align-items: center;
  margin-top: 20rpx;
}

.pickup-code {
  font-size: 44rpx;
  font-weight: 500;
  color: #1f2329;
  letter-spacing: 8rpx;
  margin-left: 24rpx;
}

.item-row {
  display: flex;
  align-items: center;
  padding: 16rpx 0;
  border-bottom: 1rpx solid #f5f6f8;
}

.item-name {
  flex: 1;
  min-width: 0;
  font-size: 28rpx;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-qty {
  font-size: 24rpx;
  color: #8a8f99;
  margin: 0 24rpx;
}

.item-price {
  font-size: 26rpx;
  color: #d9480f;
}

.total-row {
  display: flex;
  align-items: baseline;
  justify-content: flex-end;
  padding-top: 20rpx;
  font-size: 28rpx;
  color: #4e5969;
}

.total {
  font-size: 36rpx;
  margin-left: 24rpx;
}

.discount-row {
  display: flex;
  align-items: baseline;
  justify-content: flex-end;
  padding-top: 8rpx;
}

.discount {
  font-size: 24rpx;
  color: #0f6e56;
  margin-left: 24rpx;
}

.info-row {
  display: flex;
  align-items: flex-start;
  padding: 14rpx 0;
  font-size: 26rpx;
  color: #1f2329;
}

.info-row .muted {
  width: 160rpx;
  flex-shrink: 0;
}

.info-row > text:last-child {
  flex: 1;
  min-width: 0;
}

.pickup-mark {
  color: #d97706;
}

.action-bar {
  display: flex;
  padding: 0 32rpx;
}

.side-tip {
  display: block;
  padding: 16rpx 44rpx 0;
  font-size: 22rpx;
  color: #8a8f99;
}

.action-btn {
  flex: 1;
  margin: 0 12rpx;
  line-height: 84rpx;
}

.empty-block {
  text-align: center;
  color: #8a8f99;
  font-size: 26rpx;
  padding: 100rpx 32rpx;
}
</style>
