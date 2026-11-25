<script setup>
import { Delete, Minus, Plus } from '@element-plus/icons-vue'
import { useCartStore } from '../stores/cart'

defineProps({
  shop: { type: Object, default: null }
})
defineEmits(['checkout'])

const cart = useCartStore()
</script>

<template>
  <div class="cart-body">
    <div class="cart-head">
      <h3 class="section-title">购物车</h3>
      <el-button v-if="!cart.isEmpty" text size="small" :icon="Delete" @click="cart.clear()">
        清空
      </el-button>
    </div>

    <div v-if="cart.isEmpty" class="cart-empty">
      还没有选餐，从菜单里挑几样吧
    </div>

    <template v-else>
      <div class="cart-shop">{{ cart.shopName }}</div>

      <ul class="cart-items">
        <li v-for="item in cart.items" :key="item.dishId" class="cart-item">
          <div class="cart-item-main">
            <span class="cart-item-name">{{ item.name }}</span>
            <span class="price">¥{{ (Number(item.price) * item.quantity).toFixed(2) }}</span>
          </div>
          <div class="cart-item-controls">
            <el-button
              size="small"
              circle
              :icon="Minus"
              :disabled="item.quantity <= 1"
              @click="cart.setQuantity(item.dishId, item.quantity - 1)"
            />
            <span class="qty">{{ item.quantity }}</span>
            <el-button
              size="small"
              circle
              :icon="Plus"
              :disabled="item.quantity >= item.stock"
              @click="cart.setQuantity(item.dishId, item.quantity + 1)"
            />
            <el-button
              size="small"
              text
              type="danger"
              class="remove"
              @click="cart.remove(item.dishId)"
            >
              移除
            </el-button>
          </div>
        </li>
      </ul>

      <div class="cart-total">
        <span>共 {{ cart.count }} 件</span>
        <span class="price total">¥{{ cart.total.toFixed(2) }}</span>
      </div>

      <el-button
        type="primary"
        size="large"
        class="checkout-btn"
        :disabled="shop && !shop.orderable"
        @click="$emit('checkout')"
      >
        去结算
      </el-button>
    </template>
  </div>
</template>

<style scoped>
.cart-body {
  display: flex;
  flex-direction: column;
}

.cart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.cart-empty {
  padding: 28px 8px;
  text-align: center;
  font-size: 13px;
  color: var(--color-muted);
  line-height: 1.7;
}

.cart-shop {
  font-size: 12px;
  color: var(--color-muted);
  padding-bottom: 10px;
  border-bottom: 1px dashed var(--color-line);
}

.cart-items {
  list-style: none;
  padding: 12px 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-height: 44vh;
  overflow-y: auto;
}

.cart-item-main {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 13px;
  margin-bottom: 6px;
}

.cart-item-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cart-item-controls {
  display: flex;
  align-items: center;
  gap: 6px;
}

.qty {
  min-width: 20px;
  text-align: center;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.remove {
  margin-left: auto;
}

.cart-total {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-top: 1px solid var(--color-line);
  font-size: 13px;
}

.total {
  font-size: 18px;
}

.checkout-btn {
  width: 100%;
}
</style>
