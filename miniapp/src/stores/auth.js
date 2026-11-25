import { defineStore } from 'pinia'
import { authApi } from '../api'
import { clearTokens, setAccessToken, setRefreshToken } from '../api/request'

/**
 * 冷启动续期的单飞句柄。
 *
 * <p>App.vue 的 onLaunch 和页面守卫会同时调用 bootstrap()，而刷新令牌是<strong>一次性</strong>的：
 * 并发刷新时后到的那次必然失败，会把刚拿到的会话清掉。所以这里保证全局只有一次在飞。
 */
let bootstrapPromise = null

/**
 * 登录态。
 *
 * <p>与 Web 端的差异：刷新令牌存在本地存储里（小程序无法用 httpOnly Cookie），
 * 冷启动时用它在后台换一枚新的访问令牌，实现静默登录。
 */
export const useAuthStore = defineStore('auth', {
  state: () => ({
    account: null,
    bootstrapped: false
  }),

  getters: {
    isLoggedIn: (state) => Boolean(state.account),
    role: (state) => state.account?.role || null,
    displayName: (state) => state.account?.nickname || state.account?.username || ''
  },

  actions: {
    applySession(payload) {
      setAccessToken(payload.accessToken)
      setRefreshToken(payload.refreshToken)
      this.account = payload.account
    },

    async login(form) {
      const data = await authApi.login(form)
      this.applySession(data)
      return data.account
    },

    async register(form) {
      const data = await authApi.register(form)
      this.applySession(data)
      return data.account
    },

    /**
     * 冷启动静默续期：拿本地存的刷新令牌换新的访问令牌。
     *
     * <p>页面 onShow 早于网络回调，所以调用方必须 await 它之后再判断 isLoggedIn，
     * 否则有有效会话也会被判成未登录而跳登录页（见 utils/session.js）。
     */
    async bootstrap() {
      if (this.bootstrapped) return
      if (!bootstrapPromise) {
        bootstrapPromise = (async () => {
          try {
            const data = await authApi.refresh()
            this.applySession(data)
          } catch {
            clearTokens()
            this.account = null
          } finally {
            this.bootstrapped = true
            bootstrapPromise = null
          }
        })()
      }
      return bootstrapPromise
    },

    /**
     * 主动刷新身份。教师认证通过后角色变了，但旧令牌里的 role 是签发时的快照，
     * 换一次令牌就能立刻拿到新身份，不用重新登录。
     */
    async refreshIdentity() {
      const data = await authApi.refresh()
      this.applySession(data)
      return data.account
    },

    async logout() {
      try {
        await authApi.logout()
      } catch {
        // 服务端已失效时也要让本地登出，忽略异常
      } finally {
        clearTokens()
        this.account = null
      }
    },

    clearSession() {
      clearTokens()
      this.account = null
    },

    async reloadProfile() {
      const profile = await authApi.me()
      if (this.account) {
        this.account = { ...this.account, ...profile }
      }
      return profile
    }
  }
})
