/**
 * 小程序端运行时配置。
 *
 * <p>小程序不能走相对路径，请求必须带完整域名，所以后端地址集中放在这里，
 * 由环境变量 `VITE_API_BASE_URL` 覆盖（uni-app 基于 Vite，`.env` 里 VITE_ 前缀的变量可用）：
 *
 * ```bash
 * # 真机调试：localhost 在手机上指向手机自己，必须换成电脑的局域网 IP
 * VITE_API_BASE_URL=http://192.168.1.10:8080 npm run dev:mp-weixin
 * ```
 *
 * <p>生产环境必须是<strong>已备案的 HTTPS 域名</strong>，且在小程序后台加入 request 合法域名，
 * 否则真机上所有请求都会被拦截（开发者工具里勾了「不校验合法域名」看不出来）。
 */

/** 默认值对齐本地后端（backend/.env 的 SERVER_PORT=8080） */
const DEFAULT_BASE_URL = 'http://localhost:8080'

const configured = import.meta.env?.VITE_API_BASE_URL || DEFAULT_BASE_URL

/** 统一去掉末尾斜杠，避免拼接出 //api/... */
export const BASE_URL = configured.replace(/\/+$/, '')
