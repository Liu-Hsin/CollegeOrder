<script setup>
import { computed, ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { orderApi } from '../../api'
import { statusColor, statusMeta } from '../../utils/orderStatus'
import { requireSession } from '../../utils/session'

const orders = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const loadingMore = ref(false)

const hasMore = computed(() => orders.value.length < total.value)

function toast(title, icon = 'none') {
  uni.showToast({ title, icon, duration: 2200 })
}

async function load() {
  loading.value = true
  page.value = 1
  try {
    const data = await orderApi.list(1, size)
    orders.value = data.items
    total.value = data.total
  } catch (error) {
    toast(error.message)
  } finally {
    loading.value = false
  }
}

async function loadMore() {
  if (loadingMore.value || !hasMore.value) return
  loadingMore.value = true
  try {
    const next = page.value + 1
    const data = await orderApi.list(next, size)
    page.value = next
    orders.value = [...orders.value, ...data.items]
    total.value = data.total
  } catch (error) {
    toast(error.message)
  } finally {
    loadingMore.value = false
  }
}

async function pay(order) {
  try {
    await orderApi.pay(order.id)
    toast('支付成功（模拟）', 'success')
    await load()
  } catch (error) {
    toast(error.message)
  }
}

/** 商家接单前都能自助取消：未支付转已取消，已支付转已退款（与后端 OrderService 一致） */
function canCancel(order) {
  return ['PENDING_PAYMENT', 'PAID'].includes(order.status)
}

function cancel(order) {
  const paid = order.status === 'PAID'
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
        await orderApi.cancel(order.id, '用户取消')
        toast(paid ? '订单已取消，款项将原路退回' : '订单已取消')
        await load()
      } catch (error) {
        toast(error.message)
      }
    }
  })
}

function openDetail(order) {
  uni.navigateTo({ url: `/pages/order-detail/index?id=${order.id}` })
}

function formatPickup(iso) {
  const d = new Date(iso)
  const sameDay = d.toDateString() === new Date().toDateString()
  const hm = `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  return sameDay ? `今天 ${hm}` : `${d.getMonth() + 1}/${d.getDate()} ${hm}`
}

function formatTime(iso) {
  const d = new Date(iso)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

onPullDownRefresh(async () => {
  await load()
  uni.stopPullDownRefresh()
})

onShow(async () => {
  if (!(await requireSession())) return
  load()
})
</script>

<template>
  <view class="page">
    <view class="page-header">
      <text class="page-title">我的订单</text>
      <text class="page-subtitle">共 {{ total }} 笔订单</text>
    </view>

    <view v-if="loading" class="empty-block">加载中…</view>

    <view v-else-if="orders.length === 0" class="empty-block">
      还没有订单，去点一单吧
    </view>

    <view v-else class="order-list">
      <view v-for="order in orders" :key="order.id" class="order-card" @click="openDetail(order)">
        <view class="order-head">
          <view class="order-head-left">
            <text class="order-shop">{{ order.shopName }}</text>
            <text class="muted order-no">{{ order.orderNo }}</text>
          </view>
          <text class="status-tag" :style="{ color: statusColor(order.status) }">
            {{ statusMeta(order.status).label }}
          </text>
        </view>

        <view class="order-items">
          <text v-for="item in order.items" :key="item.dishId" class="order-item">
            {{ item.dishName }} × {{ item.quantity }}
          </text>
        </view>

        <view class="order-meta">
          <text class="muted">{{ order.orderTypeLabel }}</text>
          <text class="muted">{{ formatTime(order.createdAt) }}</text>
          <text v-if="order.expectedPickupAt" class="pickup-mark">
            预约 {{ formatPickup(order.expectedPickupAt) }}
          </text>
          <text v-if="order.pickupCode" class="muted">取餐码 {{ order.pickupCode }}</text>
        </view>

        <view class="order-foot">
          <view class="order-left">
            <text v-if="Number(order.discountAmount) > 0" class="discount">
              已优惠 ¥{{ Number(order.discountAmount).toFixed(2) }}
            </text>
            <text class="price">¥{{ Number(order.totalAmount).toFixed(2) }}</text>
          </view>
          <view class="order-actions" @click.stop>
            <button v-if="canCancel(order)" class="mini-btn" @click="cancel(order)">
              {{ order.status === 'PAID' ? '退款' : '取消' }}
            </button>
            <button v-if="order.status === 'PENDING_PAYMENT'" class="mini-btn primary" @click="pay(order)">
              去支付
            </button>
          </view>
        </view>
      </view>

      <view class="load-more">
        <text v-if="loadingMore" class="muted">加载中…</text>
        <text v-else-if="hasMore" class="link" @click="loadMore">加载更多</text>
        <text v-else class="muted">没有更多了</text>
      </view>
    </view>
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 40rpx;
}

.page-header {
  padding: 32rpx 32rpx 16rpx;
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

.order-list {
  padding: 0 32rpx;
}

.order-card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 28rpx;
  margin-bottom: 20rpx;
}

.order-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}

.order-head-left {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.order-shop {
  font-size: 30rpx;
  font-weight: 500;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.order-no {
  margin-top: 4rpx;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-tag {
  flex-shrink: 0;
  margin-left: 20rpx;
  font-size: 24rpx;
  padding: 4rpx 16rpx;
  border-radius: 8rpx;
  background: #f2f3f5;
}

.order-items {
  margin-top: 18rpx;
}

.order-item {
  display: block;
  font-size: 26rpx;
  color: #4e5969;
  line-height: 1.7;
}

.order-meta {
  display: flex;
  flex-wrap: wrap;
  margin-top: 12rpx;
}

.order-meta .muted {
  margin-right: 20rpx;
}

.pickup-mark {
  font-size: 24rpx;
  color: #d97706;
  margin-right: 20rpx;
}

.order-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 20rpx;
  padding-top: 20rpx;
  border-top: 1rpx solid #f5f6f8;
}

.order-left {
  display: flex;
  align-items: baseline;
}

.discount {
  font-size: 22rpx;
  color: #0f6e56;
  margin-right: 16rpx;
}

.price {
  font-size: 34rpx;
}

.order-actions {
  display: flex;
}

.mini-btn {
  margin-left: 16rpx;
  padding: 0 28rpx;
  height: 60rpx;
  line-height: 58rpx;
  font-size: 24rpx;
  border-radius: 30rpx;
  border: 1rpx solid #dcdfe6;
  background: #ffffff;
  color: #4e5969;
}

.mini-btn::after {
  border: none;
}

.mini-btn.primary {
  background: #2f6fed;
  border-color: #2f6fed;
  color: #ffffff;
}

.load-more {
  text-align: center;
  padding: 24rpx 0 40rpx;
  font-size: 26rpx;
}

.empty-block {
  text-align: center;
  color: #8a8f99;
  font-size: 26rpx;
  padding: 100rpx 32rpx;
}

.link {
  color: #2f6fed;
}
</style>
