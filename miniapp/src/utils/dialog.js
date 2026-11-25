/**
 * 统一的确认弹窗。
 *
 * <p>为什么必须封装：微信小程序 `wx.showModal` 的 `confirmText` / `cancelText`
 * <strong>最多 4 个字符</strong>，超出后整个 API 会<strong>静默失败</strong>——
 * 不弹窗、不触发 success / fail、控制台也没有任何报错。
 * 调用方看到的现象就是「按钮点了完全没反应」，极难定位。
 * 项目里曾经因为 `'取消并退款'`（5 字）导致退款按钮失效，就是踩在这里。
 *
 * <p>本模块把按钮文案统一压到 4 字以内，并在开发期用 console.warn 提示调用方，
 * 让超长文案暴露在编译期日志里，而不是变成线上的「点不动」。
 *
 * <pre>
 * const ok = await confirmAction({
 *   title: '取消订单',
 *   content: '确定要取消这笔订单吗？',
 *   confirmText: '确认取消'
 * })
 * if (!ok) return
 * </pre>
 */
const MAX_BTN_TEXT = 4

/**
 * 把按钮文案压到微信允许的长度。
 * 超长时截断并告警，调用方据此修正文案，而不是让弹窗彻底不出现。
 */
function safeButtonText(text, fallback) {
  const raw = text === undefined || text === null || text === '' ? fallback : String(text)
  if (raw.length > MAX_BTN_TEXT) {
    console.warn(
      `[dialog] 按钮文案「${raw}」共 ${raw.length} 字，超过微信上限 ${MAX_BTN_TEXT} 字，` +
        `已截断为「${raw.slice(0, MAX_BTN_TEXT)}」。请直接传入不超过 ${MAX_BTN_TEXT} 字的文案。`
    )
    return raw.slice(0, MAX_BTN_TEXT)
  }
  return raw
}

/**
 * 弹出确认框。
 *
 * @param {object} options
 * @param {string} [options.title] 标题
 * @param {string} [options.content] 正文
 * @param {string} [options.confirmText] 确认按钮文案（超过 4 字会被截断）
 * @param {string} [options.cancelText] 取消按钮文案（超过 4 字会被截断）
 * @returns {Promise<boolean>} 用户点确认为 true，点取消 / 关闭 / 异常均为 false
 */
export function confirmAction({ title = '提示', content = '', confirmText = '确定', cancelText = '取消' } = {}) {
  const options = {
    title,
    content,
    confirmText: safeButtonText(confirmText, '确定'),
    cancelText: safeButtonText(cancelText, '取消'),
    showCancel: true
  }

  return new Promise((resolve) => {
    // 小程序端 uni 与 wx 等价；H5 端只有 uni，故以 uni 优先，wx 兜底
    let host = null
    if (typeof uni !== 'undefined' && typeof uni.showModal === 'function') {
      host = uni
    } else if (typeof wx !== 'undefined' && typeof wx.showModal === 'function') {
      host = wx
    }

    if (!host) {
      // 两个都不可用时不能静默卡住：按「取消」处理，并明确告知用户
      if (typeof uni !== 'undefined' && typeof uni.showToast === 'function') {
        uni.showToast({ title: '当前环境无法弹出确认框', icon: 'none' })
      }
      resolve(false)
      return
    }

    host.showModal({
      ...options,
      success: (res) => resolve(Boolean(res && res.confirm)),
      fail: () => resolve(false)
    })
  })
}

export default confirmAction
