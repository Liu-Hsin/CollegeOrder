<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import {
  Food,
  Tickets,
  Location,
  User,
  Odometer,
  Dish,
  Setting,
  OfficeBuilding,
  Shop,
  UserFilled,
  ShoppingCart,
  SwitchButton,
  Tools
} from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'
import { useCartStore } from '../stores/cart'
import { ROLE_LABELS, ROLE_TAG_TYPES } from '../utils/roles'

const auth = useAuthStore()
const cart = useCartStore()
const route = useRoute()
const router = useRouter()

const menus = computed(() => {
  if (auth.role === 'MERCHANT') {
    return [
      { index: '/merchant', label: '店铺概览', short: '概览', icon: Odometer },
      { index: '/merchant/orders', label: '订单管理', short: '订单', icon: Tickets },
      { index: '/merchant/dishes', label: '餐品管理', short: '餐品', icon: Dish },
      { index: '/merchant/settings', label: '店铺设置', short: '设置', icon: Setting },
      { index: '/merchant/profile', label: '账号安全', short: '账号', icon: User }
    ]
  }
  if (auth.role === 'ADMIN') {
    return [
      { index: '/admin/restaurants', label: '餐厅管理', short: '餐厅', icon: OfficeBuilding },
      { index: '/admin/shops', label: '店铺审核', short: '店铺', icon: Shop },
      { index: '/admin/accounts', label: '账号管理', short: '账号', icon: UserFilled },
      { index: '/admin/settings', label: '系统管理', short: '系统', icon: Tools }
    ]
  }
  return [
    { index: '/', label: '点餐', short: '点餐', icon: Food },
    { index: '/orders', label: '我的订单', short: '订单', icon: Tickets },
    { index: '/addresses', label: '地址管理', short: '地址', icon: Location },
    { index: '/profile', label: '个人信息', short: '我的', icon: User }
  ]
})

const activeMenu = computed(() => {
  const path = route.path
  const exact = menus.value.find((m) => m.index === path)
  if (exact) return exact.index
  const prefix = menus.value
    .filter((m) => m.index !== '/' && path.startsWith(m.index))
    .sort((a, b) => b.index.length - a.index.length)[0]
  return prefix ? prefix.index : '/'
})

const isCustomer = computed(() => ['STUDENT', 'TEACHER'].includes(auth.role))

/** 店铺菜单、确认订单页自带底部操作栏，此时让底部导航让位，腾出屏幕空间 */
const hideTabBar = computed(() => route.meta.hideTabBar === true)

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '提示', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await auth.logout()
  cart.clear()
  router.replace('/login')
}
</script>

<template>
  <div class="shell">
    <header class="shell-header">
      <div class="brand" @click="router.push(auth.homePath)">
        <span class="brand-mark">校</span>
        <span class="brand-name">校园订餐</span>
      </div>

      <nav class="nav">
        <router-link
          v-for="item in menus"
          :key="item.index"
          :to="item.index"
          class="nav-link"
          :class="{ active: activeMenu === item.index }"
        >
          {{ item.label }}
        </router-link>
      </nav>

      <div class="header-right">
        <router-link v-if="isCustomer" to="/checkout" class="cart-entry">
          <el-icon :size="20"><ShoppingCart /></el-icon>
          <span v-if="cart.count > 0" class="cart-badge">{{ cart.count }}</span>
        </router-link>

        <el-tag
          :type="ROLE_TAG_TYPES[auth.role] || 'info'"
          size="small"
          effect="light"
          class="role-tag"
        >
          {{ ROLE_LABELS[auth.role] || auth.role }}
        </el-tag>
        <span class="user-name">{{ auth.displayName }}</span>
        <el-button text :icon="SwitchButton" class="logout-btn" @click="handleLogout">
          <span class="logout-text">退出</span>
        </el-button>
      </div>
    </header>

    <main class="shell-main" :class="{ 'no-tabbar': hideTabBar }">
      <router-view v-slot="{ Component }">
        <transition name="fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>

    <!-- 移动端底部导航：桌面隐藏 -->
    <nav v-if="!hideTabBar" class="tabbar">
      <router-link
        v-for="item in menus"
        :key="item.index"
        :to="item.index"
        class="tabbar-item"
        :class="{ active: activeMenu === item.index }"
      >
        <el-icon :size="21"><component :is="item.icon" /></el-icon>
        <span class="tabbar-label">{{ item.short }}</span>
      </router-link>
    </nav>
  </div>
</template>

<style scoped>
.shell {
  min-height: 100%;
  display: flex;
  flex-direction: column;
}

.shell-header {
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 0 24px;
  height: var(--header-h);
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-line);
  position: sticky;
  top: 0;
  z-index: 20;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  flex-shrink: 0;
}

.brand-mark {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  background: var(--color-brand);
  color: #fff;
  display: grid;
  place-items: center;
  font-size: 15px;
  font-weight: 600;
}

.brand-name {
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.nav {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
  overflow-x: auto;
  scrollbar-width: none;
}

.nav::-webkit-scrollbar {
  display: none;
}

.nav-link {
  padding: 7px 14px;
  border-radius: 8px;
  font-size: 14px;
  color: var(--color-muted);
  white-space: nowrap;
  transition: background 0.15s, color 0.15s;
}

.nav-link:hover {
  background: var(--color-brand-soft);
  color: var(--color-brand);
}

.nav-link.active {
  background: var(--color-brand-soft);
  color: var(--color-brand);
  font-weight: 500;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.user-name {
  font-size: 14px;
  color: var(--color-ink);
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cart-entry {
  position: relative;
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 8px;
  color: var(--color-ink);
}

.cart-entry:hover {
  background: var(--color-brand-soft);
  color: var(--color-brand);
}

.cart-badge {
  position: absolute;
  top: 0;
  right: 0;
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: 9px;
  background: var(--color-brand);
  color: #fff;
  font-size: 11px;
  line-height: 17px;
  text-align: center;
}

.shell-main {
  flex: 1;
}

/* 底部导航默认隐藏，仅移动端出现 */
.tabbar {
  display: none;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.15s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

@media (max-width: 860px) {
  .shell-header {
    gap: 12px;
    padding: 0 12px;
  }

  .brand-name,
  .user-name {
    display: none;
  }

  .nav-link {
    padding: 6px 10px;
    font-size: 13px;
  }
}

/* ============ 移动端：顶部精简 + 底部 TabBar ============ */
@media (max-width: 767px) {
  .shell-header {
    height: calc(var(--header-h-mobile) + var(--safe-top));
    padding: var(--safe-top) 12px 0;
    gap: 8px;
  }

  .brand-name {
    display: block;
    font-size: 14px;
  }

  /* 顶部横向导航让位给底部 TabBar */
  .nav {
    display: none;
  }

  .header-right {
    margin-left: auto;
    gap: 4px;
  }

  .role-tag {
    display: none;
  }

  .user-name {
    display: none;
  }

  .logout-btn {
    padding: 8px;
  }

  .logout-text {
    display: none;
  }

  .shell-main {
    /* 给固定底栏留出空间，避免最后一项内容被遮住 */
    padding-bottom: calc(var(--tabbar-h) + var(--safe-bottom));
  }

  .shell-main.no-tabbar {
    padding-bottom: 0;
  }

  .tabbar {
    display: flex;
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 40;
    height: calc(var(--tabbar-h) + var(--safe-bottom));
    padding-bottom: var(--safe-bottom);
    background: var(--color-surface);
    border-top: 1px solid var(--color-line);
    box-shadow: 0 -1px 8px rgba(60, 40, 25, 0.04);
  }

  .tabbar-item {
    flex: 1;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 3px;
    color: var(--color-muted);
    transition: color 0.15s;
  }

  .tabbar-item.active {
    color: var(--color-brand);
    font-weight: 500;
  }

  .tabbar-label {
    font-size: 11px;
    line-height: 1;
  }
}
</style>
