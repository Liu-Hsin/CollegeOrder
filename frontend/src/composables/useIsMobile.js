import { onBeforeUnmount, onMounted, ref } from 'vue'

/**
 * 断点判断：默认 < 768px 视为移动端。
 *
 * 用 matchMedia 而非 resize 监听：只在跨过断点时触发一次，
 * 不会在滚动/拖动窗口时反复重排。初始值同步读取，避免首帧渲染成桌面布局再闪一下。
 */
export function useIsMobile(breakpoint = 768) {
  const query = `(max-width: ${breakpoint - 1}px)`
  const isMobile = ref(
    typeof window !== 'undefined' && window.matchMedia(query).matches
  )

  let mql = null
  let onChange = null

  onMounted(() => {
    mql = window.matchMedia(query)
    isMobile.value = mql.matches
    onChange = (event) => {
      isMobile.value = event.matches
    }
    // Safari 13 及以下只支持 addListener
    if (mql.addEventListener) {
      mql.addEventListener('change', onChange)
    } else {
      mql.addListener(onChange)
    }
  })

  onBeforeUnmount(() => {
    if (!mql || !onChange) return
    if (mql.removeEventListener) {
      mql.removeEventListener('change', onChange)
    } else {
      mql.removeListener(onChange)
    }
  })

  return isMobile
}
