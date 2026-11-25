import http from './client'

export const authApi = {
  register: (payload) => http.post('/auth/register', payload),
  login: (payload) => http.post('/auth/login', payload),
  // 刷新不走这里：必须统一走 client.js 的 refreshSession（单飞 + 跨标签页重试），
  // 直接调接口会在多标签页同时刷新时互踢下线。
  logout: () => http.post('/auth/logout'),
  me: () => http.get('/auth/me')
}

export const configApi = {
  /** 由后端配置决定、前端只负责展示的参数（教师折扣率、库存阈值、预约窗口） */
  appConfig: () => http.get('/public/app-config')
}

export const userApi = {
  profile: () => http.get('/user/profile'),
  updateProfile: (payload) => http.put('/user/profile', payload),
  changePassword: (payload) => http.put('/user/password', payload),

  /** 提交 / 重新提交教师身份认证申请 */
  applyTeacher: (payload) => http.post('/user/teacher-application', payload),

  addresses: () => http.get('/user/addresses'),
  createAddress: (payload) => http.post('/user/addresses', payload),
  updateAddress: (id, payload) => http.put(`/user/addresses/${id}`, payload),
  deleteAddress: (id) => http.delete(`/user/addresses/${id}`),
  setDefaultAddress: (id) => http.put(`/user/addresses/${id}/default`)
}

export const catalogApi = {
  restaurants: () => http.get('/public/restaurants'),
  shops: (restaurantId) => http.get('/public/shops', { params: { restaurantId } }),
  menu: (shopId) => http.get(`/public/shops/${shopId}/menu`)
}

export const orderApi = {
  create: (payload) => http.post('/user/orders', payload),
  list: (page = 1, size = 10) => http.get('/user/orders', { params: { page, size } }),
  detail: (id) => http.get(`/user/orders/${id}`),
  pay: (id) => http.post(`/user/orders/${id}/pay`),
  cancel: (id, reason) => http.post(`/user/orders/${id}/cancel`, { reason })
}

export const merchantApi = {
  myShop: () => http.get('/merchant/shop'),
  createShop: (payload) => http.post('/merchant/shop', payload),
  updateShop: (payload) => http.put('/merchant/shop', payload),
  changeShopStatus: (status) => http.put('/merchant/shop/status', { status }),

  /** 经营看板：days = 1 / 7 / 30 */
  stats: (days = 7) => http.get('/merchant/stats', { params: { days } }),

  dishes: () => http.get('/merchant/dishes'),
  createDish: (payload) => http.post('/merchant/dishes', payload),
  updateDish: (id, payload) => http.put(`/merchant/dishes/${id}`, payload),
  updateStock: (id, stock) => http.put(`/merchant/dishes/${id}/stock`, { stock }),
  updateDishStatus: (id, status) => http.put(`/merchant/dishes/${id}/status`, { status }),
  deleteDish: (id) => http.delete(`/merchant/dishes/${id}`),

  categories: () => http.get('/merchant/categories'),
  createCategory: (payload) => http.post('/merchant/categories', payload),
  deleteCategory: (id) => http.delete(`/merchant/categories/${id}`),

  orders: (status, page = 1, size = 10) =>
    http.get('/merchant/orders', { params: { status: status || undefined, page, size } }),
  acceptOrder: (id) => http.post(`/merchant/orders/${id}/accept`),
  rejectOrder: (id, reason) => http.post(`/merchant/orders/${id}/reject`, { reason }),
  readyOrder: (id) => http.post(`/merchant/orders/${id}/ready`),
  completeOrder: (id) => http.post(`/merchant/orders/${id}/complete`)
}

export const adminApi = {
  restaurants: () => http.get('/admin/restaurants'),
  createRestaurant: (payload) => http.post('/admin/restaurants', payload),
  updateRestaurant: (id, payload) => http.put(`/admin/restaurants/${id}`, payload),
  deleteRestaurant: (id) => http.delete(`/admin/restaurants/${id}`),

  shops: (params = {}) => http.get('/admin/shops', { params: { page: 1, size: 10, ...params } }),
  auditShop: (id, approved, remark) => http.post(`/admin/shops/${id}/audit`, { approved, remark }),
  setShelf: (id, onShelf) => http.put(`/admin/shops/${id}/shelf`, { onShelf }),
  /** 管理员修改店铺资料（改归属餐厅等） */
  updateShop: (id, payload) => http.put(`/admin/shops/${id}`, payload),

  accounts: (params = {}) => http.get('/admin/accounts', { params: { page: 1, size: 10, ...params } }),
  createMerchant: (payload) => http.post('/admin/accounts/merchant', payload),
  changeAccountStatus: (id, status) => http.put(`/admin/accounts/${id}/status`, { status }),

  /** 教师认证审核：status 缺省为 PENDING */
  teacherApplications: (status, page = 1, size = 10) =>
    http.get('/admin/accounts/teacher-applications', {
      params: { status: status || undefined, page, size }
    }),
  reviewTeacher: (id, approved, note) =>
    http.post(`/admin/accounts/${id}/teacher-review`, { approved, note }),

  /** 系统管理：运行时开关（注册开放、登录限流） */
  settings: () => http.get('/admin/settings'),
  updateSettings: (payload) => http.put('/admin/settings', payload)
}

export const uploadApi = {
  /** 上传单张图片，返回 { url }（形如 /uploads/2026/11/xxx.png） */
  image: (file) => {
    const form = new FormData()
    form.append('file', file)
    return http.post('/upload/image', form)
  }
}
