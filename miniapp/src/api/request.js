/**
 * 小程序端网络层。
 *
 * <p>对应 Web 端的 `src/api/client.js`（axios 版），行为保持一致：
 * 统一解包 `{code, message, data}`、401 时单飞刷新并重放原请求、
 * 5xx 与网络抖动只对幂等 GET 重试、错误统一归一化成 Error。
 *
 * <p>差异点：刷新令牌由调用方从本地存储取（小程序无法用 httpOnly Cookie），
 * 走 `/api/auth/token/refresh` 的 body 通道。
 */

import { BASE_URL } from '../config'

/** 后端地址定义在 src/config.js（可用 VITE_API_BASE_URL 覆盖），这里转出以保持既有引用不变。 */
export { BASE_URL }

/**
 * 把后端返回的相对资源路径（如 /uploads/xxx.png）补成完整 URL。
 *
 * <p>后端把上传的图片挂在 /uploads/** 下并返回相对路径，Web 端靠同源代理直接用；
 * 小程序/H5 端与后端不同源，必须补全域名，否则会请求到前端自己的服务器上。
 */
export function resolveAssetUrl(path) {
  if (!path) return ''
  if (/^https?:\/\//i.test(path)) return path
  if (path.startsWith('/')) return BASE_URL + path
  return BASE_URL + '/' + path
}

const TOKEN_KEY = 'co_access_token'
const REFRESH_KEY = 'co_refresh_token'

let accessToken = ''
let refreshing = null
let unauthorizedHandler = null

export function getAccessToken() {
  return accessToken
}

export function setAccessToken(token) {
  accessToken = token || ''
  if (token) {
    uni.setStorageSync(TOKEN_KEY, token)
  } else {
    uni.removeStorageSync(TOKEN_KEY)
  }
}

export function getRefreshToken() {
  try {
    return uni.getStorageSync(REFRESH_KEY) || ''
  } catch (e) {
    return ''
  }
}

export function setRefreshToken(token) {
  if (token) {
    uni.setStorageSync(REFRESH_KEY, token)
  } else {
    uni.removeStorageSync(REFRESH_KEY)
  }
}

export function clearTokens() {
  accessToken = ''
  try {
    uni.removeStorageSync(TOKEN_KEY)
    uni.removeStorageSync(REFRESH_KEY)
  } catch (e) {
    // 存储清理失败不应阻断登出流程
  }
}

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = handler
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

function normalizeError(status, body) {
  if (body && typeof body.message === 'string' && body.message) {
    return new Error(body.message)
  }
  if (status === 0 || status === undefined) {
    return new Error('网络连接失败，请检查网络或后端服务是否已启动')
  }
  return new Error(MESSAGES[status] || `请求失败（${status}）`)
}

/** 单飞：并发请求同时 401 时只发一次刷新 */
function refreshAccessToken() {
  if (!refreshing) {
    const refreshToken = getRefreshToken()
    if (!refreshToken) {
      // 没有刷新令牌就直接失败。这里不能把 rejected promise 缓存进 refreshing，
      // 否则这个失败的 Promise 会一直留在模块作用域里，之后每次 401 都复用它，
      // 用户即使重新登录也刷新不了令牌，只能杀进程重启。
      return Promise.reject(new Error('登录状态已失效，请重新登录'))
    }
    refreshing = rawRequest({
      url: '/api/auth/token/refresh',
      method: 'POST',
      data: { refreshToken },
      skipAuth: true
    })
      .then((body) => {
        setAccessToken(body.data.accessToken)
        setRefreshToken(body.data.refreshToken)
        return body.data
      })
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

/** 不走拦截器的裸请求，供刷新流程自身使用，避免递归。 */
function rawRequest(options) {
  return new Promise((resolve, reject) => {
    const header = { 'Content-Type': 'application/json' }
    if (options.token) {
      header.Authorization = `Bearer ${options.token}`
    }
    uni.request({
      url: options.url.startsWith('http') ? options.url : BASE_URL + options.url,
      method: options.method || 'GET',
      data: options.data,
      header,
      timeout: options.timeout || 20000,
      success: (res) => resolve(res),
      fail: (err) => reject(err)
    })
  })
}

/**
 * 发起请求。
 *
 * @param {object} options
 * @param {string} options.url      以 / 开头的路径
 * @param {string} [options.method] 默认 GET
 * @param {object} [options.data]   请求体
 * @param {boolean} [options.skipAuth] 跳过 Authorization 头（登录、刷新接口用）
 * @param {boolean} [options._retriedAuth] 内部标记，防止 401 无限重放
 * @returns {Promise<any>} 解包后的 data 字段
 */
export async function request(options) {
  const url = options.url
  const method = (options.method || 'GET').toUpperCase()
  const isAuthEndpoint = url.includes('/auth/')

  let res
  try {
    res = await rawRequest({
      url,
      method,
      data: options.data,
      token: options.skipAuth ? '' : accessToken
    })
  } catch (err) {
    // 网络层失败（断网、超时）：GET 幂等重试，最多 3 次
    if (method === 'GET') {
      const retryCount = (options._retryCount || 0) + 1
      if (retryCount <= 3) {
        await new Promise((resolve) => setTimeout(resolve, retryCount * 400))
        return request({ ...options, _retryCount: retryCount })
      }
    }
    throw new Error('网络连接失败，请检查网络或后端服务是否已启动')
  }

  const status = res.statusCode
  const body = res.data

  // 401：先静默刷新一次，再重放原请求（认证接口本身除外）
  if (status === 401 && !options._retriedAuth && !isAuthEndpoint) {
    try {
      await refreshAccessToken()
      return request({ ...options, _retriedAuth: true })
    } catch (e) {
      unauthorizedHandler?.()
      throw normalizeError(status, body)
    }
  }

  if (status >= 200 && status < 300) {
    if (body && typeof body.code === 'number') {
      if (body.code !== 0) {
        throw new Error(body.message || '请求失败')
      }
      return body.data
    }
    return body
  }

  // 5xx：只对幂等 GET 重试
  if (status >= 500 && method === 'GET') {
    const retryCount = (options._retryCount || 0) + 1
    if (retryCount <= 3) {
      await new Promise((resolve) => setTimeout(resolve, retryCount * 400))
      return request({ ...options, _retryCount: retryCount })
    }
  }

  throw normalizeError(status, body)
}

export const http = {
  get: (url, data) => request({ url, method: 'GET', data }),
  post: (url, data, options = {}) => request({ url, method: 'POST', data, ...options }),
  put: (url, data, options = {}) => request({ url, method: 'PUT', data, ...options }),
  del: (url, data, options = {}) => request({ url, method: 'DELETE', data, ...options })
}

export default http
