<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { catalogApi } from '../../api'
import EntityThumb from '../../components/EntityThumb.vue'

const router = useRouter()
const restaurants = ref([])
const shops = ref([])
const activeRestaurant = ref(null)
const loading = ref(false)
/** 首屏数据是否已回来：用来区分「加载中」与「真的没有餐厅」 */
const initialized = ref(false)
const paneRef = ref(null)
const keyword = ref('')

const activeName = computed(
  () => restaurants.value.find((r) => r.id === activeRestaurant.value)?.name || '全部餐厅'
)

const filteredShops = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) return shops.value
  return shops.value.filter(
    (shop) => shop.name.includes(kw) || (shop.description || '').includes(kw)
  )
})

const emptyText = computed(() =>
  keyword.value.trim()
    ? `没有匹配「${keyword.value.trim()}」的档口`
    : '这家餐厅暂时没有上架的档口'
)

function footLabel(shop) {
  if (!shop.onShelf) return '暂未开放'
  if (!shop.orderable) return '休息中'
  return '去点餐 →'
}

async function loadRestaurants() {
  try {
    restaurants.value = await catalogApi.restaurants()
    if (restaurants.value.length > 0) {
      activeRestaurant.value = restaurants.value[0].id
      await loadShops(activeRestaurant.value)
    }
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    initialized.value = true
  }
}

async function loadShops(restaurantId) {
  loading.value = true
  try {
    shops.value = await catalogApi.shops(restaurantId)
  } catch (error) {
    ElMessage.error(error.message)
    shops.value = []
  } finally {
    loading.value = false
  }
}

/** 切换餐厅时若已滚到档口下方，回到档口区顶部，否则看到的是上一家的半截列表 */
function scrollToPaneTop() {
  const pane = paneRef.value
  if (!pane) return
  const header = document.querySelector('.shell-header')
  const offset = (header ? header.offsetHeight : 60) + 12
  const target = pane.getBoundingClientRect().top + window.scrollY - offset
  if (window.scrollY > target + 4) {
    window.scrollTo({ top: target, behavior: 'smooth' })
  }
}

async function selectRestaurant(id) {
  if (activeRestaurant.value === id) return
  activeRestaurant.value = id
  keyword.value = ''
  scrollToPaneTop()
  await loadShops(id)
}

function openShop(shop) {
  if (!shop.onShelf) {
    ElMessage.info('这家档口暂未开放')
    return
  }
  if (!shop.orderable) {
    ElMessage.info(
      shop.businessHours
        ? `${shop.name} 休息中，营业时间 ${shop.businessHours}`
        : `${shop.name} 当前休息中`
    )
    return
  }
  router.push(`/shops/${shop.id}`)
}

onMounted(loadRestaurants)
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">今天吃点什么</h1>
        <p class="page-subtitle">
          {{ initialized ? `共 ${restaurants.length} 家餐厅` : '正在加载餐厅…' }}
        </p>
      </div>
    </div>

    <!-- 首次加载：骨架屏，避免只有一块转圈 -->
    <div v-if="!initialized" class="sk-layout">
      <aside class="sk-rail">
        <div v-for="i in 4" :key="i" class="sk-rail-item" />
      </aside>
      <div class="sk-pane">
        <div class="sk-line" />
        <div class="sk-cards">
          <div v-for="i in 2" :key="i" class="sk-card" />
        </div>
      </div>
    </div>

    <div v-else-if="restaurants.length === 0" class="empty-block">暂无可点餐的餐厅</div>

    <div v-else class="catalog-layout">
      <!-- 左列：餐厅 -->
      <aside class="restaurant-rail">
        <button
          v-for="item in restaurants"
          :key="item.id"
          class="rail-item"
          :class="{ active: activeRestaurant === item.id }"
          @click="selectRestaurant(item.id)"
        >
          <span class="rail-head">
            <i v-if="item.teacherOnly" class="rail-badge" title="教师专用餐厅">教</i>
            <span class="rail-name">{{ item.name }}</span>
          </span>
          <span class="rail-loc">{{ item.location || '校内' }}</span>
        </button>
      </aside>

      <!-- 右列：该餐厅下的档口 -->
      <section ref="paneRef" class="shop-pane">
        <div class="pane-head">
          <div class="pane-head-main">
            <h2 class="pane-title">{{ activeName }}</h2>
            <span class="pane-count">{{ filteredShops.length }} 家档口</span>
          </div>
          <el-input
            v-model="keyword"
            class="pane-search"
            size="small"
            placeholder="搜档口"
            clearable
            :prefix-icon="Search"
          />
        </div>

        <div v-loading="loading" class="pane-body">
          <div v-if="!loading && filteredShops.length === 0" class="empty-block">
            {{ emptyText }}
          </div>

          <div v-else class="grid-cards">
            <article
              v-for="shop in filteredShops"
              :key="shop.id"
              class="shop-card"
              :class="{ closed: !shop.orderable }"
              @click="openShop(shop)"
            >
              <div class="shop-top">
                <EntityThumb :src="shop.logo" :name="shop.name" :size="42" />
                <div class="shop-head-text">
                  <h3 class="shop-name">{{ shop.name }}</h3>
                  <span class="shop-hours">营业 {{ shop.businessHours || '未设置' }}</span>
                </div>
                <el-tag v-if="shop.orderable" type="success" size="small" effect="light">
                  营业中
                </el-tag>
                <el-tag v-else type="info" size="small" effect="light">休息中</el-tag>
              </div>

              <p class="shop-desc">{{ shop.description || '暂无简介' }}</p>

              <div class="shop-foot">
                <span class="shop-phone">{{ shop.phone || '' }}</span>
                <span class="go" :class="{ disabled: !shop.orderable }">{{ footLabel(shop) }}</span>
              </div>
            </article>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.catalog-layout {
  display: flex;
  align-items: flex-start;
  gap: 24px;
}

/* ===== 左列：餐厅 ===== */
.restaurant-rail {
  flex: 0 0 220px;
  width: 220px;
  /* 吸顶跟随：档口列表很长时餐厅始终可切换 */
  position: sticky;
  top: calc(var(--header-h) + 16px);
  max-height: calc(100vh - var(--header-h) - 32px);
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 6px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 12px;
  scrollbar-width: thin;
}

.rail-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 10px 12px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
  text-align: left;
  min-width: 0;
  transition: background 0.15s, box-shadow 0.15s;
}

.rail-item:hover {
  background: var(--color-brand-soft);
}

.rail-item.active {
  background: var(--color-brand-soft);
  /* 左侧竖条标记当前餐厅，不挤占文字宽度 */
  box-shadow: inset 2px 0 0 var(--color-brand);
}

.rail-name,
.rail-loc {
  max-width: 100%;
  overflow: hidden;
}

/* 名称行：徽标固定不缩，名称占剩余空间并自行省略 */
.rail-head {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
  max-width: 100%;
}

.rail-name {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 14px;
  font-weight: 500;
  color: var(--color-ink);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rail-item.active .rail-name {
  color: var(--color-brand);
  font-weight: 600;
}

/* 教师专用餐厅标识：放在名称前，绿底白字单字「教」。
   之前放在名称后并写「教师」两字，窄屏下会被名称的省略号吃掉（截图里只剩一个空框）。 */
.rail-badge {
  flex: 0 0 auto;
  width: 16px;
  height: 16px;
  border-radius: 4px;
  background: #2f9e6e;
  color: #fff;
  font-style: normal;
  font-size: 11px;
  line-height: 16px;
  text-align: center;
  font-weight: 600;
}

.rail-loc {
  font-size: 12px;
  color: var(--color-muted);
  /*
   * 地址比餐厅名长得多，硬截一行只能看到"东校区生活区…"。
   * keep-all 让换行只发生在空格处（"东校区生活区" / "1 号楼"），
   * 而不是把最后一个字甩到下一行；实在放不下由 line-clamp 补省略号。
   */
  word-break: keep-all;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  line-height: 1.35;
}

/* ===== 右列：档口 ===== */
.shop-pane {
  flex: 1;
  min-width: 0;
}

.pane-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.pane-head-main {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;
}

.pane-title {
  font-size: 17px;
  font-weight: 600;
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pane-count {
  font-size: 12px;
  color: var(--color-muted);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.pane-search {
  width: 180px;
  flex-shrink: 0;
}

.pane-body {
  min-height: 220px;
}

.shop-card {
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 14px;
  padding: 16px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 10px;
  transition: transform 0.15s, box-shadow 0.15s, border-color 0.15s;
}

.shop-card:hover {
  transform: translateY(-2px);
  border-color: #d9b8a8;
  box-shadow: 0 8px 20px rgba(60, 40, 25, 0.07);
}

.shop-card.closed {
  opacity: 0.68;
  cursor: default;
}

.shop-card.closed:hover {
  transform: none;
  border-color: var(--color-line);
  box-shadow: none;
}

.shop-top {
  display: flex;
  align-items: center;
  gap: 10px;
}

.shop-head-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.shop-name {
  font-size: 15px;
  font-weight: 600;
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.shop-hours {
  font-size: 12px;
  color: var(--color-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.shop-desc {
  margin: 0;
  font-size: 13px;
  color: var(--color-muted);
  line-height: 1.5;
  min-height: 39px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.shop-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 10px;
  border-top: 1px dashed var(--color-line);
  font-size: 12px;
}

.shop-phone {
  color: var(--color-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.go {
  color: var(--color-brand);
  font-weight: 500;
  white-space: nowrap;
}

.go.disabled {
  color: var(--color-muted);
}

/* ===== 骨架屏 ===== */
.sk-layout {
  display: flex;
  align-items: flex-start;
  gap: 24px;
}

.sk-rail {
  flex: 0 0 220px;
  width: 220px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 6px;
  border: 1px solid var(--color-line);
  border-radius: 12px;
  background: var(--color-surface);
}

.sk-rail-item {
  height: 52px;
  border-radius: 8px;
}

.sk-pane {
  flex: 1;
  min-width: 0;
}

.sk-line {
  height: 18px;
  width: 120px;
  border-radius: 6px;
  margin-bottom: 14px;
}

.sk-cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
}

.sk-card {
  height: 156px;
  border-radius: 14px;
}

.sk-rail-item,
.sk-line,
.sk-card {
  background: linear-gradient(90deg, #f2eeea 25%, #f9f6f3 37%, #f2eeea 63%);
  background-size: 400% 100%;
  animation: sk-shimmer 1.4s ease infinite;
}

@keyframes sk-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0 0;
  }
}

/* ===== 移动端 ===== */
@media (max-width: 767px) {
  .catalog-layout,
  .sk-layout {
    gap: 10px;
  }

  /*
   * 左列宽度随屏宽自适应：96px 时"东校区生活区 1 号楼"只剩半截，看着头重脚轻。
   * 122px 起，常见地址基本一行放得下；32% 让 430 屏自动到 130px 左右，
   * 767 屏封顶 132px，避免平板尺寸下左栏吃掉档口区的宽度。
   */
  .restaurant-rail,
  .sk-rail {
    flex: 0 0 clamp(122px, 32%, 132px);
    width: clamp(122px, 32%, 132px);
    top: calc(var(--header-h-mobile) + var(--safe-top) + 10px);
    max-height: calc(
      100vh - var(--header-h-mobile) - var(--safe-top) - var(--tabbar-h) - 20px
    );
    gap: 4px;
    padding: 4px;
    border-radius: 10px;
  }

  .rail-item {
    padding: 9px 10px;
    border-radius: 7px;
    gap: 2px;
  }

  .rail-name {
    font-size: 13px;
  }

  .rail-loc {
    font-size: 10px;
  }

  /* 标题与搜索各占一行：260px 宽度放不下并排 */
  .pane-head {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    margin-bottom: 10px;
  }

  .pane-title {
    font-size: 15px;
  }

  .pane-count {
    font-size: 11px;
  }

  .pane-search {
    width: 100%;
  }

  .pane-body {
    min-height: 180px;
  }

  .shop-card {
    padding: 12px;
    border-radius: 12px;
    gap: 8px;
  }

  .shop-card:hover {
    transform: none;
    box-shadow: none;
  }

  .shop-card:active {
    background: var(--color-brand-soft);
  }

  /* 卡片顶部只留缩略图与店名，状态在脚注里已经说清楚了 */
  .shop-top .el-tag {
    display: none;
  }

  .shop-name {
    font-size: 14px;
  }

  .shop-desc {
    min-height: 0;
    font-size: 12px;
  }

  .shop-foot {
    padding-top: 8px;
  }

  .sk-rail-item {
    height: 46px;
  }

  .sk-cards {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .sk-card {
    height: 132px;
    border-radius: 12px;
  }
}
</style>
