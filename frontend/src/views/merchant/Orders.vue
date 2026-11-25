<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { merchantApi } from '../../api'
import { statusMeta } from '../../utils/orderStatus'
import OrderTicket from '../../components/OrderTicket.vue'

const orders = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const statusFilter = ref('')
const loading = ref(false)
/** 待打印的订单；渲染到 Teleport 的 .print-sheet 后由 window.print() 输出 */
const printOrder = ref(null)
let printFallback = null

const statusOptions = [
  { value: '', label: '全部' },
  { value: 'PAID', label: '待接单' },
  { value: 'ACCEPTED', label: '制作中' },
  { value: 'READY', label: '待取餐' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'REFUNDED', label: '已退款' }
]

async function load() {
  loading.value = true
  try {
    const data = await merchantApi.orders(statusFilter.value, page.value, size)
    orders.value = data.items
    total.value = data.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

/**
 * 打印两联小票（后厨单 + 取餐凭证）。
 * window.print() 是同步阻塞的，但内容必须先渲染完再调用，否则会印出空白页。
 * 清理挂在 afterprint 上；个别浏览器不触发时用定时器兜底。
 */
async function printTicket(order) {
  printOrder.value = order
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 120))

  const cleanup = () => {
    printOrder.value = null
    clearTimeout(printFallback)
    window.removeEventListener('afterprint', cleanup)
  }
  window.addEventListener('afterprint', cleanup)
  printFallback = setTimeout(cleanup, 4000)

  window.print()
}

async function act(action, order, successText) {
  try {
    if (action === 'reject') {
      let reason = ''
      try {
        const result = await ElMessageBox.prompt('请填写拒单原因', '拒单', {
          confirmButtonText: '确认拒单',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：食材售罄'
        })
        reason = result.value
      } catch {
        return
      }
      await merchantApi.rejectOrder(order.id, reason)
    } else if (action === 'accept') {
      await merchantApi.acceptOrder(order.id)
    } else if (action === 'ready') {
      await merchantApi.readyOrder(order.id)
    } else if (action === 'complete') {
      await merchantApi.completeOrder(order.id)
    }
    ElMessage.success(successText)
    await load()
    // 接单即出单：后厨要立刻拿到单子，不能等用户再点一次
    if (action === 'accept') {
      await printTicket(order)
    }
  } catch (error) {
    ElMessage.error(error.message)
  }
}

function changeStatus(value) {
  statusFilter.value = value
  page.value = 1
  load()
}

function changePage(next) {
  page.value = next
  load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">订单管理</h1>
        <p class="page-subtitle">共 {{ total }} 笔订单</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div class="filter-bar">
      <el-radio-group v-model="statusFilter" @change="changeStatus">
        <el-radio-button v-for="opt in statusOptions" :key="opt.value" :value="opt.value">
          {{ opt.label }}
        </el-radio-button>
      </el-radio-group>
    </div>

    <div v-loading="loading">
      <div v-if="orders.length === 0 && !loading" class="empty-block">该状态下暂无订单</div>

      <div v-else class="order-list">
        <article v-for="order in orders" :key="order.id" class="order-card">
          <header class="order-head">
            <div class="order-head-left">
              <span class="order-no">{{ order.orderNo }}</span>
              <el-tag :type="statusMeta(order.status).type" size="small" effect="light">
                {{ statusMeta(order.status).label }}
              </el-tag>
              <el-tag size="small" effect="plain">{{ order.orderTypeLabel }}</el-tag>
            </div>
            <span class="muted">{{ new Date(order.createdAt).toLocaleString('zh-CN') }}</span>
          </header>

          <div class="order-body">
            <ul class="item-lines">
              <li v-for="item in order.items" :key="item.dishId">
                <span class="dish-name">{{ item.dishName }}</span>
                <span class="muted qty">× {{ item.quantity }}</span>
                <span class="muted amount">¥{{ Number(item.subtotal).toFixed(2) }}</span>
              </li>
            </ul>
            <div class="order-extras">
              <div v-if="order.addressSnapshot" class="extra-line">
                <span class="muted">配送</span>{{ order.addressSnapshot }}
              </div>
              <div v-if="order.remark" class="extra-line">
                <span class="muted">备注</span>{{ order.remark }}
              </div>
              <div v-if="order.pickupCode" class="extra-line">
                <span class="muted">取餐码</span><strong>{{ order.pickupCode }}</strong>
              </div>
            </div>
          </div>

          <footer class="order-foot">
            <span class="price total">¥{{ Number(order.totalAmount).toFixed(2) }}</span>
            <div class="actions">
              <el-button
                v-if="['ACCEPTED', 'READY', 'COMPLETED'].includes(order.status)"
                size="small"
                text
                @click="printTicket(order)"
              >
                {{ order.status === 'COMPLETED' ? '打印结账单' : '打印小票' }}
              </el-button>
              <template v-if="order.status === 'PAID'">
                <el-button size="small" type="primary" @click="act('accept', order, '已接单')">
                  接单并打印
                </el-button>
                <el-button size="small" @click="act('reject', order, '已拒单并退款')">拒单</el-button>
              </template>
              <el-button
                v-if="order.status === 'ACCEPTED'"
                size="small"
                type="primary"
                @click="act('ready', order, '已出餐，等待取餐')"
              >
                出餐
              </el-button>
              <el-button
                v-if="order.status === 'READY'"
                size="small"
                type="success"
                @click="act('complete', order, '订单已完成')"
              >
                已完成取餐
              </el-button>
            </div>
          </footer>
        </article>
      </div>

      <div v-if="total > size" class="pager">
        <el-pagination
          layout="prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </div>

    <!-- 打印内容：Teleport 到 body，打印时只显示它。
         已完成订单只打一联结账单，其余状态仍是后厨 + 取餐两联 -->
    <OrderTicket
      v-if="printOrder"
      :order="printOrder"
      :variant="printOrder.status === 'COMPLETED' ? 'invoice' : 'slip'"
    />
  </div>
</template>

<style scoped>
.filter-bar {
  margin-bottom: 16px;
  overflow-x: auto;
}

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
  flex-wrap: wrap;
  padding-bottom: 12px;
  border-bottom: 1px dashed var(--color-line);
}

.order-head-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.order-no {
  font-size: 14px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.order-body {
  display: grid;
  /*
   * 右侧信息列必须固定宽度：用 auto 时每张卡按自己的内容算宽度，
   * 地址长的卡会把金额列往左推，卡片之间的 ¥ 金额就上下对不齐。
   */
  grid-template-columns: minmax(0, 1fr) 216px;
  gap: 20px;
  padding: 12px 0;
}

.item-lines {
  list-style: none;
  margin: 0;
  padding: 0;
  /*
   * 整个列表是一个网格，li 用 display: contents 把三个 span 直接交给父级网格。
   * 之前每个 li 各自成 grid，auto 列按"本行内容"算宽度，
   * ¥8.00 和 ¥15.00 的右边缘就各对各的，看着像没对齐。
   */
  display: grid;
  /* 数量与金额两列也固定宽度，卡片之间才能严格同一列 */
  grid-template-columns: minmax(0, 1fr) 56px 80px;
  column-gap: 14px;
  row-gap: 7px;
  align-items: baseline;
  font-size: 13px;
}

.item-lines li {
  display: contents;
}

.dish-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-lines .qty,
.item-lines .amount {
  text-align: right;
  /* 等宽数字：¥8.00 和 ¥15.00 的位数不同也能对齐个位 */
  font-variant-numeric: tabular-nums;
}

.order-extras {
  display: flex;
  flex-direction: column;
  gap: 7px;
  font-size: 12px;
  /* 宽度由父级固定列决定，这里只负责内容换行与分隔线 */
  min-width: 0;
  align-self: start;
  padding-left: 18px;
  border-left: 1px dashed var(--color-line);
}

.extra-line {
  display: flex;
  gap: 8px;
  align-items: baseline;
}

.order-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px dashed var(--color-line);
}

.total {
  font-size: 17px;
}

.actions {
  display: flex;
  gap: 8px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

@media (max-width: 760px) {
  .order-body {
    grid-template-columns: 1fr;
  }

  /* 单列时左侧竖线失去意义，改成顶部虚线 + 横向标签，省一行高度 */
  .order-extras {
    padding-left: 0;
    padding-top: 10px;
    border-left: 0;
    border-top: 1px dashed var(--color-line);
    flex-direction: row;
    flex-wrap: wrap;
    gap: 6px 16px;
  }
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  /* 状态筛选原生化：横向滑动，不换行挤压 */
  .filter-bar {
    margin: 0 -12px 12px;
    padding: 0 12px;
  }

  .filter-bar :deep(.el-radio-group) {
    flex-wrap: nowrap;
  }

  .filter-bar :deep(.el-radio-button__inner) {
    padding: 8px 12px;
    font-size: 13px;
  }

  .order-list {
    gap: 10px;
  }

  .order-card {
    padding: 12px 14px;
    border-radius: 12px;
  }

  .order-head {
    gap: 8px;
    padding-bottom: 10px;
  }

  .order-head-left {
    flex-wrap: wrap;
    gap: 6px;
  }

  .order-no {
    font-size: 13px;
    word-break: break-all;
  }

  .order-body {
    gap: 10px;
    padding: 10px 0;
  }

  .item-lines {
    font-size: 12px;
    gap: 4px;
  }

  .order-extras {
    min-width: 0;
    gap: 4px;
  }

  .extra-line {
    font-size: 12px;
    flex-wrap: wrap;
  }

  /* 接单/出餐是商家的核心动作，按钮占满整行方便单手点击 */
  .order-foot {
    flex-wrap: wrap;
    gap: 10px;
    padding-top: 10px;
  }

  .actions {
    width: 100%;
    gap: 8px;
  }

  .actions :deep(.el-button) {
    flex: 1;
    min-height: 40px;
    margin: 0;
    font-size: 14px;
  }

  .pager {
    margin-top: 16px;
  }
}
</style>
