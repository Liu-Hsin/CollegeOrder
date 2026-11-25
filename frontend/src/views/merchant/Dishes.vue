<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { merchantApi, configApi } from '../../api'
import { useIsMobile } from '../../composables/useIsMobile'
import ImageUploader from '../../components/ImageUploader.vue'

const dishes = ref([])
const categories = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const categoryDialogVisible = ref(false)
const isMobile = useIsMobile()
const editingId = ref(null)
const formRef = ref(null)
const newCategory = reactive({ name: '', sortOrder: 0 })

const form = reactive({
  name: '',
  description: '',
  image: '',
  price: 10,
  stock: 50,
  categoryId: null,
  status: 'ON_SALE'
})

const rules = {
  name: [{ required: true, message: '请输入餐品名称', trigger: 'blur' }],
  price: [{ required: true, message: '请输入价格', trigger: 'blur' }]
}

const categoryMap = computed(() =>
  Object.fromEntries(categories.value.map((c) => [c.id, c.name]))
)

const stats = computed(() => ({
  total: dishes.value.length,
  onSale: dishes.value.filter((d) => d.status === 'ON_SALE').length,
  soldOut: dishes.value.filter((d) => d.stock === 0).length
}))

/**
 * 库存预警阈值：真实值由 /api/public/app-config 下发（后端 app.stock.low-threshold），
 * 这里的 5 只是接口未返回时的兜底，避免首屏没有阈值可判断。
 */
const lowStockThreshold = ref(5)
const lowStockDishes = computed(() =>
  dishes.value
    .filter((dish) => dish.status === 'ON_SALE' && dish.stock <= lowStockThreshold.value)
    .sort((a, b) => a.stock - b.stock)
)

async function load() {
  loading.value = true
  try {
    const [dishList, categoryList] = await Promise.all([
      merchantApi.dishes(),
      merchantApi.categories()
    ])
    dishes.value = dishList
    categories.value = categoryList
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    name: '',
    description: '',
    image: '',
    price: 10,
    stock: 50,
    categoryId: categories.value[0]?.id ?? null,
    status: 'ON_SALE'
  })
  dialogVisible.value = true
}

function openEdit(dish) {
  editingId.value = dish.id
  Object.assign(form, {
    name: dish.name,
    description: dish.description || '',
    image: dish.image || '',
    price: Number(dish.price),
    stock: dish.stock,
    categoryId: dish.categoryId ?? null,
    status: dish.status
  })
  dialogVisible.value = true
}

async function save() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      description: form.description || null,
      image: form.image || null,
      price: form.price,
      stock: form.stock,
      categoryId: form.categoryId,
      status: form.status
    }
    if (editingId.value) {
      await merchantApi.updateDish(editingId.value, payload)
    } else {
      await merchantApi.createDish(payload)
    }
    ElMessage.success('餐品已保存')
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    saving.value = false
  }
}

async function toggleStatus(dish) {
  const target = dish.status === 'ON_SALE' ? 'OFF_SALE' : 'ON_SALE'
  try {
    await merchantApi.updateDishStatus(dish.id, target)
    dish.status = target
    ElMessage.success(target === 'ON_SALE' ? '已上架' : '已下架')
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function changeStock(dish, value) {
  const stock = Number(value)
  if (!Number.isInteger(stock) || stock < 0) {
    ElMessage.warning('库存必须是非负整数')
    await load()
    return
  }
  try {
    await merchantApi.updateStock(dish.id, stock)
    dish.stock = stock
    ElMessage.success('库存已更新')
  } catch (error) {
    ElMessage.error(error.message)
    await load()
  }
}

async function remove(dish) {
  try {
    await ElMessageBox.confirm(`确定删除「${dish.name}」吗？历史订单不受影响。`, '删除餐品', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await merchantApi.deleteDish(dish.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function addCategory() {
  if (!newCategory.name.trim()) {
    ElMessage.warning('请输入分类名称')
    return
  }
  try {
    await merchantApi.createCategory({ ...newCategory, name: newCategory.name.trim() })
    ElMessage.success('分类已添加')
    newCategory.name = ''
    newCategory.sortOrder = 0
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function removeCategory(category) {
  try {
    await ElMessageBox.confirm(`删除分类「${category.name}」？该分类下的餐品会变为未分类。`, '删除分类', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await merchantApi.deleteCategory(category.id)
    ElMessage.success('分类已删除')
    await load()
  } catch (error) {
    ElMessage.error(error.message)
  }
}

/** 阈值来自后端配置，取不到就沿用兜底值，不影响页面其余功能 */
async function loadThreshold() {
  try {
    const config = await configApi.appConfig()
    if (config?.lowStockThreshold != null) {
      lowStockThreshold.value = config.lowStockThreshold
    }
  } catch {
    // 配置接口失败不该阻塞餐品管理，静默使用兜底值
  }
}

onMounted(() => {
  load()
  loadThreshold()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-header">
      <div>
        <h1 class="page-title">餐品管理</h1>
        <p class="page-subtitle">
          共 {{ stats.total }} 道餐品 · 在售 {{ stats.onSale }} · 售罄 {{ stats.soldOut }}
        </p>
      </div>
      <div class="header-actions">
        <el-button @click="categoryDialogVisible = true">分类管理</el-button>
        <el-button type="primary" :icon="Plus" @click="openCreate">新增餐品</el-button>
      </div>
    </div>

    <el-alert
      v-if="lowStockDishes.length > 0"
      type="warning"
      :closable="false"
      class="stock-alert"
      :title="`${lowStockDishes.length} 个在售餐品库存不足（≤ ${lowStockThreshold}）：${lowStockDishes
        .map((d) => `${d.name} ${d.stock}`)
        .join('、')}`"
    />

    <div v-if="dishes.length === 0 && !loading" class="empty-block">
      还没有餐品，点右上角新增第一道菜
    </div>

    <!-- 移动端：卡片视图，避免 7 列表格在手机上横向滚动 -->
    <div v-else-if="isMobile" class="dish-cards">
      <article v-for="row in dishes" :key="row.id" class="dish-card">
        <div class="dc-head">
          <div class="dc-title">
            <span class="dc-name">{{ row.name }}</span>
            <span class="muted dc-desc">{{ row.description || '—' }}</span>
          </div>
          <el-tag
            :type="row.status === 'ON_SALE' ? 'success' : 'info'"
            size="small"
            effect="light"
          >
            {{ row.status === 'ON_SALE' ? '在售' : '已下架' }}
          </el-tag>
        </div>

        <div class="dc-meta">
          <span class="price">¥{{ Number(row.price).toFixed(2) }}</span>
          <span class="muted">{{ categoryMap[row.categoryId] || '未分类' }}</span>
          <span class="muted">销量 {{ row.salesCount }}</span>
        </div>

        <div class="dc-stock">
          <span class="muted">库存</span>
          <el-input-number
            :model-value="row.stock"
            :min="0"
            :max="9999"
            size="small"
            controls-position="right"
            @change="(value) => changeStock(row, value)"
          />
          <el-tag
            v-if="row.stock <= lowStockThreshold"
            :type="row.stock === 0 ? 'danger' : 'warning'"
            size="small"
            effect="light"
          >
            {{ row.stock === 0 ? '售罄' : '偏低' }}
          </el-tag>
        </div>

        <div class="dc-actions">
          <el-button size="small" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" @click="toggleStatus(row)">
            {{ row.status === 'ON_SALE' ? '下架' : '上架' }}
          </el-button>
          <el-button size="small" type="danger" plain @click="remove(row)">删除</el-button>
        </div>
      </article>
    </div>

    <el-table v-else :data="dishes" border stripe class="dish-table">
      <el-table-column prop="name" label="餐品" min-width="180">
        <template #default="{ row }">
          <div class="cell-name">
            <span class="name">{{ row.name }}</span>
            <span class="muted desc">{{ row.description || '—' }}</span>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="分类" width="110">
        <template #default="{ row }">
          {{ categoryMap[row.categoryId] || '未分类' }}
        </template>
      </el-table-column>

      <el-table-column label="价格" width="100">
        <template #default="{ row }">
          <span class="price">¥{{ Number(row.price).toFixed(2) }}</span>
        </template>
      </el-table-column>

      <el-table-column label="库存" width="170">
        <template #default="{ row }">
          <div class="stock-cell">
            <el-input-number
              :model-value="row.stock"
              :min="0"
              :max="9999"
              size="small"
              controls-position="right"
              @change="(value) => changeStock(row, value)"
            />
            <el-tag
              v-if="row.stock <= lowStockThreshold"
              :type="row.stock === 0 ? 'danger' : 'warning'"
              size="small"
              effect="light"
            >
              {{ row.stock === 0 ? '售罄' : '偏低' }}
            </el-tag>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="销量" width="80" align="center">
        <template #default="{ row }">{{ row.salesCount }}</template>
      </el-table-column>

      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag
            :type="row.status === 'ON_SALE' ? 'success' : 'info'"
            size="small"
            effect="light"
          >
            {{ row.status === 'ON_SALE' ? '在售' : '已下架' }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column label="操作" width="190" align="right">
        <template #default="{ row }">
          <el-button size="small" text @click="openEdit(row)">编辑</el-button>
          <el-button size="small" text @click="toggleStatus(row)">
            {{ row.status === 'ON_SALE' ? '下架' : '上架' }}
          </el-button>
          <el-button size="small" text type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑餐品' : '新增餐品'"
      width="min(520px, 92vw)"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="100" placeholder="例如：宫保鸡丁盖饭" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="255"
            placeholder="口味、分量等说明（选填）"
          />
        </el-form-item>
        <el-form-item label="图片">
          <ImageUploader v-model="form.image" :name="form.name" :size="88" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.categoryId" placeholder="选择分类" clearable style="width: 100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="价格" prop="price">
          <el-input-number v-model="form.price" :min="0.01" :max="9999" :precision="2" :step="1" />
        </el-form-item>
        <el-form-item label="库存">
          <el-input-number v-model="form.stock" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio-button value="ON_SALE">在售</el-radio-button>
            <el-radio-button value="OFF_SALE">下架</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="categoryDialogVisible" title="分类管理" width="min(440px, 92vw)">
      <div class="category-add">
        <el-input v-model="newCategory.name" placeholder="分类名称" maxlength="30" />
        <el-input-number v-model="newCategory.sortOrder" :min="0" :max="999" controls-position="right" />
        <el-button type="primary" @click="addCategory">添加</el-button>
      </div>

      <div v-if="categories.length === 0" class="empty-inline">还没有分类</div>
      <ul v-else class="category-list">
        <li v-for="c in categories" :key="c.id" class="category-item">
          <span>{{ c.name }}</span>
          <span class="muted">排序 {{ c.sortOrder }}</span>
          <el-button size="small" text type="danger" @click="removeCategory(c)">删除</el-button>
        </li>
      </ul>
    </el-dialog>
  </div>
</template>

<style scoped>
.header-actions {
  display: flex;
  gap: 10px;
}

.stock-alert {
  margin-bottom: 16px;
}

.stock-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.dish-table {
  width: 100%;
}

.cell-name {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cell-name .name {
  font-weight: 500;
}

.cell-name .desc {
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 260px;
}

.category-add {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 100px auto;
  gap: 8px;
  margin-bottom: 16px;
}

/*
 * el-input-number 自带 width: 150px，放在 100px 的网格列里不会收缩，
 * 会直接溢出压住右侧的"添加"按钮。强制跟随列宽。
 */
.category-add :deep(.el-input-number) {
  width: 100%;
  min-width: 0;
}

.category-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

/*
 * 用 flex 而不是 grid 三等分：分类名可以收缩并省略，
 * "排序 N" 和"删除"必须保持单行——grid 的 auto 列会按 max-content 算，
 * 差 1px 就把"排序 1"拆成两行、"删除"拆成两个字。
 */
.category-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-top: 1px dashed var(--color-line);
  font-size: 13px;
}

.category-item > span:first-child {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.category-item > .muted {
  flex-shrink: 0;
  white-space: nowrap;
}

.category-item :deep(.el-button) {
  flex-shrink: 0;
}

.empty-inline {
  padding: 20px 0;
  text-align: center;
  font-size: 13px;
  color: var(--color-muted);
}

/* ===== 移动端餐品卡片 ===== */
.dish-cards {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.dish-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px 14px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 12px;
}

.dc-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.dc-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.dc-name {
  font-size: 14px;
  font-weight: 600;
}

.dc-desc {
  font-size: 11px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dc-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
}

/* 库存是商家最高频操作，单独一行并靠右放大 */
.dc-stock {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-top: 9px;
  border-top: 1px dashed var(--color-line);
}

.dc-stock :deep(.el-input-number) {
  width: 130px;
}

.dc-actions {
  display: flex;
  gap: 8px;
}

.dc-actions :deep(.el-button) {
  flex: 1;
  min-height: 36px;
  margin: 0;
}
</style>
