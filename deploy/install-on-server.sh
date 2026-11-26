#!/usr/bin/env bash
#
# CollegeOrder 服务器端一键安装（Ubuntu 22.04 / 24.04）
#
# 在服务器上执行，要求 root 或 sudo。脚本是幂等的：重复执行只会更新文件并重启服务。
#
# 用法：
#   sudo bash install-on-server.sh <jar路径> <dist目录> <数据库密码> [服务器IP]
#
# 示例：
#   sudo bash install-on-server.sh /tmp/collegeorder.jar /tmp/dist 'MyDbPass123' 1.2.3.4
#
# 前置条件：两台产物已经上传到服务器（scp），本脚本不负责上传。
#
set -euo pipefail

JAR_SRC="${1:?缺少参数：jar 路径}"
DIST_SRC="${2:?缺少参数：dist 目录}"
DB_PASS="${3:?缺少参数：数据库密码}"
SERVER_IP="${4:-$(hostname -I | awk '{print $1}')}"

APP_USER="collegeorder"
APP_DIR="/opt/collegeorder"
WEB_DIR="/var/www/collegeorder"
DATA_DIR="/var/lib/collegeorder"
UPLOAD_DIR="$DATA_DIR/uploads"
ENV_DIR="/etc/collegeorder"
ENV_FILE="$ENV_DIR/collegeorder.env"
# 库名必须与服务器上已有的库完全一致（Linux 区分大小写）。本项目的线上库叫 CollegeOrder。
DB_NAME="CollegeOrder"
# 专用应用账号，与早期手工建的 collegeorder@% 分开，避免改动它的密码影响其它客户端
DB_USER="coapp"

log() { echo -e "\n\033[1;32m==> $*\033[0m"; }
die() { echo -e "\033[1;31m错误：$*\033[0m" >&2; exit 1; }

[ "$(id -u)" -eq 0 ] || die "请用 root 执行（sudo bash $0 ...）"
[ -f "$JAR_SRC" ] || die "找不到 jar：$JAR_SRC"
[ -d "$DIST_SRC" ] || die "找不到 dist 目录：$DIST_SRC"
[ -f "$DIST_SRC/index.html" ] || die "dist 目录里没有 index.html，前端可能没构建好"

log "1/8 安装运行时（已安装的会跳过）"
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
# MySQL 若已存在（常见于这台机器，早期就装过），不再重复安装
PKGS="openjdk-21-jre-headless nginx curl"
command -v mysqld >/dev/null 2>&1 || PKGS="$PKGS mysql-server"
apt-get install -y -qq $PKGS >/dev/null
java -version 2>&1 | head -1

log "2/8 创建运行用户与目录"
id -u "$APP_USER" >/dev/null 2>&1 || useradd --system --home "$APP_DIR" --shell /usr/sbin/nologin "$APP_USER"
mkdir -p "$APP_DIR" "$WEB_DIR" "$UPLOAD_DIR" "$ENV_DIR"
chown -R "$APP_USER:$APP_USER" "$DATA_DIR"

log "3/8 初始化数据库"
systemctl enable --now mysql >/dev/null 2>&1 || true
mysql --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS \`$DB_NAME\`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$DB_USER'@'127.0.0.1' IDENTIFIED BY '$DB_PASS';
ALTER USER '$DB_USER'@'127.0.0.1' IDENTIFIED BY '$DB_PASS';
GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '$DB_USER'@'127.0.0.1';
FLUSH PRIVILEGES;
SQL
echo "数据库 $DB_NAME 就绪"

log "4/8 生成环境变量（已存在则保留，不覆盖）"
if [ -f "$ENV_FILE" ]; then
    echo "$ENV_FILE 已存在，跳过。如需修改请手工编辑。"
else
    JWT_SECRET="$(openssl rand -base64 48 | tr -d '\n')"
    cat > "$ENV_FILE" <<EOF
SERVER_PORT=8080
SERVER_ADDRESS=127.0.0.1
DB_HOST=127.0.0.1
DB_PORT=3306
DB_NAME=$DB_NAME
DB_USERNAME=$DB_USER
DB_PASSWORD=$DB_PASS
DB_POOL_SIZE=10
JWT_SECRET=$JWT_SECRET
JWT_ACCESS_TTL=PT30M
JWT_REFRESH_TTL=P7D
JWT_COOKIE_SECURE=false
CORS_ALLOWED_ORIGINS=http://$SERVER_IP
UPLOAD_DIR=$UPLOAD_DIR
UPLOAD_MAX_BYTES=5242880
STOCK_LOW_THRESHOLD=5
ORDER_PAY_TIMEOUT=PT15M
TEACHER_DISCOUNT_RATE=0.95
PICKUP_MIN_MINUTES=5
PICKUP_MAX_MINUTES=120
SEED_ENABLED=false
LOG_LEVEL=INFO
# 微信小程序静默登录：留空则不启用（小程序端降级到账号密码登录）。
# 部署后到微信公众平台「开发管理 → 开发设置」取同一对 AppID/AppSecret 填进来，
# 否则小程序端每次 wx-login 都会被拒，表现为「总是要求登录」。
WX_APP_ID=
WX_APP_SECRET=
EOF
    chmod 600 "$ENV_FILE"
    echo "已写入 $ENV_FILE（JWT_SECRET 自动生成）"
fi

log "5/8 部署后端 jar"
install -o "$APP_USER" -g "$APP_USER" -m 640 "$JAR_SRC" "$APP_DIR/college-order-backend-1.0.0.jar"

log "6/8 部署前端静态文件"
rm -rf "${WEB_DIR:?}"/*
cp -r "$DIST_SRC"/* "$WEB_DIR"/
chown -R www-data:www-data "$WEB_DIR"

log "7/8 安装 systemd 与 nginx 配置"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
install -m 644 "$SCRIPT_DIR/collegeorder.service" /etc/systemd/system/collegeorder.service
install -m 644 "$SCRIPT_DIR/nginx-collegeorder.conf" /etc/nginx/conf.d/collegeorder.conf

# Ubuntu 的默认站点会抢 default_server，先摘掉
rm -f /etc/nginx/sites-enabled/default

nginx -t
systemctl daemon-reload
systemctl enable collegeorder >/dev/null
systemctl restart collegeorder
systemctl reload nginx

log "8/8 等待启动并自检"
for i in $(seq 1 30); do
    sleep 2
    if curl -fsS -m 3 http://127.0.0.1/actuator/health >/dev/null 2>&1 \
       || curl -fsS -m 3 http://127.0.0.1:8080/actuator/health >/dev/null 2>&1; then
        break
    fi
    if [ "$i" -eq 30 ]; then
        echo "后端 60 秒内没起来，下面是启动日志："
        journalctl -u collegeorder -n 50 --no-pager
        die "启动失败"
    fi
done

echo
echo "健康检查：$(curl -s -m 3 http://127.0.0.1:8080/actuator/health)"
echo "app-config：$(curl -s -m 3 http://127.0.0.1:8080/api/public/app-config)"
echo "首页状态：$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1/)"
echo "子路由状态：$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1/orders/1)"
echo
echo -e "\033[1;32m部署完成，访问 http://$SERVER_IP/\033[0m"
echo "别忘了在腾讯云控制台安全组放通 TCP:80（8080/3306 不要放通）"
