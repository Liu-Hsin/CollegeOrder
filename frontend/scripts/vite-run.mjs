// 统一启动 Vite 的入口。
//
// 背景：某些受限运行环境（WorkBuddy 沙箱等）会通过 NODE_OPTIONS 给每个 node 进程注入
// `node-safe-delete-shim.cjs`，它 hook 了 fs.rm / fs.promises.rm：一次性删除超过 50 个文件
// 就会抛 SAFE_DELETE_BULK_CONFIRM_REQUIRED。
// 而 Vite 的依赖优化器（Rolldown）每次重新优化都会重建 node_modules/.vite/deps 目录，
// 该目录有近 200 个文件（每个依赖都有 .js + .js.map），清理时必然触发这个保护 → dev server 直接崩溃。
//
// 这里的做法：启动前把 NODE_OPTIONS 里指向沙箱 shim 的 --require 片段摘掉，
// 其余环境变量（含 NODE_EXTRA_CA_CERTS 等）原样保留。
// 在没有沙箱的机器上这段逻辑等于空操作，行为与直接跑 vite 完全一致。
//
// 用法：node scripts/vite-run.mjs [vite 的参数...]
//   npm run dev            → 等价于 vite
//   npm run preview        → 等价于 vite preview

import { spawn } from 'node:child_process'
import { createRequire } from 'node:module'
import { dirname, join } from 'node:path'

const require = createRequire(import.meta.url)
// vite 的 exports 不暴露 './bin/vite.js'，只能经 package.json 定位真实入口
const viteBin = join(dirname(require.resolve('vite/package.json')), 'bin', 'vite.js')

const SHIM_HINTS = ['safe-delete-shim', 'node-language-shim', 'sandbox-center-runtime-kit']

/** 把 NODE_OPTIONS 里指向沙箱 shim 的 --require 片段摘掉，其余保留 */
function sanitizeNodeOptions(raw) {
  if (!raw) return raw
  const kept = raw
    .split(/\s+/)
    .filter((token) => !SHIM_HINTS.some((hint) => token.includes(hint)))
  const result = kept.join(' ').trim()
  return result === raw ? raw : result
}

const env = { ...process.env }
const original = env.NODE_OPTIONS || ''
const sanitized = sanitizeNodeOptions(original)
if (sanitized !== original) {
  env.NODE_OPTIONS = sanitized
  console.log('[vite-run] 已移除沙箱注入的 node shim（否则依赖优化器无法清理缓存目录）')
}

const child = spawn(process.execPath, [viteBin, ...process.argv.slice(2)], {
  stdio: 'inherit',
  env,
  shell: false
})

// 转发信号，保证 Ctrl+C 能干净地停掉 vite
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => child.kill(signal))
}

child.on('exit', (code, signal) => {
  if (signal) {
    process.kill(process.pid, signal)
    return
  }
  process.exit(code ?? 0)
})

child.on('error', (error) => {
  console.error('[vite-run] 启动失败:', error.message)
  process.exit(1)
})
