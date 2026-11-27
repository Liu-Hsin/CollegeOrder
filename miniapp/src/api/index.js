import http, { getRefreshToken, resolveAssetUrl } from './request'

/** 把实体里的图片字段补成完整 URL（logo / image 等） */
function withAssets(entity) {
  if (!entity || typeof entity !== 'object') return entity
  const copy = { ...entity }
  if (copy.logo) copy.logo = resolveAssetUrl(copy.logo)
  if (copy.image) copy.image = resolveAssetUrl(copy.image)
  return copy
}

/**
 * 小程序端接口定义。
 *
 * <p>与 Web 端 `src/api/index.js` 保持同一套后端契约，差异只在认证通道：
 * 登录/注册/刷新走 `/api/auth/token/*`（刷新令牌在 body 里）。
 */
export const authApi = {
  register: (payload) => http.post('/api/auth/token/register', payload, { skipAuth: true }),
  login: (payload) => http.post('/api/auth/token/login', payload, { skipAuth: true }),
  /**
   * 微信静默登录：把 wx.login 拿到的 code 交给后端换 openid。
   * 后端未配置 AppID/AppSecret 时会明确报错，调用方据此降级到账号密码登录。
   */
  wxLogin: (code) => http.post('/api/auth/token/wx-login', { code }, { skipAuth: true }),
  /**
   * 用刷新令牌换一枚新的访问令牌。
   *
   * <p>refreshToken 缺省时从本地存储取。这是必须的：调用方（auth store 的
   * bootstrap / refreshIdentity）都不传参，漏传会让请求体变成空对象，后端
   * 参数校验 400，而调用方会把 400 当成会话失效清掉令牌 —— H5 端表现就是
   * 刷新一次页面就要重新登录。
   */
  refresh: (refreshToken) =>
    http.post(
      '/api/auth/token/refresh',
      { refreshToken: refreshToken || getRefreshToken() },
      { skipAuth: true }
    ),
  logout: () => {
    const refreshToken = getRefreshToken()
    if (!refreshToken) return Promise.resolve(null)
    return http.post('/api/auth/token/logout', { refreshToken }, { skipAuth: true })
  },
  me: () => http.get('/api/auth/me')
}

/** 后端下发的展示参数（教师折扣率 / 库存阈值 / 预约窗口 / 支付超时等） */
export const configApi = {
  appConfig: () => http.get('/api/public/app-config')
}

export const userApi = {
  profile: () => http.get('/api/user/profile'),
  updateProfile: (payload) => http.put('/api/user/profile', payload),
  changePassword: (payload) => http.put('/api/user/password', payload),

  /** 提交 / 重新提交教师身份认证申请 */
  applyTeacher: (payload) => http.post('/api/user/teacher-application', payload),

  addresses: () => http.get('/api/user/addresses'),
  createAddress: (payload) => http.post('/api/user/addresses', payload),
  updateAddress: (id, payload) => http.put(`/api/user/addresses/${id}`, payload),
  deleteAddress: (id) => http.del(`/api/user/addresses/${id}`),
  setDefaultAddress: (id) => http.put(`/api/user/addresses/${id}/default`)
}

export const catalogApi = {
  restaurants: async () => {
    const list = await http.get('/api/public/restaurants')
    return (list || []).map(withAssets)
  },
  shops: async (restaurantId) => {
    const list = await http.get('/api/public/shops', { restaurantId })
    return (list || []).map(withAssets)
  },
  menu: async (shopId) => {
    const menu = await http.get(`/api/public/shops/${shopId}/menu`)
    if (!menu) return menu
    return {
      ...menu,
      shop: withAssets(menu.shop),
      dishes: (menu.dishes || []).map(withAssets)
    }
  }
}

export const orderApi = {
  create: (payload) => http.post('/api/user/orders', payload),
  list: (page = 1, size = 10) => http.get('/api/user/orders', { page, size }),
  detail: (id) => http.get(`/api/user/orders/${id}`),
  pay: (id) => http.post(`/api/user/orders/${id}/pay`),
  cancel: (id, reason) => http.post(`/api/user/orders/${id}/cancel`, { reason })
}
