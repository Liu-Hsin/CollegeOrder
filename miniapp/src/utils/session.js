import { useAuthStore } from '../stores/auth'

/**
 * 判断登录态。<strong>必须 await</strong>，不能直接读 isLoggedIn。
 *
 * <p>三级策略，前两级对用户完全无感：
 * <ol>
 *   <li><b>续期</b>：本地有刷新令牌 → 换一枚新的访问令牌（老用户、热启动）；</li>
 *   <li><b>静默登录</b>：小程序端 wx.login 取 code → 后端换 openid → 签发令牌
 *       （首次使用，或刷新令牌已失效）；</li>
 *   <li><b>失败</b>：返回 false，由 requireSession 决定跳登录页。</li>
 * </ol>
 *
 * <p>之所以要 await：冷启动时上面两步都是网络请求，而页面的 onShow 在它们返回之前
 * 就已经执行。早先各页面直接 `if (!auth.isLoggedIn) reLaunch(login)`，
 * 导致本地明明有有效会话，每次冷启动也照样被踢回登录页。
 *
 * @returns {Promise<boolean>} 是否已登录
 */
export async function ensureSession() {
  const auth = useAuthStore()
  if (auth.isLoggedIn) return true

  // 第一级：续期。bootstrap 是单飞的，App.vue 里那次还没回来时会复用同一个 Promise。
  if (!auth.bootstrapped) {
    await auth.bootstrap()
  }
  if (auth.isLoggedIn) return true

  // 第二级：微信静默登录。仅小程序端可用，H5 没有 weixin provider，编译期就排除。
  // #ifdef MP-WEIXIN
  try {
    await auth.loginByWeChat()
  } catch {
    // 未配置 AppID/AppSecret、code 失效、网络异常都落到第三级，不在这里打断用户
  }
  if (auth.isLoggedIn) return true
  // #endif

  return false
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
