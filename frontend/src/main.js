import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElLoading, provideGlobalConfig } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
/*
 * 组件样式由 unplugin-vue-components 按模板用到的标签自动注入。
 * 下面这三个是"插件扫不到"的：ElMessage / ElMessageBox 是函数式调用，
 * v-loading 是指令，模板里没有 <el-*> 标签，样式必须显式带上。
 * 每个 style/css 内部都会引入 base 样式，:root 的 --el-* 变量不会缺。
 */
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/loading/style/css'

import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from './api/client'
import { useAuthStore } from './stores/auth'
// 放在最后：main.css 里有 17 处移动端 .el-* 覆盖，必须排在组件样式之后才生效
import './styles/main.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)

/*
 * 按需引入后不再有 app.use(ElementPlus, { locale })：
 * - app.provide 让组件树里的 el-table / el-pagination / el-select 用中文文案；
 * - 第三个参数 true 同时写入模块级 globalConfig，脱离组件树的 ElMessageBox
 *   才能拿到中文的默认按钮文案（否则弹窗按钮是 OK / Cancel）。
 */
provideGlobalConfig({ locale: zhCn }, app, true)
// v-loading 由插件解析不可靠，显式注册指令更稳，成本只是一个很小的 loading 模块
app.use(ElLoading)

// 刷新令牌也失效时，统一退回登录页
setUnauthorizedHandler(() => {
  const auth = useAuthStore(pinia)
  auth.clearSession()
  const current = router.currentRoute.value
  if (!current.meta?.public) {
    router.replace({ path: '/login', query: { redirect: current.fullPath } })
  }
})

app.mount('#app')
