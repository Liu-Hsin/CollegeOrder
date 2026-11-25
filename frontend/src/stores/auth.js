import { defineStore } from 'pinia'
import { authApi } from '../api'
import { refreshSession, setAccessToken } from '../api/client'
import { homeForRole } from '../utils/roles'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    account: null,
    bootstrapped: false
  }),

  getters: {
    isLoggedIn: (state) => Boolean(state.account),
    role: (state) => state.account?.role || null,
    displayName: (state) => state.account?.nickname || state.account?.username || '',
    homePath() {
      return homeForRole(this.role)
    }
  },

  actions: {
    applySession(payload) {
      setAccessToken(payload.accessToken)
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
     * 页面刷新后靠 httpOnly Cookie 静默续期，拿回新的访问令牌。
     * 走 refreshSession 而不是直接打接口：多标签页同时刷新时它会自动重试一次。
     */
    async bootstrap() {
      if (this.bootstrapped) return
      try {
        const data = await refreshSession()
        this.account = data.account
      } catch {
        setAccessToken(null)
        this.account = null
      } finally {
        this.bootstrapped = true
      }
    },

    /**
     * 用刷新令牌换一枚新的访问令牌。
     * 教师认证通过后角色变了，但旧令牌里的 role 是签发时的快照，
     * 调一次刷新就能立刻拿到新身份，不用重新登录。
     */
    async refreshIdentity() {
      const data = await refreshSession()
      this.account = data.account
      return data.account
    },

    async logout() {
      try {
        await authApi.logout()
      } catch {
        // 服务端已失效时也要让本地登出，忽略异常
      } finally {
        setAccessToken(null)
        this.account = null
      }
    },

    clearSession() {
      setAccessToken(null)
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
