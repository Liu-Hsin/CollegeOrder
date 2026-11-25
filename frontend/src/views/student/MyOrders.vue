<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { orderApi } from '../../api'
import { statusMeta } from '../../utils/orderStatus'

const router = useRouter()
const orders = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const loadingMore = ref(false)

const hasMore = computed(() => orders.value.length < total.value)

async function load() {
  loading.value = true
  page.value = 1
  try {
    const data = await orderApi.list(1, size)
    orders.value = data.items
    total.value = data.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

/** 追加下一页：手机上滑到底点一次，比翻页器自然 */
async function loadMore() {
  if (loadingMore.value || !hasMore.value) return
  loadingMore.value = true
  try {
    const next = page.value + 1
    const data = await orderApi.list(next, size)
    page.value = next
    orders.value = [...orders.value, ...data.items]
    total.value = data.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loadingMore.value = false
  }
}

async function pay(order) {
  try {
    await orderApi.pay(order.id)
    ElMessage.success('支付成功（模拟）')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function cancel(order) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请填写取消原因（选填）', '取消订单', {
      confirmButtonText: '确认取消',
      cancelButtonText: '再想想',
      inputPlaceholder: '例如：点错了 / 不想吃了'
    })
    reason = result.value
  } catch {
    return
  }
  try {
    await orderApi.cancel(order.id, reason)
    ElMessage.success('订单已取消')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

onMounted(load)

function formatPickup(iso) {
  const d = new Date(iso)
  const sameDay = d.toDateString() === new Date().toDateString()
  const hm = `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  return sameDay ? `今天 ${hm}` : `${d.getMonth() + 1}/${d.getDate()} ${hm}`
}
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">我的订单</h1>
        <p class="page-subtitle">共 {{ total }} 笔订单</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div v-loading="loading">
      <div v-if="orders.length === 0 && !loading" class="empty-block">
        还没有订单，去<router-link to="/" class="link">点一单</router-link>吧
      </div>

      <div v-else class="order-list">
        <article v-for="order in orders" :key="order.id" class="order-card">
          <header class="order-head">
            <div class="order-head-left">
              <span class="order-shop">{{ order.shopName }}</span>
              <span class="muted">{{ order.orderNo }}</span>
            </div>
            <el-tag :type="statusMeta(order.status).type" effect="light">
              {{ statusMeta(order.status).label }}
            </el-tag>
          </header>

          <div class="order-items">
            <span v-for="item in order.items" :key="item.dishId" class="order-item">
              {{ item.dishName }} × {{ item.quantity }}
            </span>
          </div>

          <footer class="order-foot">
            <div class="order-meta">
              <span class="muted">{{ order.orderTypeLabel }}</span>
              <span class="muted">{{ new Date(order.createdAt).toLocaleString('zh-CN') }}</span>
              <span v-if="order.expectedPickupAt" class="muted pickup-mark">
                预约 {{ formatPickup(order.expectedPickupAt) }}
              </span>
              <span v-if="order.pickupCode" class="muted">取餐码 {{ order.pickupCode }}</span>
            </div>
            <div class="order-right">
              <span class="price">¥{{ Number(order.totalAmount).toFixed(2) }}</span>
              <span
                v-if="Number(order.discountAmount) > 0"
                class="discount-tag"
                :title="'教师优惠 ' + Number(order.discountAmount).toFixed(2) + ' 元'"
              >已优惠 ¥{{ Number(order.discountAmount).toFixed(2) }}</span>
              <el-button
                v-if="order.status === 'PENDING_PAYMENT'"
                type="primary"
                size="small"
                @click="pay(order)"
              >
                支付
              </el-button>
              <el-button
                v-if="['PENDING_PAYMENT', 'PAID'].includes(order.status)"
                size="small"
                @click="cancel(order)"
              >
                取消
              </el-button>
              <el-button size="small" text @click="router.push(`/orders/${order.id}`)">
                详情
              </el-button>
            </div>
          </footer>
        </article>
      </div>

      <div v-if="hasMore" class="load-more">
        <el-button :loading="loadingMore" @click="loadMore">
          加载更多（还有 {{ total - orders.length }} 笔）
        </el-button>
      </div>
      <div v-else-if="orders.length > 0" class="list-end">没有更多了</div>
    </div>
  </div>
</template>

<style scoped>
.order-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.order-card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 16px 18px;
}

.order-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px dashed var(--color-line);
}

.order-head-left {
  display: flex;
  align-items: baseline;
  gap: 12px;
  min-width: 0;
}

.order-shop {
  font-size: 15px;
  font-weight: 600;
}

.order-items {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  padding: 12px 0;
  font-size: 13px;
  color: #4a453f;
}

.order-item {
  white-space: nowrap;
}

.order-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding-top: 12px;
  border-top: 1px dashed var(--color-line);
}

.order-meta {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
}

.order-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.discount-tag {
  font-size: 12px;
  color: var(--color-danger, #d93025);
}

.pickup-mark {
  color: var(--color-brand);
}

.load-more {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

.list-end {
  margin-top: 22px;
  text-align: center;
  font-size: 12px;
  color: var(--color-muted);
}

.link {
  color: var(--color-brand);
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .order-list {
    gap: 10px;
  }

  .order-card {
    padding: 12px 14px;
    border-radius: 12px;
  }

  /* 店名与订单号纵排，避免和状态标签抢横向空间 */
  .order-head-left {
    flex-direction: column;
    align-items: flex-start;
    gap: 2px;
  }

  .order-shop {
    font-size: 14px;
  }

  .order-head-left .muted {
    font-size: 11px;
    /* 订单号较长，允许换行而不是撑破卡片 */
    word-break: break-all;
  }

  .order-items {
    padding: 10px 0;
    font-size: 12px;
    gap: 6px 12px;
  }

  /* 金额与操作按钮分两行，按钮平铺方便拇指点击 */
  .order-foot {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
    padding-top: 10px;
  }

  .order-meta {
    gap: 4px 12px;
    font-size: 11px;
  }

  .order-right {
    justify-content: space-between;
    gap: 6px;
  }

  .order-right .price {
    font-size: 16px;
    margin-right: auto;
  }

  .order-right :deep(.el-button) {
    min-height: 34px;
    padding: 0 14px;
  }

  .load-more {
    margin-top: 16px;
  }

  .load-more :deep(.el-button) {
    width: 100%;
    min-height: 40px;
  }
}
</style>
