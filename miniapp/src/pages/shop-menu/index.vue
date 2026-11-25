<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { catalogApi } from '../../api'
import { useCartStore } from '../../stores/cart'
import { confirmAction } from '../../utils/dialog'
import { requireSession } from '../../utils/session'

const cart = useCartStore()
const menu = ref(null)
const loading = ref(true)
const activeCategory = ref('all')
const keyword = ref('')
const showCart = ref(false)

const shop = computed(() => menu.value?.shop || null)

const groupedDishes = computed(() => {
  const dishes = menu.value?.dishes || []
  if (activeCategory.value === 'all') return dishes
  return dishes.filter((d) => String(d.categoryId) === String(activeCategory.value))
})

const visibleDishes = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) return groupedDishes.value
  return groupedDishes.value.filter(
    (dish) => dish.name.includes(kw) || (dish.description || '').includes(kw)
  )
})

const cartQuantity = (dishId) => {
  const item = cart.items.find((i) => i.dishId === dishId)
  return item ? item.quantity : 0
}

function toast(title, icon = 'none') {
  uni.showToast({ title, icon, duration: 2200 })
}

async function loadMenu(shopId) {
  loading.value = true
  try {
    menu.value = await catalogApi.menu(shopId)
  } catch (error) {
    toast(error.message)
    menu.value = null
  } finally {
    loading.value = false
  }
}

async function addToCart(dish) {
  if (!shop.value?.orderable) {
    toast('店铺当前休息中，暂时无法下单')
    return
  }
  if (dish.stock <= 0) {
    toast('该餐品已售罄')
    return
  }

  const ok = cart.add(shop.value, dish)
  if (!ok) {
    // 跨店：询问是否清空
    const confirmed = await confirmAction({
      title: '切换店铺',
      content: `购物车里已有「${cart.shopName}」的餐品，一次只能在一个店铺下单。是否清空并添加当前餐品？`,
      confirmText: '清空加购',
      cancelText: '取消'
    })
    if (confirmed) {
      cart.clear()
      cart.add(shop.value, dish)
      toast(`已加入购物车：${dish.name}`)
    }
    return
  }
  toast(`已加入购物车：${dish.name}`)
}

function changeQuantity(dishId, delta) {
  const item = cart.items.find((i) => i.dishId === dishId)
  if (!item) return
  const next = item.quantity + delta
  if (next <= 0) {
    cart.remove(dishId)
    return
  }
  cart.setQuantity(dishId, next)
}

function removeItem(dishId) {
  cart.remove(dishId)
}

function goCheckout() {
  if (cart.isEmpty) {
    toast('购物车是空的')
    return
  }
  showCart.value = false
  uni.navigateTo({ url: '/pages/checkout/index' })
}

onLoad(async (options) => {
  const shopId = options?.id
  if (!shopId) {
    toast('缺少店铺参数')
    return
  }
  if (!(await requireSession())) return
  loadMenu(shopId)
})
</script>

<template>
  <view class="page">
    <!-- 骨架 -->
    <view v-if="!menu && loading" class="sk-wrap">
      <view class="sk-block" />
      <view class="sk-block sk-chip" />
      <view class="sk-block sk-dish" />
      <view class="sk-block sk-dish" />
    </view>

    <view v-else-if="shop" class="menu-wrap">
      <view class="shop-header">
        <view class="shop-head-row">
          <view class="shop-thumb">
            <image v-if="shop.logo" class="thumb-img" :src="shop.logo" mode="aspectFill" />
            <text v-else class="thumb-text">{{ shop.name.slice(0, 1) }}</text>
          </view>
          <view class="shop-head-main">
            <text class="crumb">{{ shop.restaurantName }}</text>
            <text class="page-title">{{ shop.name }}</text>
            <text class="page-subtitle">{{ shop.description || '暂无简介' }}</text>
          </view>
        </view>
        <view class="shop-side">
          <text class="shop-tag" :class="{ off: !shop.orderable }">
            {{ shop.orderable ? '营业中' : '休息中' }}
          </text>
          <text class="muted">营业 {{ shop.businessHours || '未设置' }}</text>
        </view>
      </view>

      <view class="menu-search">
        <input
          v-model="keyword"
          class="search-input"
          type="text"
          placeholder="搜索餐品"
          placeholder-class="field-ph"
          confirm-type="search"
        />
        <text v-if="keyword" class="search-clear" @click="keyword = ''">×</text>
      </view>

      <scroll-view class="category-bar" scroll-x :show-scrollbar="false">
        <view class="cat-row">
          <view
            class="cat-chip"
            :class="{ active: activeCategory === 'all' }"
            @click="activeCategory = 'all'"
          >
            全部
          </view>
          <view
            v-for="cat in menu.categories"
            :key="cat.id"
            class="cat-chip"
            :class="{ active: String(activeCategory) === String(cat.id) }"
            @click="activeCategory = cat.id"
          >
            {{ cat.name }}
          </view>
        </view>
      </scroll-view>

      <view v-if="menu.dishes.length === 0" class="empty-block">这家店还没有上架餐品</view>

      <view v-else-if="visibleDishes.length === 0" class="empty-block">
        没有匹配「{{ keyword.trim() }}」的餐品
      </view>

      <view v-else class="dish-list">
        <view v-for="dish in visibleDishes" :key="dish.id" class="dish-row">
          <view class="dish-thumb">
            <image v-if="dish.image" class="thumb-img" :src="dish.image" mode="aspectFill" />
            <text v-else class="thumb-text">{{ dish.name.slice(0, 1) }}</text>
          </view>
          <view class="dish-body">
            <view class="dish-head">
              <text class="dish-name">{{ dish.name }}</text>
              <text class="price">¥{{ Number(dish.price).toFixed(2) }}</text>
            </view>
            <text class="dish-desc">{{ dish.description || '暂无描述' }}</text>
            <view class="dish-foot">
              <text class="dish-stock" :class="{ soldout: dish.stock <= 0 }">
                {{ dish.stock > 0 ? `库存 ${dish.stock}` : '已售罄' }}
              </text>
              <view class="stepper">
                <view
                  v-if="cartQuantity(dish.id) > 0"
                  class="step-btn"
                  @click="changeQuantity(dish.id, -1)"
                >
                  −
                </view>
                <text v-if="cartQuantity(dish.id) > 0" class="step-num">
                  {{ cartQuantity(dish.id) }}
                </text>
                <view
                  class="step-btn add"
                  :class="{ disabled: dish.stock <= 0 || !shop.orderable }"
                  @click="addToCart(dish)"
                >
                  +
                </view>
              </view>
            </view>
          </view>
        </view>
      </view>

      <!-- 底部购物车条 -->
      <view class="cart-bar" v-if="!cart.isEmpty">
        <view class="cart-bar-info" @click="showCart = true">
          <view class="cart-icon">
            <text class="cart-count">{{ cart.count }}</text>
          </view>
          <text class="cart-total">¥{{ cart.total.toFixed(2) }}</text>
        </view>
        <button class="btn-primary cart-bar-btn" @click="goCheckout">去结算</button>
      </view>

      <!-- 购物车明细抽屉 -->
      <view v-if="showCart" class="mask" @click="showCart = false">
        <view class="drawer" @click.stop>
          <view class="drawer-head">
            <text class="drawer-title">{{ cart.shopName }}</text>
            <text class="drawer-close" @click="showCart = false">×</text>
          </view>
          <scroll-view class="drawer-body" scroll-y>
            <view v-for="item in cart.items" :key="item.dishId" class="cart-item">
              <text class="cart-item-name">{{ item.name }}</text>
              <text class="cart-item-price">¥{{ Number(item.price).toFixed(2) }}</text>
              <view class="stepper">
                <view class="step-btn" @click="changeQuantity(item.dishId, -1)">−</view>
                <text class="step-num">{{ item.quantity }}</text>
                <view class="step-btn add" @click="changeQuantity(item.dishId, 1)">+</view>
              </view>
              <text class="cart-item-del" @click="removeItem(item.dishId)">删除</text>
            </view>
          </scroll-view>
          <view class="drawer-foot">
            <text class="drawer-total">合计 ¥{{ cart.total.toFixed(2) }}</text>
            <button class="btn-primary drawer-btn" @click="goCheckout">去结算</button>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 160rpx;
}

.sk-wrap {
  padding: 32rpx;
}

.sk-block {
  height: 120rpx;
  background: #e9ebef;
  border-radius: 16rpx;
  margin-bottom: 24rpx;
}

.sk-chip {
  height: 72rpx;
}

.sk-dish {
  height: 200rpx;
}

.shop-header {
  background: #ffffff;
  padding: 32rpx;
}

.shop-head-row {
  display: flex;
}

.shop-thumb {
  width: 96rpx;
  height: 96rpx;
  border-radius: 18rpx;
  overflow: hidden;
  background: #eef4ff;
  margin-right: 24rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.thumb-img {
  width: 96rpx;
  height: 96rpx;
}

.thumb-text {
  font-size: 38rpx;
  color: #2f6fed;
  font-weight: 500;
}

.shop-head-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.crumb {
  font-size: 22rpx;
  color: #8a8f99;
}

.page-title {
  font-size: 34rpx;
  font-weight: 500;
  color: #1f2329;
  margin-top: 6rpx;
}

.page-subtitle {
  font-size: 24rpx;
  color: #8a8f99;
  margin-top: 6rpx;
}

.shop-side {
  display: flex;
  align-items: center;
  margin-top: 24rpx;
}

.shop-tag {
  padding: 4rpx 16rpx;
  border-radius: 8rpx;
  background: #e8f6f0;
  color: #0f6e56;
  font-size: 22rpx;
  margin-right: 16rpx;
}

.shop-tag.off {
  background: #f2f3f5;
  color: #8a8f99;
}

.menu-search {
  position: relative;
  padding: 24rpx 32rpx 12rpx;
}

.search-input {
  height: 72rpx;
  background: #ffffff;
  border-radius: 36rpx;
  padding: 0 64rpx 0 28rpx;
  font-size: 28rpx;
  color: #1f2329;
}

.field-ph {
  color: #b5b8bf;
}

.search-clear {
  position: absolute;
  right: 48rpx;
  top: 36rpx;
  width: 48rpx;
  height: 48rpx;
  line-height: 44rpx;
  text-align: center;
  border-radius: 50%;
  background: #c9cdd4;
  color: #ffffff;
  font-size: 30rpx;
}

.category-bar {
  width: 100%;
  white-space: nowrap;
  padding: 12rpx 0 8rpx;
}

.cat-row {
  display: inline-flex;
  padding: 8rpx 32rpx;
}

.cat-chip {
  flex-shrink: 0;
  padding: 12rpx 28rpx;
  margin-right: 16rpx;
  border-radius: 32rpx;
  background: #ffffff;
  border: 1rpx solid #e5e6eb;
  font-size: 26rpx;
  color: #4e5969;
}

.cat-chip.active {
  background: #2f6fed;
  border-color: #2f6fed;
  color: #ffffff;
}

.dish-list {
  padding: 16rpx 32rpx 0;
}

.dish-row {
  display: flex;
  background: #ffffff;
  border-radius: 20rpx;
  padding: 24rpx;
  margin-bottom: 20rpx;
}

.dish-thumb {
  width: 140rpx;
  height: 140rpx;
  border-radius: 14rpx;
  overflow: hidden;
  background: #f2f3f5;
  margin-right: 24rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.dish-thumb .thumb-img {
  width: 140rpx;
  height: 140rpx;
}

.dish-thumb .thumb-text {
  font-size: 48rpx;
}

.dish-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.dish-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.dish-name {
  font-size: 30rpx;
  color: #1f2329;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  margin-right: 12rpx;
}

.dish-desc {
  font-size: 22rpx;
  color: #8a8f99;
  margin-top: 8rpx;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dish-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: auto;
  padding-top: 16rpx;
}

.dish-stock {
  font-size: 22rpx;
  color: #8a8f99;
}

.dish-stock.soldout {
  color: #d9480f;
}

/* 数量步进器 */
.stepper {
  display: flex;
  align-items: center;
}

.step-btn {
  width: 52rpx;
  height: 52rpx;
  line-height: 48rpx;
  text-align: center;
  border-radius: 26rpx;
  border: 1rpx solid #dcdfe6;
  color: #4e5969;
  font-size: 30rpx;
}

.step-btn.add {
  background: #2f6fed;
  border-color: #2f6fed;
  color: #ffffff;
}

.step-btn.disabled {
  opacity: 0.4;
}

.step-num {
  min-width: 56rpx;
  text-align: center;
  font-size: 28rpx;
  color: #1f2329;
}

/* 底部购物车条 */
.cart-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  height: 112rpx;
  background: #1f2329;
  display: flex;
  align-items: center;
  padding: 0 24rpx;
  z-index: 20;
}

.cart-bar-info {
  flex: 1;
  display: flex;
  align-items: center;
}

.cart-icon {
  width: 72rpx;
  height: 72rpx;
  border-radius: 50%;
  background: #2f6fed;
  margin-right: 20rpx;
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
}

.cart-count {
  color: #ffffff;
  font-size: 28rpx;
  font-weight: 500;
}

.cart-total {
  color: #ffffff;
  font-size: 32rpx;
  font-weight: 500;
}

.cart-bar-btn {
  width: 220rpx;
  line-height: 76rpx;
  font-size: 28rpx;
}

/* 购物车抽屉 */
.mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.45);
  z-index: 30;
  display: flex;
  align-items: flex-end;
}

.drawer {
  width: 100%;
  max-height: 70vh;
  background: #ffffff;
  border-radius: 24rpx 24rpx 0 0;
  padding: 24rpx 32rpx 32rpx;
  display: flex;
  flex-direction: column;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 20rpx;
  border-bottom: 1rpx solid #f0f1f3;
}

.drawer-title {
  font-size: 30rpx;
  font-weight: 500;
  color: #1f2329;
}

.drawer-close {
  font-size: 40rpx;
  color: #8a8f99;
  line-height: 1;
  padding: 0 8rpx;
}

.drawer-body {
  flex: 1;
  max-height: 46vh;
}

.cart-item {
  display: flex;
  align-items: center;
  padding: 20rpx 0;
  border-bottom: 1rpx solid #f5f6f8;
}

.cart-item-name {
  flex: 1;
  min-width: 0;
  font-size: 28rpx;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cart-item-price {
  font-size: 26rpx;
  color: #d9480f;
  margin: 0 20rpx;
}

.cart-item-del {
  font-size: 24rpx;
  color: #8a8f99;
  margin-left: 20rpx;
}

.drawer-foot {
  display: flex;
  align-items: center;
  padding-top: 24rpx;
}

.drawer-total {
  flex: 1;
  font-size: 32rpx;
  font-weight: 500;
  color: #1f2329;
}

.drawer-btn {
  width: 220rpx;
  line-height: 76rpx;
  font-size: 28rpx;
}

.empty-block {
  text-align: center;
  color: #8a8f99;
  font-size: 26rpx;
  padding: 80rpx 32rpx;
}
</style>
