<script setup>
import { computed } from 'vue'

/**
 * 小票打印，两种版式：
 * - slip（默认）：接单时打的两联，第一联后厨（只有菜名数量），第二联顾客（取餐码 + 金额）
 * - invoice：订单已完成后的结账单，只打一联，给顾客留档
 * 通过 Teleport 挂到 body，打印时由 main.css 里的 @media print 隐藏应用本体。
 */
const props = defineProps({
  order: { type: Object, required: true },
  variant: {
    type: String,
    default: 'slip',
    validator: (v) => ['slip', 'invoice'].includes(v)
  }
})

const isDelivery = computed(() => props.order.orderType === 'DELIVERY')
const isInvoice = computed(() => props.variant === 'invoice')

/** 单号太长，后厨只认后 6 位 */
const shortNo = computed(() => String(props.order.orderNo || '').slice(-6))

const timeText = computed(() => {
  const d = new Date(props.order.createdAt)
  if (Number.isNaN(d.getTime())) return ''
  const p = (n) => String(n).padStart(2, '0')
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
})

const money = (v) => Number(v || 0).toFixed(2)

/** 预约取餐时间（仅教师订单非空），格式 11-24 15:30 */
const pickupText = computed(() => {
  if (!props.order.expectedPickupAt) return ''
  const d = new Date(props.order.expectedPickupAt)
  if (Number.isNaN(d.getTime())) return ''
  const p = (n) => String(n).padStart(2, '0')
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
})

const hasDiscount = computed(() => Number(props.order.discountAmount) > 0)

/** 结账单上印「共 N 件」 */
const totalQuantity = computed(() =>
  (props.order.items || []).reduce((sum, i) => sum + Number(i.quantity || 0), 0)
)
</script>

<template>
  <Teleport to="body">
    <div class="print-sheet">
      <!-- ============ 接单两联：后厨 + 顾客 ============ -->
      <template v-if="!isInvoice">
        <section class="tk">
          <div class="tk-shop">{{ order.shopName }}</div>
          <div class="tk-kind">后厨单</div>

          <div class="tk-rule" />

          <div class="tk-row">
            <span>单号</span><span class="tk-num">{{ shortNo }}</span>
          </div>
          <div class="tk-row">
            <span>下单</span><span class="tk-num">{{ timeText }}</span>
          </div>
          <div class="tk-row">
            <span>方式</span><span>{{ isDelivery ? '配送' : '到店自提' }}</span>
          </div>

          <!-- 预约单：后厨按预约时间备餐，必须醒目 -->
          <div v-if="pickupText" class="tk-reserve">预约 {{ pickupText }} 出餐</div>

          <div class="tk-rule" />

          <ul class="tk-items tk-kitchen">
            <li v-for="(item, idx) in order.items" :key="idx">
              <span class="tk-name">{{ item.dishName }}</span>
              <span class="tk-qty">×{{ item.quantity }}</span>
            </li>
          </ul>

          <div v-if="order.remark" class="tk-note">备注：{{ order.remark }}</div>

          <div class="tk-rule" />

          <div class="tk-tip">按单出餐 · 出餐后连同取餐联交至取餐口</div>
        </section>

        <div class="tk-cut">- - - - - - - - - - - - - - - -</div>

        <section class="tk">
          <div class="tk-shop">{{ order.shopName }}</div>
          <div class="tk-kind">{{ isDelivery ? '配送单' : '取餐凭证' }}</div>

          <template v-if="order.pickupCode">
            <div class="tk-code">{{ order.pickupCode }}</div>
            <div class="tk-code-label">取餐码</div>
          </template>

          <div class="tk-rule" />

          <div class="tk-row">
            <span>单号</span><span class="tk-num">{{ order.orderNo }}</span>
          </div>
          <div class="tk-row">
            <span>下单</span><span class="tk-num">{{ timeText }}</span>
          </div>
          <div v-if="pickupText" class="tk-row">
            <span>预约取餐</span><span class="tk-num">{{ pickupText }}</span>
          </div>

          <div class="tk-rule" />

          <ul class="tk-items">
            <li v-for="(item, idx) in order.items" :key="idx">
              <span class="tk-name">{{ item.dishName }}</span>
              <span class="tk-qty">×{{ item.quantity }}</span>
              <span class="tk-price">¥{{ money(item.subtotal) }}</span>
            </li>
          </ul>

          <div v-if="hasDiscount" class="tk-discount">
            <span>教师优惠</span>
            <span class="tk-num">-¥{{ money(order.discountAmount) }}</span>
          </div>

          <div class="tk-total">
            <span>合计</span>
            <span class="tk-num">¥{{ money(order.totalAmount) }}</span>
          </div>

          <div v-if="isDelivery && order.addressSnapshot" class="tk-addr">
            送至：{{ order.addressSnapshot }}
          </div>
          <div v-if="order.remark" class="tk-note">备注：{{ order.remark }}</div>

          <div class="tk-rule" />

          <div class="tk-tip">
            {{ isDelivery ? '请核对地址后配送，交餐时收回此联' : '请凭此单到档口取餐，取餐后此联作废' }}
          </div>
        </section>
      </template>

      <!-- ============ 已完成：结账单（单联，给顾客留档） ============ -->
      <section v-else class="tk tk-invoice">
        <div class="tk-shop">{{ order.shopName }}</div>
        <div class="tk-kind">结账单</div>

        <div class="tk-rule" />

        <div class="tk-row">
          <span>单号</span><span class="tk-num">{{ order.orderNo }}</span>
        </div>
        <div class="tk-row">
          <span>下单</span><span class="tk-num">{{ timeText }}</span>
        </div>
        <div class="tk-row">
          <span>方式</span>
          <span>
            {{ isDelivery ? '配送' : '到店自提' }}
            <template v-if="!isDelivery && order.pickupCode"> · 取餐码 {{ order.pickupCode }}</template>
          </span>
        </div>

        <div class="tk-rule" />

        <ul class="tk-items tk-invoice-items">
          <li v-for="(item, idx) in order.items" :key="idx">
            <span class="tk-name">{{ item.dishName }}</span>
            <span class="tk-qty">×{{ item.quantity }}</span>
            <span class="tk-price">¥{{ money(item.subtotal) }}</span>
          </li>
        </ul>

        <div class="tk-sub">
          <span>共 {{ totalQuantity }} 件</span>
          <span class="tk-num">小计 ¥{{ money(Number(order.totalAmount) + Number(order.discountAmount || 0)) }}</span>
        </div>

        <div v-if="hasDiscount" class="tk-discount">
          <span>教师优惠</span>
          <span class="tk-num">-¥{{ money(order.discountAmount) }}</span>
        </div>

        <div class="tk-total">
          <span>实付</span>
          <span class="tk-num">¥{{ money(order.totalAmount) }}</span>
        </div>

        <div class="tk-pay">
          <div class="tk-row">
            <span>支付方式</span><span>在线支付（模拟）</span>
          </div>
          <div class="tk-row">
            <span>订单状态</span><span>已完成</span>
          </div>
          <div v-if="isDelivery && order.addressSnapshot" class="tk-pay-addr">
            送至：{{ order.addressSnapshot }}
          </div>
          <div v-if="order.remark" class="tk-row">
            <span>备注</span><span>{{ order.remark }}</span>
          </div>
        </div>

        <div class="tk-rule" />

        <div class="tk-thanks">感谢惠顾，欢迎再次光临</div>
        <!-- 拆成两行写死断句：10px 字号下整句会折出孤零零的「票」字 -->
        <div class="tk-tip">
          本单为消费结账记录，非税务发票<br />如需报销请向商家索取发票
        </div>
      </section>
    </div>
  </Teleport>
</template>

<style scoped>
/*
 * 热敏小票排版：80mm 纸，实际内容宽 72mm。
 * 统一用等宽数字，数量与金额才能上下对齐。
 */
.tk {
  width: 72mm;
  margin: 0 auto;
  padding: 2mm 0;
  color: #000;
  font-family: 'PingFang SC', 'Microsoft YaHei', 'SimSun', monospace;
  font-size: 12px;
  line-height: 1.45;
  -webkit-print-color-adjust: exact;
  print-color-adjust: exact;
}

.tk-shop {
  font-size: 13px;
  font-weight: 600;
  text-align: center;
  letter-spacing: 0.5px;
}

.tk-kind {
  margin-top: 2px;
  font-size: 14px;
  font-weight: 700;
  text-align: center;
  letter-spacing: 4px;
}

.tk-rule {
  height: 1px;
  margin: 3mm 0;
  border-top: 1px dashed #000;
}

.tk-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  line-height: 1.6;
}

/*
 * 标签列固定不换行：值很长时（配送地址、备注），
 * 默认 flex-shrink 会把「送至」挤成竖排的「送 / 至」。
 */
.tk-row > span:first-child {
  flex: 0 0 auto;
  white-space: nowrap;
}

.tk-num {
  font-variant-numeric: tabular-nums;
}

.tk-items {
  list-style: none;
  margin: 0;
  padding: 0;
}

.tk-items li {
  display: grid;
  grid-template-columns: 1fr auto auto;
  gap: 6px;
  padding: 1mm 0;
}

/* 后厨单不印价格，只留菜名和数量，字号加大方便灶台看 */
.tk-kitchen li {
  grid-template-columns: 1fr auto;
  font-size: 15px;
  font-weight: 600;
  padding: 1.5mm 0;
}

.tk-name {
  min-width: 0;
  word-break: break-all;
}

.tk-qty {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.tk-price {
  min-width: 16mm;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.tk-total {
  display: flex;
  justify-content: space-between;
  margin-top: 1mm;
  padding-top: 1.5mm;
  border-top: 1px solid #000;
  font-size: 14px;
  font-weight: 700;
}

.tk-code {
  margin: 1mm 0 0;
  text-align: center;
  font-size: 34px;
  font-weight: 700;
  letter-spacing: 4px;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.tk-code-label {
  text-align: center;
  font-size: 10px;
  letter-spacing: 2px;
}

.tk-note {
  margin-top: 2mm;
  padding: 1.5mm 2mm;
  border: 1px solid #000;
  font-size: 12px;
  font-weight: 600;
  word-break: break-all;
}

.tk-addr {
  margin-top: 2mm;
  font-size: 11px;
  word-break: break-all;
}

/* 预约单提示框：后厨一眼识别，别提前做出餐 */
.tk-reserve {
  margin-top: 2mm;
  padding: 1.5mm 2mm;
  border: 2px solid #000;
  font-size: 14px;
  font-weight: 700;
  text-align: center;
}

/* 教师优惠行：虚线上方，比合计小一号 */
.tk-discount {
  display: flex;
  justify-content: space-between;
  margin-top: 1mm;
  padding-top: 1mm;
  border-top: 1px dashed #000;
  font-size: 11px;
}

.tk-tip {
  margin-top: 1mm;
  text-align: center;
  font-size: 10px;
  line-height: 1.4;
}

/* 两联之间的裁切提示 */
.tk-cut {
  width: 72mm;
  margin: 2mm auto;
  text-align: center;
  font-family: monospace;
  font-size: 10px;
  color: #000;
  letter-spacing: -1px;
}

/* ============ 结账单（已完成订单，单联） ============ */
.tk-invoice .tk-kind {
  letter-spacing: 3px;
}

.tk-invoice-items li {
  padding: 0.8mm 0;
}

.tk-sub {
  display: flex;
  justify-content: space-between;
  margin-top: 1mm;
  padding-top: 1mm;
  border-top: 1px dashed #000;
  font-size: 11px;
}

.tk-pay {
  margin-top: 2mm;
  padding: 1.5mm 2mm;
  border: 1px solid #000;
  font-size: 10.5px;
}

.tk-pay .tk-row {
  font-size: 10.5px;
}

/*
 * 配送地址单独占一行，不与标签分列。
 * 之前放在两列的 .tk-row 里，长地址会把数字「412」拆成「41 / 2」。
 */
.tk-pay-addr {
  margin-top: 1mm;
  padding-top: 1mm;
  border-top: 1px dotted #000;
  font-size: 10.5px;
  line-height: 1.45;
  word-break: normal;
}

.tk-thanks {
  margin-top: 1mm;
  text-align: center;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 1px;
}
</style>
