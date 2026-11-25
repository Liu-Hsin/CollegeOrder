<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../../api'
import { statusMeta } from '../../utils/orderStatus'

const router = useRouter()
const shop = ref(null)
const orders = ref([])
const stats = ref(null)
const loading = ref(false)
const statsLoading = ref(false)
const switching = ref(false)
const period = ref(7)

const PERIODS = [
  { label: '今天', value: 1 },
  { label: '近 7 天', value: 7 },
  { label: '近 30 天', value: 30 }
]

const money = (value) => Number(value || 0).toFixed(2)

const pendingOrders = computed(() =>
  orders.value.filter((o) => ['PAID', 'ACCEPTED'].includes(o.status))
)

const pendingTotal = computed(() => {
  const pending = stats.value?.pending
  return pending ? pending.paid + pending.accepted + pending.ready : 0
})

const auditMeta = computed(() => {
  const status = shop.value?.auditStatus
  if (status === 'APPROVED') return { type: 'success', text: '审核通过' }
  if (status === 'REJECTED') return { type: 'danger', text: '审核未通过' }
  return { type: 'warning', text: '等待审核' }
})

const trend = computed(() => {
  const value = stats.value?.revenueTrend
  if (value === null || value === undefined) return null
  const number = Number(value)
  return {
    text: `${number > 0 ? '+' : ''}${number}%`,
    up: number > 0,
    flat: number === 0
  }
})

const hourMax = computed(() => {
  const hourly = stats.value?.hourly || []
  return Math.max(1, ...hourly.map((point) => point.orders))
})

const axisHours = [0, 3, 6, 9, 12, 15, 18, 21]

const topMax = computed(() => {
  const top = stats.value?.topDishes || []
  return Math.max(1, ...top.map((dish) => dish.quantity))
})

function barHeight(point) {
  if (!point.orders) return 2
  return Math.max(6, Math.round((point.orders / hourMax.value) * 100))
}

async function loadShop() {
  loading.value = true
  try {
    shop.value = await merchantApi.myShop()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  if (!shop.value) return
  statsLoading.value = true
  try {
    stats.value = await merchantApi.stats(period.value)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    statsLoading.value = false
  }
}

async function loadOrders() {
  if (!shop.value) return
  try {
    const data = await merchantApi.orders(null, 1, 50)
    orders.value = data.items
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function toggleBusiness() {
  if (!shop.value) return
  const target = shop.value.status === 'OPEN' ? 'CLOSED' : 'OPEN'
  switching.value = true
  try {
    shop.value = await merchantApi.changeShopStatus(target)
    ElMessage.success(target === 'OPEN' ? '已开始营业' : '已暂停营业')
    await loadStats()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    switching.value = false
  }
}

watch(period, loadStats)

onMounted(async () => {
  await loadShop()
  if (shop.value) {
    await Promise.all([loadStats(), loadOrders()])
  }
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div v-if="!shop && !loading" class="empty-block">
      你还没有店铺。
      <router-link to="/merchant/settings" class="link">去申请开店</router-link>
    </div>

    <template v-else-if="shop">
      <div class="page-header">
        <div>
          <h1 class="page-title">{{ shop.name }}</h1>
          <p class="page-subtitle">
            {{ shop.restaurantName }} · {{ shop.businessHours || '未设置营业时间' }}
          </p>
        </div>
        <div class="header-actions">
          <el-tag :type="auditMeta.type" effect="light">{{ auditMeta.text }}</el-tag>
          <el-tag :type="shop.status === 'OPEN' ? 'success' : 'info'" effect="plain">
            {{ shop.status === 'OPEN' ? '营业中' : '休息中' }}
          </el-tag>
          <el-tag v-if="shop.autoSchedule" type="warning" size="small" effect="plain">自动</el-tag>
          <el-tooltip
            :disabled="!shop.autoSchedule"
            content="已开启按营业时间自动开关店，需要手动切换请先到店铺设置里关闭自动开关"
          >
            <span>
              <el-button
                :type="shop.status === 'OPEN' ? 'default' : 'primary'"
                :loading="switching"
                :disabled="shop.auditStatus !== 'APPROVED' || shop.autoSchedule"
                @click="toggleBusiness"
              >
                {{ shop.status === 'OPEN' ? '暂停营业' : '开始营业' }}
              </el-button>
            </span>
          </el-tooltip>
        </div>
      </div>

      <el-alert
        v-if="shop.auditStatus === 'REJECTED'"
        type="error"
        :closable="false"
        class="audit-alert"
        :title="`审核未通过：${shop.auditRemark || '未填写原因'}`"
      />
      <el-alert
        v-else-if="shop.auditStatus === 'PENDING'"
        type="warning"
        :closable="false"
        class="audit-alert"
        title="店铺正在等待管理员审核，审核通过并上架后才能被学生看到"
      />
      <el-alert
        v-else-if="!shop.onShelf"
        type="info"
        :closable="false"
        class="audit-alert"
        title="店铺已通过审核但尚未上架，请联系管理员上架"
      />

      <div class="period-bar">
        <el-radio-group v-model="period" size="small">
          <el-radio-button v-for="item in PERIODS" :key="item.value" :value="item.value">
            {{ item.label }}
          </el-radio-button>
        </el-radio-group>
        <span class="muted period-hint">
          营业额口径：已支付且未退款（含制作中、待取餐、已完成）
        </span>
      </div>

      <div v-loading="statsLoading" class="stat-grid">
        <div class="stat-card">
          <span class="stat-label">营业额</span>
          <strong class="stat-value">¥{{ money(stats?.revenue) }}</strong>
          <span v-if="trend" class="stat-trend" :class="{ up: trend.up, flat: trend.flat }">
            {{ trend.text }} 较上期
          </span>
          <span v-else class="stat-trend flat">上期无营业额</span>
        </div>
        <div class="stat-card">
          <span class="stat-label">订单数</span>
          <strong class="stat-value">{{ stats?.orderCount ?? 0 }}</strong>
          <span class="stat-trend flat">上期 {{ stats?.prevOrderCount ?? 0 }} 单</span>
        </div>
        <div class="stat-card">
          <span class="stat-label">客单价</span>
          <strong class="stat-value">¥{{ money(stats?.avgTicket) }}</strong>
          <span class="stat-trend flat">按订单平均</span>
        </div>
        <div class="stat-card">
          <span class="stat-label">待处理</span>
          <strong class="stat-value" :class="{ warm: pendingTotal > 0 }">{{ pendingTotal }}</strong>
          <span class="stat-trend flat">
            待接 {{ stats?.pending?.paid ?? 0 }} · 制作 {{ stats?.pending?.accepted ?? 0 }} · 待取
            {{ stats?.pending?.ready ?? 0 }}
          </span>
        </div>
      </div>

      <div class="analytics-grid">
        <section class="card">
          <div class="card-head">
            <h2 class="section-title">时段分布</h2>
            <span class="muted">按下单小时统计</span>
          </div>
          <div v-if="stats && stats.orderCount === 0" class="empty-inline">这个区间还没有订单</div>
          <template v-else-if="stats">
            <div class="chart">
              <div
                v-for="point in stats.hourly"
                :key="point.hour"
                class="bar-wrap"
                :title="`${point.hour}:00 · ${point.orders} 单 · ¥${money(point.amount)}`"
              >
                <div
                  class="bar"
                  :class="{ zero: point.orders === 0 }"
                  :style="{ height: `${barHeight(point)}%` }"
                />
              </div>
            </div>
            <div class="chart-axis">
              <span v-for="hour in axisHours" :key="hour">{{ hour }}:00</span>
            </div>
          </template>
        </section>

        <section class="card">
          <div class="card-head">
            <h2 class="section-title">热销餐品</h2>
            <span class="muted">按份数</span>
          </div>
          <div v-if="!stats || stats.topDishes.length === 0" class="empty-inline">
            这个区间还没有销量
          </div>
          <ul v-else class="top-list">
            <li v-for="(dish, index) in stats.topDishes" :key="dish.name" class="top-item">
              <span class="rank" :class="{ first: index === 0 }">{{ index + 1 }}</span>
              <div class="top-main">
                <div class="top-line">
                  <span class="top-name">{{ dish.name }}</span>
                  <span class="muted">{{ dish.quantity }} 份</span>
                </div>
                <div class="top-bar">
                  <i :style="{ width: `${Math.round((dish.quantity / topMax) * 100)}%` }" />
                </div>
              </div>
              <span class="top-amount">¥{{ money(dish.amount) }}</span>
            </li>
          </ul>
        </section>
      </div>

      <section v-if="stats && stats.lowStock.length > 0" class="card stock-card">
        <div class="card-head">
          <h2 class="section-title">库存预警</h2>
          <el-button text @click="router.push('/merchant/dishes')">去补货 →</el-button>
        </div>
        <ul class="stock-list">
          <li v-for="dish in stats.lowStock" :key="dish.dishId" class="stock-item">
            <span class="stock-name">{{ dish.name }}</span>
            <el-tag :type="dish.stock === 0 ? 'danger' : 'warning'" size="small" effect="light">
              {{ dish.stock === 0 ? '已售罄' : `仅剩 ${dish.stock}` }}
            </el-tag>
          </li>
        </ul>
        <p class="stock-hint">库存 ≤ {{ stats.lowStockThreshold }} 的在售餐品会出现在这里</p>
      </section>

      <section class="card">
        <div class="card-head">
          <h2 class="section-title">待处理订单</h2>
          <el-button text @click="router.push('/merchant/orders')">全部订单 →</el-button>
        </div>

        <div v-if="pendingOrders.length === 0" class="empty-inline">
          暂无待处理订单，稍作休息
        </div>

        <ul v-else class="pending-list">
          <li v-for="order in pendingOrders.slice(0, 6)" :key="order.id" class="pending-item">
            <div class="pending-main">
              <span class="pending-no">#{{ order.orderNo.slice(-6) }}</span>
              <el-tag :type="statusMeta(order.status).type" size="small" effect="light">
                {{ statusMeta(order.status).label }}
              </el-tag>
              <span class="muted">
                {{ order.items.map((i) => `${i.dishName}×${i.quantity}`).join('、') }}
              </span>
            </div>
            <div class="pending-side">
              <span class="price">¥{{ money(order.totalAmount) }}</span>
              <el-button size="small" @click="router.push('/merchant/orders')">处理</el-button>
            </div>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped>
.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.audit-alert {
  margin-bottom: 16px;
}

.period-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.period-hint {
  font-size: 12px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.stat-card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.stat-label {
  font-size: 12px;
  color: var(--color-muted);
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  line-height: 1.1;
}

.stat-value.warm {
  color: var(--color-brand);
}

.stat-trend {
  font-size: 11px;
  color: var(--color-muted);
}

.stat-trend.up {
  color: #c8552b;
}

.stat-trend.flat {
  color: var(--color-muted);
}

.analytics-grid {
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 18px;
}

.stock-card {
  margin-bottom: 16px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.empty-inline {
  padding: 28px 0;
  text-align: center;
  font-size: 13px;
  color: var(--color-muted);
}

/* ===== 时段条形图 ===== */
.chart {
  display: flex;
  align-items: flex-end;
  gap: 3px;
  height: 140px;
  margin-top: 14px;
}

.bar-wrap {
  flex: 1;
  height: 100%;
  display: flex;
  align-items: flex-end;
  cursor: default;
}

.bar {
  width: 100%;
  border-radius: 3px 3px 0 0;
  background: linear-gradient(180deg, #e0764f, var(--color-brand));
  transition: height 0.25s ease;
}

.bar.zero {
  background: var(--color-line);
}

.bar-wrap:hover .bar {
  background: var(--color-brand);
}

.chart-axis {
  display: flex;
  justify-content: space-between;
  margin-top: 6px;
  font-size: 10px;
  color: var(--color-muted);
}

/* ===== 热销榜 ===== */
.top-list {
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.top-item {
  display: flex;
  align-items: center;
  gap: 10px;
}

.rank {
  width: 18px;
  height: 18px;
  flex-shrink: 0;
  border-radius: 6px;
  display: grid;
  place-items: center;
  font-size: 11px;
  color: var(--color-muted);
  background: var(--color-canvas);
}

.rank.first {
  background: var(--color-brand-soft);
  color: var(--color-brand);
  font-weight: 600;
}

.top-main {
  flex: 1;
  min-width: 0;
}

.top-line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  font-size: 13px;
}

.top-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.top-bar {
  height: 5px;
  margin-top: 4px;
  border-radius: 3px;
  background: var(--color-canvas);
  overflow: hidden;
}

.top-bar i {
  display: block;
  height: 100%;
  border-radius: 3px;
  background: var(--color-brand);
}

.top-amount {
  font-size: 12px;
  color: var(--color-muted);
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

/* ===== 库存预警 ===== */
.stock-list {
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
}

.stock-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.stock-hint {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--color-muted);
}

/* ===== 待处理订单 ===== */
.pending-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.pending-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 0;
  border-top: 1px dashed var(--color-line);
  font-size: 13px;
}

.pending-main {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex-wrap: wrap;
}

.pending-no {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.pending-side {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.link {
  color: var(--color-brand);
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 10px;
    margin-bottom: 14px;
  }

  .stat-card {
    padding: 12px 14px;
    border-radius: 12px;
    gap: 4px;
  }

  .stat-value {
    font-size: 22px;
  }

  .analytics-grid {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .card {
    padding: 14px;
    border-radius: 12px;
  }

  .header-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .header-actions :deep(.el-button) {
    flex: 1;
    min-height: 38px;
    margin: 0;
  }

  .chart {
    height: 110px;
    gap: 2px;
  }

  .chart-axis {
    font-size: 9px;
  }

  .pending-item {
    flex-wrap: wrap;
    gap: 6px;
  }

  .period-hint {
    flex-basis: 100%;
  }
}
</style>
