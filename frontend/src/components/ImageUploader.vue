<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { uploadApi } from '../api'
import EntityThumb from './EntityThumb.vue'

/**
 * 图片上传：点击方块或按钮选图，上传成功后把相对 URL 通过 v-model 抛给表单。
 * 只做前端预校验，真正的类型/大小校验在服务端（见 FileStorageService）。
 */
const props = defineProps({
  modelValue: { type: String, default: '' },
  /** 无图时的首字兜底用 */
  name: { type: String, default: '' },
  size: { type: Number, default: 88 },
  disabled: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const MAX_BYTES = 5 * 1024 * 1024
const uploading = ref(false)
const inputRef = ref(null)

const preview = computed(() => props.modelValue || '')

function pick() {
  if (props.disabled || uploading.value) return
  inputRef.value?.click()
}

async function onChange(event) {
  const file = event.target.files && event.target.files[0]
  // 清空 input，否则选同一个文件不会再触发 change
  event.target.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件')
    return
  }
  if (file.size > MAX_BYTES) {
    ElMessage.warning('图片不能超过 5MB')
    return
  }

  uploading.value = true
  try {
    const data = await uploadApi.image(file)
    emit('update:modelValue', data.url)
    ElMessage.success('图片已上传')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    uploading.value = false
  }
}

function clear() {
  emit('update:modelValue', '')
}
</script>

<template>
  <div class="image-uploader">
    <button
      type="button"
      class="thumb-btn"
      :style="{ width: `${size}px`, height: `${size}px` }"
      :disabled="disabled || uploading"
      @click="pick"
    >
      <EntityThumb v-if="preview" :src="preview" :name="name" :size="size" :radius="12" />
      <span v-else class="placeholder">
        <span class="plus">+</span>
        <span class="hint">上传图片</span>
      </span>
      <span v-if="uploading" class="uploading-mask">上传中…</span>
    </button>

    <div class="ops">
      <el-button size="small" :loading="uploading" :disabled="disabled" @click="pick">
        {{ preview ? '更换图片' : '选择图片' }}
      </el-button>
      <el-button v-if="preview" size="small" text :disabled="disabled || uploading" @click="clear">
        移除
      </el-button>
      <p class="tip">JPG / PNG / WebP / GIF，≤ 5MB</p>
    </div>

    <input
      ref="inputRef"
      type="file"
      class="file-input"
      accept="image/jpeg,image/png,image/webp,image/gif"
      @change="onChange"
    />
  </div>
</template>

<style scoped>
.image-uploader {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.thumb-btn {
  position: relative;
  padding: 0;
  border: 1px dashed var(--color-line);
  border-radius: 12px;
  background: var(--color-canvas);
  cursor: pointer;
  overflow: hidden;
  flex-shrink: 0;
  transition: border-color 0.15s;
}

.thumb-btn:hover:not(:disabled) {
  border-color: var(--color-brand);
}

.thumb-btn:disabled {
  cursor: not-allowed;
}

.placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  width: 100%;
  height: 100%;
  color: var(--color-muted);
}

.plus {
  font-size: 20px;
  line-height: 1;
}

.hint {
  font-size: 11px;
}

.uploading-mask {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, 0.82);
  font-size: 12px;
  color: var(--color-brand);
}

.ops {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.tip {
  flex-basis: 100%;
  margin: 0;
  font-size: 12px;
  color: var(--color-muted);
}

.file-input {
  display: none;
}

@media (max-width: 767px) {
  .image-uploader {
    flex-direction: column;
    gap: 8px;
  }
}
</style>
