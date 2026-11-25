#!/usr/bin/env bash
# 服务器端启动脚本：读取同目录 .env，启动已打包的 jar。
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f .env ]; then
  echo "[ERROR] backend/.env 不存在，请先复制 .env.example 为 .env 并填写" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
. ./.env
set +a

JAR="target/college-order-backend-1.0.0.jar"
if [ ! -f "$JAR" ]; then
  echo "[ERROR] $JAR 不存在，请先执行 mvn -DskipTests package" >&2
  exit 1
fi

# JAVA_HOME 可能指向已被删除/搬走的 JDK，所以要检查可执行文件本身，
# 只判断变量非空会在 exec 时抛一句难懂的 "No such file or directory"。
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA_BIN="$JAVA_HOME/bin/java"
elif command -v java >/dev/null 2>&1; then
  JAVA_BIN="$(command -v java)"
else
  # 与 run-local.cmd 对齐：Windows 开发机上 IntelliJ 把 JDK 下载到 ~/.jdks，
  # 从 Git Bash 里跑这个脚本时 PATH 里往往没有 java，兜底找一下。
  JAVA_BIN=""
  for candidate in "$HOME"/.jdks/*/bin/java; do
    [ -x "$candidate" ] && JAVA_BIN="$candidate"
  done
fi

if [ -z "$JAVA_BIN" ]; then
  echo "[ERROR] 未找到 java：JAVA_HOME 未设置或指向无效目录，且 PATH 中没有 java" >&2
  echo "        请安装 JDK 17+ 并设置 JAVA_HOME，例如：" >&2
  echo "          export JAVA_HOME=/usr/lib/jvm/java-17-openjdk" >&2
  exit 1
fi

echo "[INFO] java=$JAVA_BIN"
# java -version 输出到 stderr；只取首行，pipefail 下用 || true 兜住 SIGPIPE
"$JAVA_BIN" -version 2>&1 | sed -n '1p' || true
echo "[INFO] 端口=${SERVER_PORT:-8080} 数据库=${DB_HOST:-?}:${DB_PORT:-?}/${DB_NAME:-?} 用户=${DB_USERNAME:-?}"

exec "$JAVA_BIN" -jar "$JAR"
