import { useAuthStore } from '../stores/auth'

/**
 * 判断登录态。<strong>必须 await</strong>，不能直接读 isLoggedIn。
 *
 * <p>冷启动时刷新令牌换访问令牌是异步请求，而页面的 onShow 在它返回之前就已经执行。
 * 早先各页面直接 `if (!auth.isLoggedIn) reLaunch(login)`，导致本地明明有有效会话，
 * 每次冷启动也照样被踢回登录页。
 *
 * @returns {Promise<boolean>} 是否已登录
 */
export async function ensureSession() {
  const auth = useAuthStore()
  if (!auth.bootstrapped) {
    // bootstrap 是单飞的，App.vue 里那次还没回来时会复用同一个 Promise，不会重复刷新
    await auth.bootstrap()
  }
  return auth.isLoggedIn
}

/**
 * 需要登录的页面统一入口：未登录直接回登录页，返回 false 时调用方应立即 return。
 *
 * <pre>
 * onShow(async () => {
 *   if (!(await requireSession())) return
 *   // 这里才是真正的页面逻辑
 * })
 * </pre>
 */
export async function requireSession() {
  const ok = await ensureSession()
  if (!ok) {
    uni.reLaunch({ url: '/pages/login/index' })
  }
  return ok
}
