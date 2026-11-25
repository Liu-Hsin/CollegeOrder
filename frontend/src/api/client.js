import axios from 'axios'

// 访问令牌只存在内存里，不落 localStorage / sessionStorage，避免 XSS 直接窃取。
let accessToken = null
let unauthorizedHandler = null

export function setAccessToken(token) {
  accessToken = token
}

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = handler
}

const http = axios.create({
  baseURL: '/api',
  withCredentials: true,
  timeout: 20000
})

http.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }
  return config
})

// 单飞：同一页面内多个请求同时 401 时只发一次刷新
let refreshing = null

/** 真正打一次刷新接口，成功则把新令牌写回内存 */
async function requestRefresh() {
  const res = await axios.post('/api/auth/refresh', null, { withCredentials: true })
  const body = res.data
  if (body?.code !== 0) {
    throw new Error(body?.message || '登录状态已失效')
  }
  setAccessToken(body.data.accessToken)
  return body.data
}

/**
 * 刷新会话。全应用唯一入口（401 拦截器与 auth store 都走这里）。
 *
 * <p>轮换型刷新令牌有个跨标签页的坑：刷新 Cookie 是浏览器级共享的，但
 * 「读出旧令牌 → 发出请求」这一步各标签页彼此独立。两个标签页同时刷新时，
 * 先到的一方完成轮换并写入新 Cookie，后到的一方携带的旧令牌已被吊销 → 401。
 * 此时浏览器里其实已经是新 Cookie，重试一次就能成功，不该把用户踢回登录页。
 */
export async function refreshSession() {
  if (!refreshing) {
    refreshing = (async () => {
      try {
        return await requestRefresh()
      } catch (error) {
        // 没有 response 说明是网络层失败，重试没有意义，直接抛
        if (!error?.response) {
          throw error
        }
        await new Promise((resolve) => setTimeout(resolve, 150))
        return requestRefresh()
      } finally {
        refreshing = null
      }
    })()
  }
  return refreshing
}

const MESSAGES = {
  400: '请求参数有误',
  401: '登录状态已失效，请重新登录',
  403: '没有权限执行该操作',
  404: '请求的资源不存在',
  409: '操作冲突，请刷新后重试',
  422: '当前状态不允许该操作',
  500: '服务器繁忙，请稍后重试'
}

function normalizeError(error) {
  const { response } = error
  if (!response) {
    return new Error('网络连接失败，请检查后端服务是否已启动')
  }
  const body = response.data
  if (body && typeof body.message === 'string' && body.message) {
    return new Error(body.message)
  }
  return new Error(MESSAGES[response.status] || `请求失败（${response.status}）`)
}

http.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && typeof body.code === 'number') {
      if (body.code !== 0) {
        return Promise.reject(new Error(body.message || '请求失败'))
      }
      return body.data
    }
    return body
  },
  async (error) => {
    const config = error.config || {}
    const status = error.response?.status
    const url = config.url || ''
    const isAuthEndpoint = url.includes('/auth/')

    // 401：先尝试静默刷新一次，再重放原请求（认证接口本身除外）
    if (status === 401 && !config._retriedAuth && !isAuthEndpoint) {
      config._retriedAuth = true
      try {
        await refreshSession()
        return http(config)
      } catch {
        unauthorizedHandler?.()
        return Promise.reject(normalizeError(error))
      }
    }

    // 5xx 与网络抖动：只对幂等的 GET 重试，避免重复下单
    const retriable = status >= 500 || !error.response
    const method = (config.method || 'get').toLowerCase()
    if (retriable && method === 'get') {
      config._retryCount = (config._retryCount || 0) + 1
      if (config._retryCount <= 3) {
        const delay = config._retryCount * 400
        await new Promise((resolve) => setTimeout(resolve, delay))
        return http(config)
      }
    }

    return Promise.reject(normalizeError(error))
  }
)

export default http
