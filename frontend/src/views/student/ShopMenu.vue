<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, ShoppingCart } from '@element-plus/icons-vue'
import { catalogApi } from '../../api'
import { useCartStore } from '../../stores/cart'
import { useIsMobile } from '../../composables/useIsMobile'
import CartPanel from '../../components/CartPanel.vue'
import EntityThumb from '../../components/EntityThumb.vue'

const route = useRoute()
const router = useRouter()
const cart = useCartStore()
const isMobile = useIsMobile()

const menu = ref(null)
const loading = ref(false)
const activeCategory = ref('all')
const cartDrawer = ref(false)

const shop = computed(() => menu.value?.shop || null)

const groupedDishes = computed(() => {
  const dishes = menu.value?.dishes || []
  if (activeCategory.value === 'all') return dishes
  return dishes.filter((d) => String(d.categoryId) === String(activeCategory.value))
})

const cartQuantity = (dishId) => {
  const item = cart.items.find((i) => i.dishId === dishId)
  return item ? item.quantity : 0
}

/** 搜餐品：在本店范围内按名称/描述过滤，不打断分类选择 */
const keyword = ref('')
const visibleDishes = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) return groupedDishes.value
  return groupedDishes.value.filter(
    (dish) => dish.name.includes(kw) || (dish.description || '').includes(kw)
  )
})

async function loadMenu() {
  loading.value = true
  try {
    menu.value = await catalogApi.menu(route.params.id)
  } catch (error) {
    ElMessage.error(error.message)
    menu.value = null
  } finally {
    loading.value = false
  }
}

async function addToCart(dish) {
  if (!shop.value.orderable) {
    ElMessage.warning('店铺当前休息中，暂时无法下单')
    return
  }
  if (dish.stock <= 0) {
    ElMessage.warning('该餐品已售罄')
    return
  }

  const ok = cart.add(shop.value, dish)
  if (!ok) {
    try {
      await ElMessageBox.confirm(
        `购物车里已有「${cart.shopName}」的餐品，一次只能在一个店铺下单。是否清空并添加当前餐品？`,
        '切换店铺',
        { confirmButtonText: '清空并添加', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
    cart.clear()
    cart.add(shop.value, dish)
  }
  ElMessage.success(`已加入购物车：${dish.name}`)
}

function goCheckout() {
  if (cart.isEmpty) {
    ElMessage.warning('购物车是空的')
    return
  }
  cartDrawer.value = false
  router.push('/checkout')
}

onMounted(loadMenu)
</script>

<template>
  <div class="page" :class="{ 'page-mobile': isMobile }">
    <!-- 首次加载骨架：菜单没回来之前不显示空壳页头 -->
    <div v-if="!menu && loading" class="menu-skeleton">
      <div class="sk-head" />
      <div class="sk-chips">
        <div v-for="i in 4" :key="i" class="sk-chip" />
      </div>
      <div v-for="i in 4" :key="i" class="sk-dish" />
    </div>

    <div v-else-if="shop" class="menu-wrap" :class="{ 'is-mobile': isMobile }">
      <div class="menu-main">
        <div class="shop-header">
          <div class="shop-head-row">
            <EntityThumb
              :src="shop.logo"
              :name="shop.name"
              :size="isMobile ? 44 : 56"
              :radius="12"
            />
            <div class="shop-head-main">
              <div class="crumb">
                <router-link to="/" class="crumb-link">点餐</router-link>
                <span>/</span>
                <span>{{ shop.restaurantName }}</span>
              </div>
              <h1 class="page-title">{{ shop.name }}</h1>
              <p class="page-subtitle">{{ shop.description || '暂无简介' }}</p>
            </div>
          </div>
          <div class="shop-side">
            <el-tag :type="shop.orderable ? 'success' : 'info'" effect="light">
              {{ shop.orderable ? '营业中' : '休息中' }}
            </el-tag>
            <span class="muted">营业 {{ shop.businessHours || '未设置' }}</span>
          </div>
        </div>

        <div class="menu-search">
          <el-input
            v-model="keyword"
            placeholder="搜索餐品"
            clearable
            :prefix-icon="Search"
          />
        </div>

        <div class="category-bar scroll-x">
          <button
            class="cat-chip"
            :class="{ active: activeCategory === 'all' }"
            @click="activeCategory = 'all'"
          >
            全部
          </button>
          <button
            v-for="cat in menu.categories"
            :key="cat.id"
            class="cat-chip"
            :class="{ active: String(activeCategory) === String(cat.id) }"
            @click="activeCategory = cat.id"
          >
            {{ cat.name }}
          </button>
        </div>

        <div v-if="menu.dishes.length === 0" class="empty-block">这家店还没有上架餐品</div>

        <div v-else-if="visibleDishes.length === 0" class="empty-block">
          没有匹配「{{ keyword.trim() }}」的餐品
        </div>

        <div v-else class="dish-list">
          <article v-for="dish in visibleDishes" :key="dish.id" class="dish-row">
            <EntityThumb
              :src="dish.image"
              :name="dish.name"
              :size="isMobile ? 46 : 58"
              :radius="isMobile ? 8 : 10"
            />
            <div class="dish-body">
              <div class="dish-head">
                <h3 class="dish-name">{{ dish.name }}</h3>
                <span class="price">¥{{ Number(dish.price).toFixed(2) }}</span>
              </div>
              <p class="dish-desc">{{ dish.description || '暂无描述' }}</p>
              <div class="dish-foot">
                <span class="dish-stock" :class="{ soldout: dish.stock <= 0 }">
                  {{ dish.stock > 0 ? `库存 ${dish.stock}` : '已售罄' }}
                </span>
                <div class="dish-actions">
                  <span v-if="cartQuantity(dish.id) > 0" class="in-cart">
                    已选 {{ cartQuantity(dish.id) }}
                  </span>
                  <el-button
                    type="primary"
                    size="small"
                    :icon="Plus"
                    :disabled="dish.stock <= 0 || !shop.orderable"
                    @click="addToCart(dish)"
                  >
                    加入
                  </el-button>
                </div>
              </div>
            </div>
          </article>
        </div>
      </div>

      <!-- 桌面端：右侧固定购物车面板 -->
      <aside v-if="!isMobile" class="cart-panel">
        <CartPanel :shop="shop" @checkout="goCheckout" />
      </aside>
    </div>

    <div v-else class="empty-block">店铺不存在或已下架</div>

    <!-- 移动端：底部结算栏 -->
    <div v-if="isMobile && shop" class="m-cartbar">
      <button class="m-cart-trigger" :class="{ empty: cart.isEmpty }" @click="cartDrawer = true">
        <el-icon :size="22"><ShoppingCart /></el-icon>
        <span v-if="cart.count > 0" class="m-badge">{{ cart.count }}</span>
      </button>
      <div class="m-bar-info">
        <span class="m-bar-total">¥{{ cart.total.toFixed(2) }}</span>
        <span class="m-bar-hint">{{ cart.isEmpty ? '购物车是空的' : `共 ${cart.count} 件` }}</span>
      </div>
      <el-button
        type="primary"
        class="m-bar-btn"
        :disabled="cart.isEmpty || !shop.orderable"
        @click="goCheckout"
      >
        去结算
      </el-button>
    </div>

    <!-- 移动端：购物车抽屉（从底部滑出） -->
    <el-drawer
      v-if="isMobile && shop"
      v-model="cartDrawer"
      direction="btt"
      size="72%"
      :with-header="false"
      class="m-cart-drawer"
    >
      <CartPanel :shop="shop" @checkout="goCheckout" />
    </el-drawer>
  </div>
</template>

<style scoped>
.menu-wrap {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 24px;
  align-items: start;
}

.menu-wrap.is-mobile {
  grid-template-columns: 1fr;
  gap: 0;
}

.shop-header {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--color-line);
  margin-bottom: 16px;
}

.shop-head-row {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  min-width: 0;
}

.shop-head-main {
  min-width: 0;
}

.crumb {
  font-size: 12px;
  color: var(--color-muted);
  margin-bottom: 8px;
  display: flex;
  gap: 6px;
}

.crumb-link:hover {
  color: var(--color-brand);
}

.shop-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  flex-shrink: 0;
}

.category-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
  padding-bottom: 2px;
}

.menu-search {
  max-width: 280px;
  margin-bottom: 12px;
}

.cat-chip {
  padding: 6px 14px;
  border-radius: 999px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
  font-size: 13px;
  color: var(--color-muted);
  cursor: pointer;
  white-space: nowrap;
}

.cat-chip.active {
  background: var(--color-brand);
  border-color: var(--color-brand);
  color: #fff;
}

.dish-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.dish-row {
  display: flex;
  gap: 14px;
  padding: 14px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 12px;
}

.dish-body {
  flex: 1;
  min-width: 0;
}

.dish-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}

.dish-name {
  font-size: 14px;
  font-weight: 600;
  margin: 0;
}

.dish-desc {
  margin: 4px 0 8px;
  font-size: 12px;
  color: var(--color-muted);
  line-height: 1.5;
}

.dish-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.dish-stock {
  font-size: 12px;
  color: var(--color-muted);
}

.dish-stock.soldout {
  color: #c45656;
}

.dish-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.in-cart {
  font-size: 12px;
  color: var(--color-brand);
}

.cart-panel {
  position: sticky;
  top: 80px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 16px;
}

/* ===== 首次加载骨架 ===== */
.menu-skeleton {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sk-head {
  height: 92px;
  border-radius: 12px;
}

.sk-chips {
  display: flex;
  gap: 8px;
}

.sk-chip {
  width: 68px;
  height: 30px;
  border-radius: 999px;
}

.sk-dish {
  height: 104px;
  border-radius: 12px;
}

.sk-head,
.sk-chip,
.sk-dish {
  background: linear-gradient(90deg, #f2eeea 25%, #f9f6f3 37%, #f2eeea 63%);
  background-size: 400% 100%;
  animation: sk-shimmer 1.4s ease infinite;
}

@keyframes sk-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0 0;
  }
}

/* ===== 移动端底部结算栏 ===== */
.m-cartbar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 35;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px calc(10px + var(--safe-bottom));
  background: var(--color-surface);
  border-top: 1px solid var(--color-line);
  box-shadow: 0 -4px 16px rgba(60, 40, 25, 0.08);
}

.m-cart-trigger {
  position: relative;
  width: 46px;
  height: 46px;
  flex-shrink: 0;
  border-radius: 50%;
  border: none;
  display: grid;
  place-items: center;
  background: var(--color-brand);
  color: #fff;
  cursor: pointer;
}

.m-cart-trigger.empty {
  background: #ddd6cf;
  color: #fff;
}

.m-badge {
  position: absolute;
  top: -4px;
  right: -4px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: #fff;
  color: var(--color-brand);
  border: 1px solid var(--color-brand);
  font-size: 11px;
  line-height: 16px;
  text-align: center;
  font-weight: 600;
}

.m-bar-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.m-bar-total {
  font-size: 18px;
  font-weight: 600;
  color: var(--color-brand);
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}

.m-bar-hint {
  font-size: 11px;
  color: var(--color-muted);
}

.m-bar-btn {
  height: 42px;
  min-width: 96px;
  font-size: 15px;
  border-radius: 21px;
}

/* ===== 移动端布局 ===== */
@media (max-width: 900px) {
  .menu-wrap {
    grid-template-columns: 1fr;
  }

  .cart-panel {
    position: static;
  }
}

@media (max-width: 767px) {
  .page.page-mobile {
    /* 给底部结算栏留出空间 */
    padding: 12px 12px calc(72px + var(--safe-bottom));
  }

  .shop-header {
    flex-direction: column;
    gap: 10px;
    padding-bottom: 12px;
    margin-bottom: 10px;
  }

  .shop-side {
    flex-direction: row;
    align-items: center;
    gap: 8px;
  }

  /* 分类栏吸顶，滚动时始终可切换 */
  .category-bar {
    position: sticky;
    top: calc(var(--header-h-mobile) + var(--safe-top));
    z-index: 10;
    background: var(--color-canvas);
    padding: 8px 0;
    margin: 0 -12px 8px;
    padding-left: 12px;
    padding-right: 12px;
  }

  .dish-row {
    gap: 10px;
    padding: 12px;
    border-radius: 10px;
  }

  .dish-name {
    font-size: 14px;
  }

  .menu-search {
    max-width: none;
    margin-bottom: 10px;
  }

  .dish-list {
    gap: 10px;
  }
}
</style>
