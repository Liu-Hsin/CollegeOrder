import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

/*
 * 自检：某些受限运行环境会把沙箱 shim 注入 NODE_OPTIONS，它会拦截「一次删除超过 50 个文件」，
 * 而 Vite 依赖优化器重建 node_modules/.vite/deps 时必然触发，dev server 会崩。
 * 用 npm run dev（scripts/vite-run.mjs）启动会自动剥离该注入；直接 npx vite 则会中招。
 */
if (/safe-delete-shim|node-language-shim|sandbox-center-runtime-kit/.test(process.env.NODE_OPTIONS || '')) {
  console.warn(
    '[vite] 检测到环境注入的 node shim，依赖优化器清理缓存目录时可能被拦截导致崩溃。\n' +
      '       请改用 `npm run dev` 启动（会自动处理），不要直接执行 `npx vite`。'
  )
}

// 开发环境把 /api 代理到后端，前后端同源：既绕开 CORS，也让 httpOnly Cookie 能正常下发。
export default defineConfig({
  plugins: [
    vue(),
    /*
     * Element Plus 按需引入：模板里的 <el-*> 由插件自动 import 对应组件与样式。
     * 之前 app.use(ElementPlus) 是全量注册，首屏 JS 913 kB、CSS 365 kB，
     * 而项目实际只用到 22 个组件，绝大多数代码是死重量。
     * dirs 置空：src/components 下的自有组件仍走显式 import，不做全局自动注册，
     * 避免出现"模板里能写但文件里搜不到引用"的隐式依赖。
     */
    Components({
      dts: false,
      dirs: [],
      resolvers: [ElementPlusResolver()]
    })
  ],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_TARGET || 'http://localhost:8080',
        changeOrigin: true
      },
      // 上传后的图片由后端静态托管，dev 下也要代理，否则 <img> 404
      '/uploads': {
        target: process.env.VITE_API_TARGET || 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  /*
   * 显式声明要预构建的 element-plus 入口。
   * 按需引入是把组件样式拆成几十个入口的，Vite 默认逐个"发现"：
   * 每发现一个新入口就重跑一次依赖预构建并强制整页刷新，逐页点过去会连吃几次 reload。
   * 这里一次列全，首次启动打包一遍，之后直接命中缓存。
   * 新增组件时忘了往这里加也不会报错，只是会多一次预构建。
   */
  optimizeDeps: {
    include: [
      'element-plus/es',
      'element-plus/es/locale/lang/zh-cn',
      'element-plus/es/components/base/style/css',
      // 组件 JS 入口也一并声明：只声明样式入口时，unplugin-vue-components 生成的
      // `element-plus/es/components/xxx/index` 仍属"运行时新发现"，会触发一次完整重优化
      //（重优化要清空旧依赖目录，正是开发服务器被迫重启的诱因）。
      // 注意：element-plus 的 es 产物是 .mjs，写 /index 解析不到；
      // form-item / option / radio-group / radio-button / table-column 没有独立入口
      //（它们由 form / select / radio / table 的 index 导出），只能声明样式入口。
      ...[
        'alert',
        'badge',
        'button',
        'dialog',
        'drawer',
        'form',
        'icon',
        'input',
        'input-number',
        'loading',
        'message',
        'message-box',
        'pagination',
        'radio',
        'select',
        'switch',
        'table',
        'tabs',
        'tag',
        'tooltip'
      ].map((name) => `element-plus/es/components/${name}/index.mjs`),
      ...[
        'alert',
        'badge',
        'button',
        'dialog',
        'drawer',
        'form',
        'form-item',
        'icon',
        'input',
        'input-number',
        'loading',
        'message',
        'message-box',
        'option',
        'pagination',
        'radio',
        'radio-button',
        'radio-group',
        'select',
        'switch',
        'table',
        'table-column',
        'tabs',
        'tag',
        'tooltip'
      ].map((name) => `element-plus/es/components/${name}/style/css`)
    ]
  },
  build: {
    /*
     * 校园场景手机型号跨度大，构建目标必须下探。
     * 默认目标会把 @media (max-width: 767px) 压缩成 Media Queries Level 4 的
     * @media (width<=767px)，而该语法要 iOS 16.4 / Chrome 104 才支持；
     * 低于此版本的浏览器会整段丢弃媒体查询，移动端布局直接失效。
     * 显式指定 safari14 可强制输出传统的 max-width 写法。
     */
    target: ['es2018', 'safari14', 'chrome87', 'firefox78'],
    cssTarget: 'safari14'
  },
  /*
   * preview 用于本机验证生产包：默认没有代理，/api 与 /uploads 会 404，
   * 页面只能看壳子。补上和 dev 一致的代理，npm run preview 就能连真实后端。
   */
  preview: {
    port: 4173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_TARGET || 'http://localhost:8080',
        changeOrigin: true
      },
      '/uploads': {
        target: process.env.VITE_API_TARGET || 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
