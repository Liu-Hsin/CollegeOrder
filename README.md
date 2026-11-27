# CollegeOrder · 校园订餐系统

面向校园场景的在线订餐平台。学生与教师在食堂档口浏览菜单、在线下单、模拟支付，到店自取或配送到宿舍；商家管理店铺、餐品与订单；管理员维护餐厅、审核店铺上架与账号。项目提供响应式 Web 三端页面，以及 uni-app 实现的小程序学生端。

## 目录

- [功能特性](#功能特性)
- [技术栈](#技术栈)
- [快速开始](#快速开始)
- [配置参考](#配置参考)
- [项目结构](#项目结构)
- [核心业务规则](#核心业务规则)
- [API 概览](#api-概览)
- [测试与持续集成](#测试与持续集成)
- [部署](#部署)
- [安全设计](#安全设计)
- [已知限制与路线图](#已知限制与路线图)

## 功能特性

### 学生与教师

- 浏览营业中的餐厅与档口菜单，按店铺下单，支持到店自取与配送地址。
- 订单状态机完整贯通：待支付 → 待接单 → 制作中 → 待取餐 → 已完成；支持取消、退款与取餐码。
- 未支付订单保留 15 分钟，超时自动取消并回补库存；订单详情页显示倒计时。
- 店铺可开启自动接单；已支付但超时未接单的订单自动退款并回补库存（时长按店铺配置）。取餐码在接单时才生成。
- 个人资料、地址簿、修改密码；修改密码会同时吊销该账号的全部会话。
- 教师认证：提交真实姓名、工号与所属部门，管理员审核通过后可享受三项权益：
  - 结算折扣（默认 95 折，服务端按配置计算）；
  - 预约取餐（下单时刻 + 5～120 分钟窗口，小票上突出显示预约时间）；
  - 教师专用餐厅（学生不可见，绕过接口直接下单也会被拒绝）。

### 商家

- 店铺资料与营业时间配置，支持按营业时段自动开关店，也可关闭自动模式改为手动。
- 餐品与分类管理、库存快速编辑、低库存预警。
- 接单后自动打印两联 80mm 小票（后厨单 + 取餐凭证 / 配送单）；订单完成后打印单联结账单。
- 经营看板：营业额、订单数、客单价、环比、热销餐品与时段分布，支持今天 / 近 7 天 / 近 30 天。

### 管理员

- 餐厅维护、店铺审核与上下架、账号管理、教师认证审核。
- 账号与店铺列表均支持服务端分页、组合过滤与排序，排序字段走白名单。
- 系统管理页可运行时开关「自助注册」与「登录失败限流」，修改立即生效，无需重启服务。

### 小程序端

- uni-app 学生端，9 个页面覆盖登录注册、点餐、结算、订单、地址与个人中心。
- 支持微信静默登录：`wx.login` 取 code → 服务端换取 openid → 自动建号或找回账号，用户无需输入账号密码；未配置微信凭证时降级到账号密码登录。
- 已产出 H5 与 `mp-weixin` 两种构建物，`mp-weixin` 已填 appid；真机发布仍需备案域名与 HTTPS。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 前端 | Vue 3.5 · Vite 8 · Element Plus 2.14（按需引入）· Pinia 3 · Vue Router 4 |
| 小程序 | uni-app 3 · Vue 3 |
| 后端 | Spring Boot 4.1.3 · Java 21（LTS）· Maven 3.9+ |
| 数据 | MySQL 8 · Spring Data JPA · Flyway（V1–V9，10 张业务表） |
| 安全 | Spring Security 7 · JWT 访问令牌（30 分钟）+ httpOnly Cookie 刷新令牌（7 天，一次性轮换） |
| 运维 | systemd · Nginx · GitHub Actions · 本地磁盘上传目录 · Actuator 健康检查 |

Web 端通过 Nginx 同源反代访问 `/api`，刷新令牌走 httpOnly Cookie；小程序使用 `/api/auth/token/**` 独立通道，刷新令牌以请求体传递，不依赖 Cookie。

## 快速开始

### 前置条件

- JDK 21 及以上（构建），运行可用 JRE 21；Maven 3.9+
- MySQL 8（数据库排序规则 `utf8mb4_0900_ai_ci`，不支持 MariaDB）
- Node.js 22 与 npm（Vite 8 要求 Node ≥ 20.19，CI 固定为 22）

### 1. 创建数据库

只需建库，表结构由 Flyway 在应用启动时自动创建：

```sql
CREATE DATABASE `CollegeOrder`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;
```

> Linux 上的 MySQL 库名区分大小写，请统一使用 `CollegeOrder`。

### 2. 启动后端

```bash
cd backend
cp .env.example .env       # 至少填写 DB_PASSWORD 与 JWT_SECRET
run-local.cmd              # Windows；Linux/macOS 用 ./run-local.sh
```

也可以直接构建运行：

```bash
cd backend
mvn clean package          # 会先执行 28 个单元测试
java -jar target/college-order-backend-1.0.0.jar
```

服务默认监听 `http://localhost:8080`，健康检查地址为 `GET /actuator/health`。

如需启用小程序静默登录，在 `backend/.env` 中填写 `WX_APP_ID` 与 `WX_APP_SECRET`；留空时 `/api/auth/token/wx-login` 会明确报错，小程序端自动降级到账号密码登录。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev                # http://localhost:5173
```

开发服务器把 `/api` 与 `/uploads` 代理到 `http://localhost:8080`，浏览器视角同源，httpOnly Cookie 可正常工作。生产构建用 `npm run build`，本地预览用 `npm run preview`。

### 4. 演示账号

首次启动前设置 `SEED_ENABLED=true` 会自动播种以下账号：

| 角色 | 用户名 | 密码 |
| --- | --- | --- |
| 管理员 | `admin` | `admin123` |
| 商家 | `merchant1` / `merchant2` / `merchant3` | `merchant123` |
| 学生 | `student1` | `student123` |
| 教师 | `teacher1` | `teacher123` |

生产环境务必保持 `SEED_ENABLED=false`。

## 配置参考

配置集中在 `backend/.env` 或同名的环境变量中，常用项如下：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | 后端监听端口 |
| `DB_HOST` / `DB_PORT` | `127.0.0.1` / `3306` | 数据库地址 |
| `DB_NAME` | `CollegeOrder` | 库名，Linux 下区分大小写 |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / 空 | 数据库凭据 |
| `JWT_SECRET` | 空 | 至少 32 位，未设置时启动失败 |
| `JWT_COOKIE_SECURE` | `false` | 启用 HTTPS 后必须改为 `true` |
| `CORS_ALLOWED_ORIGINS` | 本地 5173 / 5174 / 8080 | 允许的前端来源，禁止使用 `*` |
| `SEED_ENABLED` | `false` | 是否播种演示账号 |
| `ORDER_PAY_TIMEOUT` | `PT15M` | 未支付订单保留时长，ISO-8601 格式；`PT0S` 关闭自动取消 |
| `TEACHER_DISCOUNT_RATE` | `0.95` | 教师折扣率，由 `/api/public/app-config` 下发给前端 |
| `PICKUP_MIN_MINUTES` / `PICKUP_MAX_MINUTES` | `5` / `120` | 教师预约取餐窗口 |
| `STOCK_LOW_THRESHOLD` | `5` | 库存预警阈值 |
| `UPLOAD_DIR` | `./uploads` | 图片落盘目录，生产建议绝对路径 |
| `WX_APP_ID` / `WX_APP_SECRET` | 空 | 小程序静默登录凭证，必须来自同一 AppID；留空则禁用并降级 |
| `LOG_LEVEL` | `INFO` | 应用日志级别 |

`.env` 文件请保持纯 ASCII：Windows CMD 按 GBK 读取，中文注释会导致变量解析错位。微信凭证只在服务端使用，不下发前端；更换 AppID 会让存量用户的 openid 失效，等同于新用户。

教师折扣率由 `/api/public/app-config` 下发，Web 与小程序结算页都用该值做预估；接口失败时两端各自回退到 0.95，最终金额始终由服务端计算。

## 项目结构

```text
CollegeOrder/
├── .github/workflows/ci.yml       后端测试 + 前端/小程序构建流水线
├── backend/                       Spring Boot 服务
│   ├── pom.xml                    编译目标 Java 21
│   ├── .env.example               环境变量模板
│   ├── run-local.cmd / .sh        本地启动脚本
│   ├── src/main/java/.../         account / auth / catalog / order / file /
│   │                              settings / common / config / security / seed
│   ├── src/main/resources/        application.yml 与 db/migration（V1–V9）
│   ├── src/test/                  4 个测试类，共 28 个用例
│   └── tools/                     一次性数据脚本，非构建依赖
├── frontend/                      Vue 3 单页应用
│   └── src/                       api / stores / router / layouts /
│                                  components / composables / views
├── miniapp/                       uni-app 微信小程序（学生端）
│   ├── src/pages/                 9 个页面
│   └── dist/build/mp-weixin/      微信开发者工具导入目录
└── deploy/                        部署与发版资料
    ├── install-on-server.sh       Ubuntu 一键安装脚本
    ├── nginx-collegeorder.conf    Nginx 同域反代配置
    ├── collegeorder.service       systemd 服务单元
    └── README.md / RELEASE.md     部署说明与发版清单
```

## 核心业务规则

### 角色与权限

| 角色 | 接口前缀 | 说明 |
| --- | --- | --- |
| STUDENT / TEACHER | `/api/user/**` | 点餐、订单、地址、个人资料 |
| MERCHANT | `/api/merchant/**` | 仅能操作自己名下店铺与餐品 |
| ADMIN | `/api/admin/**` | 餐厅维护、店铺审核、账号管理、系统设置 |
| 匿名 | `/api/public/**`、`/api/auth/*` | 浏览目录、注册登录 |

### 店铺可见性

店铺需要同时满足「审核通过 + 已上架 + 营业中」才会出现在学生端；所属餐厅停业时其下所有档口均不可下单。学生端餐厅列表只返回营业中且至少有一个上架档口的餐厅。

### 教师认证

注册时选择教师不会立即获得教师权限，账号先保持学生角色，`teacher_status = PENDING`。管理员审核通过后角色升级为 `TEACHER`，权益即时生效；驳回需填写原因，用户修改材料后可重新申请。已通过认证的账号不能重复提交。

### 订单状态机

```text
待支付 ──支付──> 待接单 ──接单──> 制作中 ──出餐──> 待取餐 ──取餐──> 已完成
   │              │                 │
   └─取消─> 已取消  └─用户取消/商家拒单─> 已退款
```

非法跃迁会被拒绝。用户只能在商家接单前自助取消；取消与拒单都会回补库存。

### 接单策略与取餐码

两个开关都在商家端「店铺设置」页，按店铺独立配置（`shop.auto_accept`、`shop.accept_timeout_minutes`）。

- **自动接单**：关闭时订单停在「待接单」等商家手动点；开启时顾客付款成功的同一事务里直接进入「制作中」，省掉一次人工操作。
- **接单超时**：付款后超过配置时长仍未接单，定时任务自动取消订单、原路退款并回补库存（状态落到「已退款」）。填 `0` 表示不自动取消；正数最短 5 分钟，因为低于这个时长商家连看一眼的机会都没有。默认 15 分钟。
- **取餐码**：只在接单那一刻（手动或自动）才生成，并随订单返回给前端。未接单前接口不下发该字段，即使历史订单存在旧值也一样——避免顾客拿着号去档口空等。取餐码只在 `ACCEPTED`/`READY` 期间占用号码，完成或取消后号码可复用。

超时判定走条件更新：商家恰好在同一刻点接单时，更新影响 0 行，任务立刻放弃且**不回补库存**，不会出现「已接单却退了库存」的错账。

### 并发与一致性

- 扣库存使用条件更新 `UPDATE dish SET stock = stock - qty WHERE id = ? AND stock >= qty`，影响 0 行视为库存不足，整体事务回滚。
- 取消、拒单、超时取消使用带状态条件的更新，冲突返回 409 且不重复回补库存。
- 订单表 `version` 字段由 JPA `@Version` 维护，支付、接单、出餐、完成等状态跃迁在并发下只允许一方提交。
- 订单号与同店取餐码在生成阶段查重，避免唯一索引冲突与顾客拿到重复号码。

## API 概览

统一响应结构：

```json
{ "code": 0, "message": "ok", "data": {} }
```

`code != 0` 表示业务失败，`message` 是可直接展示的中文文案。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/auth/register` | 学生 / 教师自助注册 |
| POST | `/api/auth/login` | 登录，返回访问令牌并下发刷新 Cookie |
| POST | `/api/auth/refresh` | 刷新令牌（一次性轮换） |
| POST | `/api/auth/token/*` | 小程序认证通道（register / login / refresh / logout / wx-login 静默登录） |
| GET | `/api/public/restaurants` | 餐厅列表 |
| GET | `/api/public/shops/{id}/menu` | 店铺菜单 |
| GET | `/api/public/app-config` | 前端展示参数（折扣率、库存阈值、预约窗口、支付超时） |
| POST | `/api/user/orders` | 下单 |
| POST | `/api/user/orders/{id}/pay` | 模拟支付 |
| POST | `/api/user/orders/{id}/cancel` | 取消订单 |
| POST | `/api/user/teacher-application` | 提交 / 重新提交教师认证申请 |
| GET | `/api/merchant/orders` | 商家订单列表 |
| POST | `/api/merchant/orders/{id}/accept` | 接单 |
| GET | `/api/merchant/stats` | 经营看板（`days=1/7/30`） |
| PUT | `/api/merchant/shop` | 更新店铺资料与营业时间 |
| POST | `/api/upload/image` | 图片上传（商家 / 管理员） |
| POST | `/api/admin/shops/{id}/audit` | 店铺审核 |
| PUT | `/api/admin/shops/{id}/shelf` | 店铺上架 / 下架 |
| GET | `/api/admin/accounts` | 账号列表（过滤 + 排序 + 分页） |
| POST | `/api/admin/accounts/{id}/teacher-review` | 审核教师认证 |
| GET / PUT | `/api/admin/settings` | 读取 / 更新运行时安全开关 |

## 测试与持续集成

```bash
cd backend
mvn test
```

后端现有 4 个测试类、28 个单元测试，覆盖库存与并发、订单折扣、批量查询、令牌刷新、异常处理、修改密码语义以及自动接单 / 超时退款。前端没有自动化测试，用 `npm run build` 验证生产构建；小程序通过构建产物验证。微信静默登录目前没有专门的单元测试。

`.github/workflows/ci.yml` 定义了三段流水线：后端 `mvn test` 与前端 `npm run build` 为阻塞项；小程序 `npm run build:mp-weixin` 因 uni-app alpha 依赖偶发不可用设为非阻塞。推送到 `master` 或向其发起 PR 时触发，同一分支连续推送会取消上一次未完成的运行。

## 部署

构建产物：后端 `mvn clean package -DskipTests` 得到可执行 jar，前端 `npm run build` 得到 `dist/`。

```text
浏览器 ──80──> Nginx ─┬─ /           → 前端 dist
                      ├─ /api/       → 127.0.0.1:8080
                      └─ /uploads/   → 本地持久化目录
```

`deploy/` 目录提供了 systemd 服务单元、Nginx 配置、环境变量模板、一键安装脚本与发版清单。关键要求：

- 后端只监听 `127.0.0.1:8080`，对外只暴露 Nginx 的 80 端口。
- 启用 HTTPS 后设置 `JWT_COOKIE_SECURE=true`，并把 `CORS_ALLOWED_ORIGINS` 改为真实域名。
- `SEED_ENABLED` 保持 `false`；数据库口令与 `JWT_SECRET` 通过环境变量注入。
- 若启用小程序静默登录，在环境变量中注入同一对的 `WX_APP_ID` / `WX_APP_SECRET`；留空时小程序端降级到账号密码登录。
- `UPLOAD_DIR` 使用持久化路径，并与 Nginx 的 `alias` 保持一致。
- 前端是 history 路由，Nginx 需要 `try_files $uri $uri/ /index.html;`。
- 升级包含新 Flyway 迁移时先备份数据库；已应用的迁移脚本不能修改。

当前服务器方案为 IP + HTTP 直连：Web 三端可正常使用；小程序开发者工具勾选「不校验合法域名」可调试，真机、体验版与正式版不可用。上线小程序需要备案域名、HTTPS、合法域名配置；`mp-weixin` 已填 appid，还需在服务端配置对应的微信凭证才能静默登录。详细步骤见 `deploy/README.md`，换包与回滚见 `deploy/RELEASE.md`。

## 安全设计

- 访问令牌只保存在前端内存，不写入 `localStorage` / `sessionStorage`。
- 刷新令牌通过 httpOnly Cookie 下发，每次刷新即轮换，数据库只存 SHA-256 摘要。
- 修改密码会吊销该账号的全部刷新令牌，前端同步清空本地会话。
- 小程序静默登录的 AppSecret 只存服务端环境变量，code 一次性使用且不落日志；openid 不写入用户名、不返回前端，日志只记掩码。未配置凭证时明确报错并降级，不伪造会话。
- 写接口在边界处做 Jakarta Validation 校验，服务层再做业务规则校验；价格与库存以服务端为准。
- 登录连续失败 5 次锁定 10 分钟；管理员可运行时关闭登录限流或自助注册。
- 图片上传按文件头魔数识别真实类型，拒绝可执行后缀；全局异常处理器统一收口，不向客户端暴露堆栈。

## 已知限制与路线图

当前限制：

- 支付是模拟的，`/pay` 接口只做状态跃迁；小票是消费结账单，不是税务发票。
- 登录失败计数与运行时开关缓存为单实例内存实现，多节点部署需要 Redis。
- 管理端以桌面使用为主，移动端保留横向滚动表格，未做卡片化改造。
- 微信静默登录依赖服务端 `WX_APP_ID` / `WX_APP_SECRET`；留空时小程序降级到账号密码登录。openid 与 AppID 绑定，更换 AppID 后老用户会被识别为新用户。
- 小程序真机发布受备案域名与 HTTPS 约束，当前仅支持开发者工具调试。

后续方向：

- 对接真实支付与第三方电子发票服务。
- 完成小程序正式发布所需的域名、证书与合法域名配置。
- 为微信静默登录补充自动化测试。
- 多节点部署时把登录限流与开关缓存迁到 Redis。
- 图片改存对象存储（OSS / COS / S3），增加压缩与缩略图。
- 新订单语音 / 微信提醒，餐品多规格与套餐，优惠券、满减与配送费规则。

## 许可证

本项目基于 [MIT License](LICENSE) 开源，可自由使用、修改与再分发，保留版权声明即可。
