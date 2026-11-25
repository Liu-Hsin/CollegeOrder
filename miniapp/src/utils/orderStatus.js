export const ORDER_STATUS_META = {
  PENDING_PAYMENT: { label: '待支付', type: 'warning', hint: '请尽快完成支付' },
  PAID: { label: '待接单', type: 'primary', hint: '已支付，等待商家接单' },
  ACCEPTED: { label: '制作中', type: 'primary', hint: '商家已接单，正在制作' },
  READY: { label: '待取餐', type: 'success', hint: '餐品已出餐，请凭取餐码取餐' },
  COMPLETED: { label: '已完成', type: 'info', hint: '订单已完成' },
  CANCELLED: { label: '已取消', type: 'info', hint: '订单已取消' },
  REFUNDED: { label: '已退款', type: 'danger', hint: '款项已原路退回' }
}

export function statusMeta(status) {
  return ORDER_STATUS_META[status] || { label: status, type: 'info', hint: '' }
}

/** 状态对应的标签色（小程序端不用 el-tag，用样式类名） */
export function statusColor(status) {
  const type = statusMeta(status).type
  return {
    warning: '#d97706',
    primary: '#2f6fed',
    success: '#0f6e56',
    info: '#8a8f99',
    danger: '#d9480f'
  }[type] || '#8a8f99'
}
