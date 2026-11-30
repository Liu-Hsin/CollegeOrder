import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/Login.vue'),
    meta: { public: true, title: '登录' }
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('../views/Register.vue'),
    meta: { public: true, title: '注册' }
  },
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        name: 'home',
        component: () => import('../views/student/Home.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '点餐' }
      },
      {
        path: 'shops/:id',
        name: 'shop-menu',
        component: () => import('../views/student/ShopMenu.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '店铺菜单', hideTabBar: true }
      },
      {
        path: 'checkout',
        name: 'checkout',
        component: () => import('../views/student/Checkout.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '确认订单', hideTabBar: true }
      },
      {
        path: 'orders',
        name: 'my-orders',
        component: () => import('../views/student/MyOrders.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '我的订单' }
      },
      {
        path: 'orders/:id',
        name: 'order-detail',
        component: () => import('../views/student/OrderDetail.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '订单详情', hideTabBar: true }
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('../views/student/Profile.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '个人信息' }
      },
      {
        path: 'addresses',
        name: 'addresses',
        component: () => import('../views/student/Addresses.vue'),
        meta: { roles: ['STUDENT', 'TEACHER'], title: '地址管理' }
      },

      {
        path: 'merchant',
        name: 'merchant-dashboard',
        component: () => import('../views/merchant/Dashboard.vue'),
        meta: { roles: ['MERCHANT'], title: '店铺概览' }
      },
      {
        path: 'merchant/orders',
        name: 'merchant-orders',
        component: () => import('../views/merchant/Orders.vue'),
        meta: { roles: ['MERCHANT'], title: '订单管理' }
      },
      {
        path: 'merchant/dishes',
        name: 'merchant-dishes',
        component: () => import('../views/merchant/Dishes.vue'),
        meta: { roles: ['MERCHANT'], title: '餐品管理' }
      },
      {
        path: 'merchant/settings',
        name: 'merchant-settings',
        component: () => import('../views/merchant/ShopSettings.vue'),
        meta: { roles: ['MERCHANT'], title: '店铺设置' }
      },
      {
        path: 'merchant/profile',
        name: 'merchant-profile',
        component: () => import('../views/merchant/Profile.vue'),
        meta: { roles: ['MERCHANT'], title: '账号安全' }
      },

      {
        path: 'admin/restaurants',
        name: 'admin-restaurants',
        component: () => import('../views/admin/Restaurants.vue'),
        meta: { roles: ['ADMIN'], title: '餐厅管理' }
      },
      {
        path: 'admin/shops',
        name: 'admin-shops',
        component: () => import('../views/admin/Shops.vue'),
        meta: { roles: ['ADMIN'], title: '店铺审核' }
      },
      {
        path: 'admin/accounts',
        name: 'admin-accounts',
        component: () => import('../views/admin/Accounts.vue'),
        meta: { roles: ['ADMIN'], title: '账号管理' }
      },
      {
        path: 'admin/settings',
        name: 'admin-settings',
        component: () => import('../views/admin/Settings.vue'),
        meta: { roles: ['ADMIN'], title: '系统管理' }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()

  if (!auth.bootstrapped) {
    await auth.bootstrap()
  }

  if (to.meta.public) {
    return auth.isLoggedIn ? auth.homePath : true
  }

  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const allowed = to.meta.roles
  if (allowed && !allowed.includes(auth.role)) {
    return auth.homePath
  }

  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 校园订餐` : '校园订餐'
})

export default router
