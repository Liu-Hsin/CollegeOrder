<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { configApi, orderApi, userApi } from '../../api'
import { useAuthStore } from '../../stores/auth'
import { useCartStore } from '../../stores/cart'
import { requireSession } from '../../utils/session'

const cart = useCartStore()
const auth = useAuthStore()

const addresses = ref([])
const orderType = ref('PICKUP')
const addressId = ref(null)
const remark = ref('')
const submitting = ref(false)
const loadingAddresses = ref(false)
const expectedPickupAt = ref(null)

/**
 * 教师折扣率以 /api/public/app-config 下发的值为准（后端 app.order-policy.teacher-discount-rate）。
 * 0.95 只是接口失败时的兜底，避免首屏先按学生价显示再跳变；最终金额仍由服务端计算。
 */
const FALLBACK_DISCOUNT_RATE = 0.95
const discountRate = ref(FALLBACK_DISCOUNT_RATE)

/** 地址页新建地址后回传的 id，结算页读取一次即清除 */
const FOCUS_ADDRESS_KEY = 'co_checkout_focus_address'

/** onShow 首次触发紧跟 onLoad，跳过一次以免与首屏加载重复请求 */
let skipFirstShow = true

const isTeacher = computed(() => auth.role === 'TEACHER')
const estimatedDiscount = computed(() => {
  if (!isTeacher.value) return 0
  return Math.round(cart.total * (1 - discountRate.value) * 100) / 100
})
const estimatedPayable = computed(() =>
  Math.max(cart.total - estimatedDiscount.value, 0)
)

/**
 * 预约取餐候选：从「下一个 10 分钟整点、且至少提前 10 分钟」起，每 10 分钟一个。
 *
 * <p>上限必须压在后端 `pickup-max-minutes`（默认 120 分钟）之内：起算点本身就落在
 * now+10 ~ now+19 分钟，若固定取 12 个，末位会到 now+129 分钟，提交时被后端拒绝。
 * 这里按 119 分钟截断（留 1 分钟余量抵消请求漂移）。
 */
const pickupSlots = computed(() => {
  const now = new Date()
  const limit = now.getTime() + 119 * 60 * 1000
  const start = new Date(now)
  start.setMinutes(Math.ceil((now.getMinutes() + 10) / 10) * 10, 0, 0)

  const slots = []
  for (let i = 0; i < 12; i++) {
    const t = new Date(start.getTime() + i * 10 * 60 * 1000)
    if (t.getTime() > limit) break
    slots.push({ value: formatLocalIso(t), label: formatTime(t) })
  }
  return slots
})

function formatLocalIso(date) {
  const p = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${p(date.getMonth() + 1)}-${p(date.getDate())}T${p(date.getHours())}:${p(date.getMinutes())}:00`
}

function formatTime(date) {
  const p = (n) => String(n).padStart(2, '0')
  return `${p(date.getHours())}:${p(date.getMinutes())}`
}

function toast(title, icon = 'none') {
  uni.showToast({ title, icon, duration: 2500 })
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

/**
 * 拉取地址列表并决定选中项。
 *
 * <p>选中优先级：地址页回传的新建地址 → 保留用户当前已选（返回刷新场景）→ 默认地址 → 第一条。
 * 保留已选很重要：用户在结算页手动选过地址后再去地址页，回来不能把选择重置掉。
 *
 * @param {boolean} keepSelection 为 true 时，若当前已选地址仍在列表中就不改动它
 */
async function loadAddresses({ keepSelection = false } = {}) {
  loadingAddresses.value = true
  try {
    const list = await userApi.addresses()
    addresses.value = list

    // 新建地址后回传的 id：命中即选中，并立刻清除标记，避免影响后续下单
    const focusId = Number(uni.getStorageSync(FOCUS_ADDRESS_KEY))
    if (focusId) {
      uni.removeStorageSync(FOCUS_ADDRESS_KEY)
      if (list.some((a) => a.id === focusId)) {
        addressId.value = focusId
        return
      }
    }

    if (keepSelection && list.some((a) => a.id === addressId.value)) return

    const preferred = list.find((a) => a.defaultAddress) || list[0]
    addressId.value = preferred ? preferred.id : null
  } catch (error) {
    toast(error.message)
  } finally {
    loadingAddresses.value = false
  }
}

function selectAddress(id) {
  addressId.value = id
}

function goAddresses() {
  // 带上来源标记：地址页只在「从结算页来」时回传新建地址 id，不影响从「我的」进入的场景
  uni.navigateTo({ url: '/pages/addresses/index?from=checkout' })
}

async function submit() {
  if (cart.isEmpty) {
    toast('购物车是空的')
    return
  }
  if (orderType.value === 'DELIVERY' && !addressId.value) {
    toast('请选择收货地址')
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
    uni.showToast({ title: '订单已创建，请完成支付', icon: 'none' })
    setTimeout(() => {
      uni.redirectTo({ url: `/pages/order-detail/index?id=${order.id}` })
    }, 700)
  } catch (error) {
    toast(error.message)
  } finally {
    submitting.value = false
  }
}

onLoad(async () => {
  // 配置接口匿名可读且失败不阻断流程，不 await，避免拖慢会话检查
  loadAppConfig()
  if (!(await requireSession())) return
  if (cart.isEmpty) {
    toast('购物车是空的，先去选餐吧')
    setTimeout(() => uni.reLaunch({ url: '/pages/home/index' }), 800)
    return
  }
  await loadAddresses()
})

/**
 * 从地址页返回时重新拉一次地址。
 *
 * <p>地址页是 navigateTo 打开的独立页面，结算页不会被卸载也不会重新 onLoad，
 * 所以「结算时才发现没有地址 → 去新建 → 返回」这条路上，不在这里刷新就永远看不到新地址。
 */
onShow(async () => {
  if (skipFirstShow) {
    skipFirstShow = false
    return
  }
  await loadAddresses({ keepSelection: true })
})
</script>

<template>
  <view class="page">
    <view class="page-header">
      <text class="page-title">确认订单</text>
      <text class="page-subtitle">{{ cart.shopName }} · 共 {{ cart.count }} 件</text>
    </view>

    <!-- 取餐方式 -->
    <view class="card">
      <text class="section-title">取餐方式</text>
      <view class="type-switch">
        <view
          class="type-item"
          :class="{ active: orderType === 'PICKUP' }"
          @click="orderType = 'PICKUP'"
        >
          到店自提
        </view>
        <view
          class="type-item"
          :class="{ active: orderType === 'DELIVERY' }"
          @click="orderType = 'DELIVERY'"
        >
          配送至宿舍
        </view>
      </view>

      <view v-if="orderType === 'DELIVERY'" class="address-block">
        <text v-if="loadingAddresses" class="muted">地址加载中…</text>
        <view v-else-if="addresses.length === 0" class="address-empty">
          <text class="muted">还没有收货地址，</text>
          <text class="link" @click="goAddresses">去添加</text>
        </view>
        <template v-else>
          <view
            v-for="addr in addresses"
            :key="addr.id"
            class="address-item"
            :class="{ active: addressId === addr.id }"
            @click="selectAddress(addr.id)"
          >
            <view class="radio" :class="{ checked: addressId === addr.id }">
              <view v-if="addressId === addr.id" class="radio-dot"></view>
            </view>
            <view class="address-body">
              <view class="address-line">
                <text class="address-name">{{ addr.contactName }}</text>
                <text class="muted">{{ addr.contactPhone }}</text>
                <text v-if="addr.defaultAddress" class="addr-default">默认</text>
              </view>
              <text class="muted">{{ addr.fullAddress }}</text>
            </view>
          </view>
          <text class="link addr-manage" @click="goAddresses">管理收货地址</text>
        </template>
      </view>
    </view>

    <!-- 教师预约取餐 -->
    <view v-if="isTeacher" class="card">
      <text class="section-title">预约取餐（可选）</text>
      <text class="tip">教师账号可预约出餐时间，最晚可提前 2 小时</text>
      <scroll-view class="slot-scroll" scroll-x :show-scrollbar="false">
        <view class="slot-row">
          <view
            class="slot-chip"
            :class="{ active: expectedPickupAt === null }"
            @click="expectedPickupAt = null"
          >
            尽快出餐
          </view>
          <view
            v-for="slot in pickupSlots"
            :key="slot.value"
            class="slot-chip"
            :class="{ active: expectedPickupAt === slot.value }"
            @click="expectedPickupAt = slot.value"
          >
            {{ slot.label }}
          </view>
        </view>
      </scroll-view>
    </view>

    <!-- 备注 -->
    <view class="card">
      <text class="section-title">备注</text>
      <textarea
        v-model="remark"
        class="remark-input"
        placeholder="口味偏好、餐具需求等（选填）"
        placeholder-class="field-ph"
        :maxlength="200"
      />
    </view>

    <!-- 餐品清单 -->
    <view class="card">
      <text class="section-title">餐品清单</text>
      <view v-for="item in cart.items" :key="item.dishId" class="item-row">
        <text class="item-name">{{ item.name }}</text>
        <text class="item-qty">×{{ item.quantity }}</text>
        <text class="item-price">¥{{ (Number(item.price) * item.quantity).toFixed(2) }}</text>
      </view>
    </view>

    <!-- 底部结算栏 -->
    <view class="submit-bar">
      <view class="summary">
        <view v-if="isTeacher" class="summary-row">
          <text class="muted">教师优惠</text>
          <text class="discount">-¥{{ estimatedDiscount.toFixed(2) }}</text>
        </view>
        <view class="summary-row">
          <text class="muted">合计</text>
          <text class="price">¥{{ estimatedPayable.toFixed(2) }}</text>
        </view>
      </view>
      <button class="btn-primary submit-btn" :loading="submitting" :disabled="submitting" @click="submit">
        {{ submitting ? '提交中…' : '提交订单' }}
      </button>
    </view>
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 180rpx;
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
  margin-bottom: 20rpx;
}

.type-switch {
  display: flex;
  background: #f5f6f8;
  border-radius: 12rpx;
  padding: 6rpx;
}

.type-item {
  flex: 1;
  text-align: center;
  padding: 18rpx 0;
  border-radius: 10rpx;
  font-size: 28rpx;
  color: #4e5969;
}

.type-item.active {
  background: #ffffff;
  color: #2f6fed;
  font-weight: 500;
  box-shadow: 0 2rpx 8rpx rgba(31, 35, 41, 0.08);
}

.address-block {
  margin-top: 24rpx;
}

.address-empty {
  font-size: 26rpx;
}

/* 结算页此前用了 class="link" 但没定义样式，「去添加」看起来和普通文字一样 */
.link {
  color: #2f6fed;
}

.addr-manage {
  display: block;
  margin-top: 16rpx;
  font-size: 26rpx;
  text-align: center;
}

.address-item {
  display: flex;
  align-items: flex-start;
  border: 1rpx solid #e5e6eb;
  border-radius: 12rpx;
  padding: 20rpx;
  margin-top: 16rpx;
}

.address-item.active {
  border-color: #2f6fed;
  background: #f5f8ff;
}

.address-body {
  flex: 1;
  min-width: 0;
}

/* 单选圆点：小程序没有原生 radio 的样式自由度，用 view 画 */
.radio {
  width: 36rpx;
  height: 36rpx;
  box-sizing: border-box;
  border: 2rpx solid #c9cdd4;
  border-radius: 50%;
  margin-right: 16rpx;
  margin-top: 4rpx;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.radio.checked {
  border-color: #2f6fed;
}

.radio-dot {
  width: 20rpx;
  height: 20rpx;
  border-radius: 50%;
  background: #2f6fed;
}

.address-line {
  display: flex;
  align-items: center;
  margin-bottom: 8rpx;
}

.address-name {
  font-size: 28rpx;
  color: #1f2329;
  font-weight: 500;
  margin-right: 16rpx;
}

.addr-default {
  margin-left: 12rpx;
  padding: 2rpx 12rpx;
  border-radius: 6rpx;
  background: #e8f6f0;
  color: #0f6e56;
  font-size: 20rpx;
}

.tip {
  display: block;
  font-size: 22rpx;
  color: #8a8f99;
  margin-bottom: 16rpx;
}

.slot-scroll {
  width: 100%;
  white-space: nowrap;
}

.slot-row {
  display: inline-flex;
  padding-bottom: 8rpx;
}

.slot-chip {
  flex-shrink: 0;
  padding: 12rpx 24rpx;
  margin-right: 16rpx;
  border-radius: 30rpx;
  background: #f5f6f8;
  font-size: 26rpx;
  color: #4e5969;
}

.slot-chip.active {
  background: #2f6fed;
  color: #ffffff;
}

.remark-input {
  width: 100%;
  height: 140rpx;
  background: #f5f6f8;
  border-radius: 12rpx;
  padding: 20rpx;
  font-size: 28rpx;
  color: #1f2329;
  box-sizing: border-box;
}

.field-ph {
  color: #b5b8bf;
}

.item-row {
  display: flex;
  align-items: center;
  padding: 16rpx 0;
  border-bottom: 1rpx solid #f5f6f8;
}

.item-row:last-child {
  border-bottom: none;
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

.submit-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  background: #ffffff;
  border-top: 1rpx solid #f0f1f3;
  padding: 20rpx 32rpx calc(20rpx + constant(safe-area-inset-bottom));
  padding-bottom: calc(20rpx + env(safe-area-inset-bottom));
  display: flex;
  align-items: center;
  z-index: 20;
}

.summary {
  flex: 1;
}

.summary-row {
  display: flex;
  align-items: baseline;
  justify-content: flex-end;
}

.discount {
  color: #0f6e56;
  font-size: 24rpx;
  margin-right: 24rpx;
}

.price {
  font-size: 36rpx;
}

.submit-btn {
  width: 240rpx;
  margin-left: 24rpx;
  line-height: 80rpx;
  font-size: 28rpx;
}
</style>
