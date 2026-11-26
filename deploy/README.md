# CollegeOrder 部署说明（IP 直连 + 同域反代）

面向一台干净的 Ubuntu 22.04 / 24.04 云服务器（腾讯云 CVM）。部署后通过
`http://<服务器IP>/` 访问，不需要域名、不需要备案、不需要证书。

```
浏览器 ──80──> Nginx ─┬─ /            → /var/www/collegeorder (Vue dist)
                      ├─ /api/        → 127.0.0.1:8080 (Spring Boot)
                      └─ /uploads/    → /var/lib/collegeorder/uploads
```

## 0. 这个方案的能力边界

| 能力 | 状态 |
|---|---|
| Web 端（学生 / 商家 / 管理员） | ✅ 正常 |
| 微信小程序 开发者工具调试 | ✅ 需勾「不校验合法域名」 |
| 微信小程序 真机预览 / 体验版 / 正式版 | ❌ **不可能**，微信要求 HTTPS + 已备案域名，IP 不能加白名单 |
| 传输加密 | ❌ HTTP 明文，密码与令牌可被中间人截获，仅适合内网/演示 |

将来要上小程序或对公网正式开放，最小增量是：备案域名 + 证书 + 把
`JWT_COOKIE_SECURE` 改 `true` + `CORS_ALLOWED_ORIGINS` 换成域名。代码不用改。

## 1. 准备目录与用户

```bash
sudo useradd --system --home /opt/collegeorder --shell /usr/sbin/nologin collegeorder
sudo mkdir -p /opt/collegeorder /var/www/collegeorder /var/lib/collegeorder/uploads /etc/collegeorder
sudo chown -R collegeorder:collegeorder /var/lib/collegeorder
```

## 2. 安装运行时

```bash
# JDK 21（LTS，apt 直接有；本项目已验证可编译为 Java 21 字节码）
sudo apt update
sudo apt install -y openjdk-21-jre-headless nginx

java -version   # 期望 openjdk version "21.x"
```

> 项目 pom 里写的是 Java 27。上服务器前把 `backend/pom.xml` 的
> `<java.version>27</java.version>` 改成 `21`，否则本地构建出的 class 在服务器上
> 会报 `UnsupportedClassVersionError`。代码本身兼容 21，无需其他改动。

## 3. 安装 MySQL 8

```bash
sudo apt install -y mysql-server
sudo mysql
```

```sql
CREATE DATABASE collegeorder
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

CREATE USER 'collegeorder'@'127.0.0.1' IDENTIFIED BY '换成强密码';
GRANT ALL PRIVILEGES ON collegeorder.* TO 'collegeorder'@'127.0.0.1';
FLUSH PRIVILEGES;
```

> ⚠️ Linux 下库名**区分大小写**。写成 `CollegeOrder` 或 `college_order` 都会
> `Access denied`。建表交给 Flyway，不要手动建表。
> 也不能用 MariaDB —— 建表语句用了 `utf8mb4_0900_ai_ci`，MariaDB 没有这个排序规则。

## 4. 构建产物

本地（Windows）执行：

```powershell
# 后端
cd backend
mvn clean package -DskipTests        # 改完 pom 的 java.version 之后
# 产物：target/college-order-backend-1.0.0.jar

# 前端
cd frontend
npm run build                         # 产物：dist/
```

上传到服务器：

```bash
scp backend/target/college-order-backend-1.0.0.jar root@<IP>:/opt/collegeorder/
scp -r frontend/dist/* root@<IP>:/var/www/collegeorder/
```

## 5. 配置环境变量

```bash
sudo cp deploy/collegeorder.env.example /etc/collegeorder/collegeorder.env
sudo nano /etc/collegeorder/collegeorder.env     # 至少改 DB_PASSWORD / JWT_SECRET / CORS_ALLOWED_ORIGINS
sudo chmod 600 /etc/collegeorder/collegeorder.env
```

`JWT_SECRET` 生成：

```bash
openssl rand -base64 48
```

### 微信小程序静默登录（可选）

`WX_APP_ID` / `WX_APP_SECRET` 必须在部署后手工填，脚本只留空占位：

```bash
sudo nano /etc/collegeorder/collegeorder.env
# WX_APP_ID=wx********
# WX_APP_SECRET=********
sudo systemctl restart collegeorder
```

两项必须来自**同一个 AppID**（微信公众平台 → 开发管理 → 开发设置）。填完验证：

```bash
sudo journalctl -u collegeorder | grep 微信
# 期望：微信静默登录已启用 appId=wx****
curl -s -X POST http://127.0.0.1:8080/api/auth/token/wx-login \
  -H 'Content-Type: application/json' -d '{"code":"probe"}'
# 期望：微信登录凭证已失效（说明凭证已生效，只是假 code 被微信拒）
```

留空的影响：小程序端 `wx-login` 返回 50000「服务端未配置微信登录」，
`utils/session.js` 降级到账号密码登录，用户会看到「要求登录」而不是静默进入。

## 6. 启动后端

```bash
sudo cp deploy/collegeorder.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now collegeorder
sudo systemctl status collegeorder

# 看启动日志（首次会看到 Flyway 建 9 张表）
sudo journalctl -u collegeorder -f
```

首次启动 Flyway 会自动建表。看到
`Successfully applied 5 migrations` 和 `Started CollegeOrderApplication` 即成功。

## 7. 配置 Nginx

```bash
sudo cp deploy/nginx-collegeorder.conf /etc/nginx/conf.d/
sudo nginx -t
sudo systemctl reload nginx
```

如果 `/etc/nginx/sites-enabled/default` 还在，它会抢 `default_server`，需要先删掉：

```bash
sudo rm -f /etc/nginx/sites-enabled/default
sudo systemctl reload nginx
```

## 8. 开放防火墙

```bash
# 系统内防火墙
sudo ufw allow 80/tcp

# 腾讯云控制台 → 安全组 → 入站规则，放通 TCP:80
# 不要放通 8080 / 3306：后端只监听 127.0.0.1，MySQL 也只允许本机连接
```

## 9. 迁移数据（可选，把本地演示数据带上去）

**顺序很重要**：先让应用启动一次（Flyway 建好表），再导业务数据，否则会和
`flyway_schema_history` 打架。

本地导出（Windows 下用 phpStudy 的 mysqldump）：

```bash
mysqldump -h127.0.0.1 -ucollegeorder -p \
  --no-create-info --skip-triggers --complete-insert \
  --set-gtid-purged=OFF \
  collegeorder \
  account restaurant shop dish_category dish orders order_item user_address \
  > seed.sql
```

只导这 8 张业务表，**不含** `flyway_schema_history`（由服务器自己管）和
`refresh_token`（会话不该跟着搬，搬过去等于所有旧设备都能继续用）。

服务器导入：

```bash
mysql -h127.0.0.1 -ucollegeorder -p collegeorder < seed.sql
sudo systemctl restart collegeorder
```

## 10. 验收清单

```bash
# 1. 健康检查
curl http://127.0.0.1/health
# 期望 {"groups":[...],"status":"UP"}

# 2. 新配置接口
curl http://<IP>/api/public/app-config
# 期望 {"code":0,...,"teacherDiscountRate":0.95,...}

# 3. 首页能打开（返回 HTML）
curl -sI http://<IP>/ | head -1

# 4. SPA 子路由不 404（关键，history 模式）
curl -s -o /dev/null -w "%{http_code}\n" http://<IP>/orders/1
# 期望 200，不是 404

# 5. 上传目录可写
sudo -u collegeorder touch /var/lib/collegeorder/uploads/.probe && \
  sudo -u collegeorder rm /var/lib/collegeorder/uploads/.probe && echo "可写"
```

浏览器登录 `student1 / student123`，走一遍：点餐 → 下单 → 支付 → 商家接单 → 出餐 → 完成。

## 11. 日常运维

```bash
sudo systemctl restart collegeorder
sudo journalctl -u collegeorder --since "10 min ago" | tail -50
sudo tail -f /var/log/nginx/collegeorder.error.log

# 数据库备份（建议挂 crontab，每天一次）
mysqldump -h127.0.0.1 -ucollegeorder -p collegeorder | gzip > /var/backups/collegeorder-$(date +%F).sql.gz
```

## 12. 小程序端（仅开发者工具可用）

1. 填 `miniapp/src/manifest.json` 的 `appid`（微信公众平台 → 开发管理 → 开发设置）
2. 构建时注入后端地址：

   ```bash
   cd miniapp
   VITE_API_BASE_URL=http://<服务器IP> npm run build:mp-weixin
   ```

3. 微信开发者工具导入 `miniapp/dist/build/mp-weixin`
4. **必须勾选**「详情 → 本地设置 → 不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」
5. 真机预览时，手机端也要在「开发调试」里打开调试模式

> 后端已为小程序准备好了独立通道 `/api/auth/token/**`（refreshToken 走请求体，
> 不依赖 Cookie），无需改动。但这条通道同样受上面的 HTTPS/域名限制。

## 常见故障对照

| 现象 | 原因 |
|---|---|
| 登录后 30 分钟集体掉线 | `JWT_COOKIE_SECURE=true` 但站点是 HTTP，Cookie 没下发表 |
| 刷新 `/orders/1` 报 404 | Nginx 缺 `try_files $uri $uri/ /index.html` |
| 上传图片 404 | `UPLOAD_DIR` 与 nginx `alias` 路径不一致，或目录属主不是 `collegeorder` |
| 启动报 `UnsupportedClassVersionError` | pom 还是 `java.version=27`，服务器是 JDK 21 |
| 启动报 `Access denied for user` | 库名大小写不一致（Linux 区分大小写） |
| 启动报 Flyway `Migration checksum mismatch` | 改过已发布的迁移脚本，本地开发库删表重来，生产严禁改动历史迁移 |
| 前端页面空白、`/api` 404 | `dist` 没放到 `/var/www/collegeorder`，或 `sites-enabled/default` 抢了 80 |
| 小程序进页面就要求登录 | `WX_APP_ID` / `WX_APP_SECRET` 未注入（日志有「未启用」WARN），`wx-login` 返回 50000 |
| `jscode2session` 报 40029 | code 与 AppID 不配对：体验版/正式版所用 AppID 与服务器 `WX_APP_ID` 不一致，或 code 超过 5 分钟 |
| `jscode2session` 报 40163 | 同一个 code 被提交了两次（并发登录未做单飞） |
| `jscode2session` 报 40125 | AppSecret 与 AppID 不配对 |
