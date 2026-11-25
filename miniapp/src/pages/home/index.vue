<script setup>
import { computed, ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { catalogApi } from '../../api'
import { requireSession } from '../../utils/session'

const restaurants = ref([])
const shops = ref([])
const activeRestaurant = ref(null)
const loading = ref(false)
const initialized = ref(false)
const keyword = ref('')

const activeName = computed(
  () => restaurants.value.find((r) => r.id === activeRestaurant.value)?.name || '全部餐厅'
)

const filteredShops = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) return shops.value
  return shops.value.filter(
    (shop) => shop.name.includes(kw) || (shop.description || '').includes(kw)
  )
})

const emptyText = computed(() =>
  keyword.value.trim()
    ? `没有匹配「${keyword.value.trim()}」的档口`
    : '这家餐厅暂时没有上架的档口'
)

function footLabel(shop) {
  if (!shop.onShelf) return '暂未开放'
  if (!shop.orderable) return '休息中'
  return '去点餐 >'
}

async function loadRestaurants() {
  try {
    restaurants.value = await catalogApi.restaurants()
    if (restaurants.value.length > 0) {
      activeRestaurant.value = restaurants.value[0].id
      await loadShops(activeRestaurant.value)
    }
  } catch (error) {
    uni.showToast({ title: error.message, icon: 'none' })
  } finally {
    initialized.value = true
  }
}

async function loadShops(restaurantId) {
  loading.value = true
  try {
    shops.value = await catalogApi.shops(restaurantId)
  } catch (error) {
    uni.showToast({ title: error.message, icon: 'none' })
    shops.value = []
  } finally {
    loading.value = false
  }
}

async function selectRestaurant(id) {
  if (activeRestaurant.value === id) return
  activeRestaurant.value = id
  keyword.value = ''
  await loadShops(id)
  uni.pageScrollTo({ scrollTop: 0, duration: 200 })
}

function openShop(shop) {
  if (!shop.onShelf) {
    uni.showToast({ title: '这家档口暂未开放', icon: 'none' })
    return
  }
  if (!shop.orderable) {
    uni.showToast({
      title: shop.businessHours
        ? `${shop.name} 休息中，营业时间 ${shop.businessHours}`
        : `${shop.name} 当前休息中`,
      icon: 'none',
      duration: 2500
    })
    return
  }
  uni.navigateTo({ url: `/pages/shop-menu/index?id=${shop.id}` })
}

onPullDownRefresh(async () => {
  await loadRestaurants()
  uni.stopPullDownRefresh()
})

onShow(async () => {
  // 必须 await：冷启动时刷新令牌换访问令牌还没回来，直接读 isLoggedIn 会把已登录用户踢走
  if (!(await requireSession())) return
  if (!initialized.value) {
    loadRestaurants()
  }
})
</script>

<template>
  <view class="page">
    <view class="page-header">
      <text class="page-title">今天吃点什么</text>
      <text class="page-subtitle">
        {{ initialized ? `共 ${restaurants.length} 家餐厅` : '正在加载餐厅…' }}
      </text>
    </view>

    <!-- 首次加载：骨架屏 -->
    <view v-if="!initialized" class="sk-wrap">
      <view class="sk-block" />
      <view class="sk-block sk-card" />
      <view class="sk-block sk-card" />
    </view>

    <view v-else-if="restaurants.length === 0" class="empty-block">暂无可点餐的餐厅</view>

    <view v-else class="catalog">
      <!-- 顶部横向滚动的餐厅切换（移动端替代 Web 的左列） -->
      <scroll-view class="rail-scroll" scroll-x :show-scrollbar="false">
        <view class="rail">
          <view
            v-for="item in restaurants"
            :key="item.id"
            class="rail-item"
            :class="{ active: activeRestaurant === item.id }"
            @click="selectRestaurant(item.id)"
          >
            <view class="rail-head">
              <text v-if="item.teacherOnly" class="rail-badge">教</text>
              <text class="rail-name">{{ item.name }}</text>
            </view>
            <text class="rail-loc">{{ item.location || '校内' }}</text>
          </view>
        </view>
      </scroll-view>

      <view class="pane-head">
        <view class="pane-head-main">
          <text class="pane-title">{{ activeName }}</text>
          <text class="pane-count">{{ filteredShops.length }} 家档口</text>
        </view>
      </view>

      <view class="search-wrap">
        <input
          v-model="keyword"
          class="search-input"
          type="text"
          placeholder="搜档口"
          placeholder-class="field-ph"
          confirm-type="search"
        />
        <text v-if="keyword" class="search-clear" @click="keyword = ''">×</text>
      </view>

      <view v-if="loading" class="empty-block">加载中…</view>

      <view v-else-if="filteredShops.length === 0" class="empty-block">
        {{ emptyText }}
      </view>

      <view v-else class="shop-list">
        <view
          v-for="shop in filteredShops"
          :key="shop.id"
          class="shop-card"
          :class="{ closed: !shop.orderable }"
          @click="openShop(shop)"
        >
          <view class="shop-top">
            <view class="shop-thumb">
              <image v-if="shop.logo" class="thumb-img" :src="shop.logo" mode="aspectFill" />
              <text v-else class="thumb-text">{{ shop.name.slice(0, 1) }}</text>
            </view>
            <view class="shop-head-text">
              <text class="shop-name">{{ shop.name }}</text>
              <text class="shop-hours">营业 {{ shop.businessHours || '未设置' }}</text>
            </view>
            <text class="shop-tag" :class="{ off: !shop.orderable }">
              {{ shop.orderable ? '营业中' : '休息中' }}
            </text>
          </view>

          <text class="shop-desc">{{ shop.description || '暂无简介' }}</text>

          <view class="shop-foot">
            <text class="shop-phone">{{ shop.phone || '' }}</text>
            <text class="go" :class="{ disabled: !shop.orderable }">{{ footLabel(shop) }}</text>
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

/* 骨架屏 */
.sk-wrap {
  padding: 16rpx 32rpx;
}

.sk-block {
  height: 120rpx;
  background: #e9ebef;
  border-radius: 16rpx;
  margin-bottom: 24rpx;
}

.sk-card {
  height: 220rpx;
}

/* 餐厅横向切换 */
.rail-scroll {
  width: 100%;
  white-space: nowrap;
  margin-bottom: 20rpx;
}

.rail {
  display: inline-flex;
  padding: 8rpx 32rpx;
}

.rail-item {
  display: inline-flex;
  flex-direction: column;
  width: 220rpx;
  padding: 18rpx 20rpx;
  margin-right: 16rpx;
  background: #ffffff;
  border: 1rpx solid #e5e6eb;
  border-radius: 16rpx;
  flex-shrink: 0;
}

.rail-item.active {
  background: #eef4ff;
  border-color: #2f6fed;
}

/* 名称行：徽标固定不缩，名称占剩余空间并自行省略 */
.rail-head {
  display: flex;
  align-items: center;
}

.rail-badge {
  flex-shrink: 0;
  width: 32rpx;
  height: 32rpx;
  line-height: 32rpx;
  text-align: center;
  border-radius: 6rpx;
  background: #2f9e6e;
  color: #ffffff;
  font-size: 20rpx;
  margin-right: 8rpx;
}

.rail-name {
  flex: 1;
  min-width: 0;
  font-size: 28rpx;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rail-item.active .rail-name {
  color: #2f6fed;
  font-weight: 500;
}

.rail-loc {
  font-size: 22rpx;
  color: #8a8f99;
  margin-top: 6rpx;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 档口区 */
.pane-head {
  display: flex;
  align-items: baseline;
  padding: 0 32rpx 16rpx;
}

.pane-head-main {
  display: flex;
  align-items: baseline;
}

.pane-title {
  font-size: 32rpx;
  font-weight: 500;
  color: #1f2329;
}

.pane-count {
  font-size: 24rpx;
  color: #8a8f99;
  margin-left: 16rpx;
}

.search-wrap {
  position: relative;
  padding: 0 32rpx 20rpx;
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
  top: 12rpx;
  width: 48rpx;
  height: 48rpx;
  line-height: 44rpx;
  text-align: center;
  border-radius: 50%;
  background: #c9cdd4;
  color: #ffffff;
  font-size: 30rpx;
}

.shop-list {
  padding: 0 32rpx;
}

.shop-card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 28rpx;
  margin-bottom: 20rpx;
}

.shop-card.closed {
  opacity: 0.72;
}

.shop-top {
  display: flex;
  align-items: center;
}

.shop-thumb {
  width: 80rpx;
  height: 80rpx;
  border-radius: 14rpx;
  overflow: hidden;
  background: #eef4ff;
  margin-right: 20rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.thumb-img {
  width: 80rpx;
  height: 80rpx;
}

.thumb-text {
  font-size: 32rpx;
  color: #2f6fed;
  font-weight: 500;
}

.shop-head-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.shop-name {
  font-size: 30rpx;
  color: #1f2329;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.shop-hours {
  font-size: 22rpx;
  color: #8a8f99;
  margin-top: 4rpx;
}

.shop-tag {
  flex-shrink: 0;
  margin-left: 16rpx;
  padding: 4rpx 14rpx;
  border-radius: 8rpx;
  background: #e8f6f0;
  color: #0f6e56;
  font-size: 22rpx;
}

.shop-tag.off {
  background: #f2f3f5;
  color: #8a8f99;
}

.shop-desc {
  display: block;
  font-size: 24rpx;
  color: #4e5969;
  line-height: 1.6;
  margin-top: 18rpx;
}

.shop-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 18rpx;
}

.shop-phone {
  font-size: 22rpx;
  color: #8a8f99;
}

.go {
  font-size: 26rpx;
  color: #2f6fed;
}

.go.disabled {
  color: #b5b8bf;
}

.empty-block {
  text-align: center;
  color: #8a8f99;
  font-size: 26rpx;
  padding: 80rpx 32rpx;
}
</style>
