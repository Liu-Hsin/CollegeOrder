import { defineStore } from 'pinia'

const STORAGE_KEY = 'college-order-cart'

function loadFromStorage() {
  try {
    const raw = uni.getStorageSync(STORAGE_KEY)
    return raw ? JSON.parse(raw) : null
  } catch (e) {
    return null
  }
}

/**
 * 购物车。校园订餐一次只能在一个店铺下单，切换店铺会清空。
 */
export const useCartStore = defineStore('cart', {
  state: () => {
    const saved = loadFromStorage()
    return {
      shopId: saved?.shopId ?? null,
      shopName: saved?.shopName ?? '',
      items: saved?.items ?? []
    }
  },

  getters: {
    count: (state) => state.items.reduce((sum, item) => sum + item.quantity, 0),
    total: (state) =>
      state.items.reduce((sum, item) => sum + Number(item.price) * item.quantity, 0),
    isEmpty: (state) => state.items.length === 0
  },

  actions: {
    persist() {
      try {
        uni.setStorageSync(
          STORAGE_KEY,
          JSON.stringify({ shopId: this.shopId, shopName: this.shopName, items: this.items })
        )
      } catch (e) {
        // 存储失败不影响本次下单流程
      }
    },

    /**
     * 返回 false 表示因跨店被拒绝，调用方可以据此询问用户是否清空。
     */
    add(shop, dish, quantity = 1) {
      if (this.shopId && this.shopId !== shop.id && this.items.length > 0) {
        return false
      }
      this.shopId = shop.id
      this.shopName = shop.name

      const existing = this.items.find((item) => item.dishId === dish.id)
      if (existing) {
        existing.quantity = Math.min(existing.quantity + quantity, dish.stock)
      } else {
        this.items.push({
          dishId: dish.id,
          name: dish.name,
          price: dish.price,
          stock: dish.stock,
          quantity: Math.min(quantity, dish.stock)
        })
      }
      this.persist()
      return true
    },

    setQuantity(dishId, quantity) {
      const item = this.items.find((i) => i.dishId === dishId)
      if (!item) return
      item.quantity = Math.max(1, Math.min(quantity, item.stock))
      this.persist()
    },

    remove(dishId) {
      this.items = this.items.filter((i) => i.dishId !== dishId)
      if (this.items.length === 0) {
        this.shopId = null
        this.shopName = ''
      }
      this.persist()
    },

    clear() {
      this.shopId = null
      this.shopName = ''
      this.items = []
      try {
        uni.removeStorageSync(STORAGE_KEY)
      } catch (e) {
        // 忽略
      }
    }
  }
})
