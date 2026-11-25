<script setup>
import { computed, ref, watch } from 'vue'

/**
 * 圆角缩略图：有图显示图片，无图或加载失败时用名称首字色块兜底。
 * 颜色由名称哈希决定，同一家店每次渲染颜色一致。
 */
const props = defineProps({
  src: { type: String, default: '' },
  name: { type: String, default: '' },
  size: { type: Number, default: 44 },
  radius: { type: Number, default: 10 }
})

const failed = ref(false)
watch(
  () => props.src,
  () => {
    failed.value = false
  }
)

const showImage = computed(() => Boolean(props.src) && !failed.value)
const initial = computed(() => (props.name || '?').trim().slice(0, 1) || '?')

const TONES = [
  { bg: '#fdf1ec', fg: '#c8552b' },
  { bg: '#edf2f9', fg: '#4a6fa5' },
  { bg: '#edf6ef', fg: '#4b7a55' },
  { bg: '#fbf0f6', fg: '#9c5b7d' },
  { bg: '#f8f2e7', fg: '#8a6a35' }
]

const tone = computed(() => {
  let hash = 0
  for (const ch of props.name || '') {
    hash = (hash * 31 + ch.codePointAt(0)) % 9973
  }
  return TONES[hash % TONES.length]
})

const boxStyle = computed(() => ({
  width: `${props.size}px`,
  height: `${props.size}px`,
  borderRadius: `${props.radius}px`
}))

const fallbackStyle = computed(() => ({
  ...boxStyle.value,
  background: tone.value.bg,
  color: tone.value.fg,
  fontSize: `${Math.round(props.size * 0.42)}px`
}))
</script>

<template>
  <img
    v-if="showImage"
    :src="src"
    :alt="name"
    :style="boxStyle"
    class="thumb"
    loading="lazy"
    @error="failed = true"
  />
  <span v-else class="thumb thumb-fallback" :style="fallbackStyle">{{ initial }}</span>
</template>

<style scoped>
.thumb {
  display: block;
  flex-shrink: 0;
  object-fit: cover;
}

.thumb-fallback {
  display: grid;
  place-items: center;
  font-weight: 600;
  line-height: 1;
  user-select: none;
}
</style>
