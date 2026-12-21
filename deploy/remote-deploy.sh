#!/usr/bin/env bash
# 目标主机上的部署/回滚脚本（由 CI 通过 SSH 上传到 ${DEPLOY_PATH}/remote-deploy.sh 并调用）。
# 用法：
#   DEPLOY_ACTION=deploy   IMAGE_TAG=sha-abc1234 bash remote-deploy.sh   # 部署指定镜像标签
#   DEPLOY_ACTION=rollback IMAGE_TAG=            bash remote-deploy.sh   # 回滚到上一版本（.previous_tag）
#   DEPLOY_ACTION=rollback IMAGE_TAG=v0.1.0      bash remote-deploy.sh   # 回滚到指定镜像标签
#
# 行为：
#   deploy   ：校验 .env -> 备份数据库 -> 拉取镜像并启动 -> 健康检查；失败时自动回滚到部署前版本并退出非 0。
#   rollback ：直接拉取并启动目标标签 -> 健康检查（不自动再次回滚，避免反复震荡）。
# 版本记录：${DEPLOY_DIR}/.current_tag（当前）、${DEPLOY_DIR}/.previous_tag（上一版本）。
set -euo pipefail

DEPLOY_DIR="${DEPLOY_DIR:-/opt/concrete-platform}"
DEPLOY_ACTION="${DEPLOY_ACTION:-deploy}"
IMAGE_TAG="${IMAGE_TAG:-}"
HEALTH_RETRIES="${HEALTH_RETRIES:-36}"
HEALTH_INTERVAL="${HEALTH_INTERVAL:-5}"

cd "$DEPLOY_DIR"

log() { printf '[deploy] %s\n' "$*"; }
die() { printf '[deploy][ERROR] %s\n' "$*" >&2; exit 1; }

[ -f .env ] || die "缺少 ${DEPLOY_DIR}/.env，请按 docs/cicd.md 准备运行期环境变量"
[ -f docker-compose.yml ] || die "缺少 ${DEPLOY_DIR}/docker-compose.yml"

env_val() {
  grep -E "^${1}=" .env | tail -n 1 | cut -d= -f2- | sed -E "s/^[\"']//; s/[\"']$//" || true
}

[ -n "$(env_val DB_PASSWORD)" ] || die ".env 缺少必填变量 DB_PASSWORD"
[ -n "$(env_val APP_JWT_SECRET)" ] || die ".env 缺少必填变量 APP_JWT_SECRET"

BACKEND_PORT="$(env_val BACKEND_PORT)"; BACKEND_PORT="${BACKEND_PORT:-8080}"
FRONTEND_PORT="$(env_val FRONTEND_PORT)"; FRONTEND_PORT="${FRONTEND_PORT:-8088}"
DB_NAME_VAL="$(env_val DB_NAME)"; DB_NAME_VAL="${DB_NAME_VAL:-concrete_platform}"
DB_USER_VAL="$(env_val DB_USERNAME)"; DB_USER_VAL="${DB_USER_VAL:-concrete}"
DB_PASSWORD_VAL="$(env_val DB_PASSWORD)"

CURRENT_TAG="$(cat .current_tag 2>/dev/null | tr -d '[:space:]' || true)"
PREVIOUS_TAG="$(cat .previous_tag 2>/dev/null | tr -d '[:space:]' || true)"

case "$DEPLOY_ACTION" in
  deploy)
    [ -n "$IMAGE_TAG" ] || die "deploy 需要提供 IMAGE_TAG"
    TARGET_TAG="$IMAGE_TAG"
    ;;
  rollback)
    TARGET_TAG="${IMAGE_TAG:-$PREVIOUS_TAG}"
    [ -n "$TARGET_TAG" ] || die "没有可回滚的历史版本（.previous_tag 为空），请显式传入 image_tag"
    log "回滚目标：${TARGET_TAG}（当前运行：${CURRENT_TAG:-无记录}）"
    ;;
  *)
    die "未知 DEPLOY_ACTION：${DEPLOY_ACTION}"
    ;;
esac

compose() {
  docker compose --env-file .env -f docker-compose.yml "$@"
}

wait_healthy() {
  local i
  for i in $(seq 1 "$HEALTH_RETRIES"); do
    if curl -fsS --max-time 5 "http://127.0.0.1:${BACKEND_PORT}/api/health" >/dev/null 2>&1 \
      && curl -fsS --max-time 5 "http://127.0.0.1:${FRONTEND_PORT}/" >/dev/null 2>&1; then
      return 0
    fi
    sleep "$HEALTH_INTERVAL"
  done
  return 1
}

compose_up() {
  local tag="$1"
  log "拉取并启动镜像标签：${tag}"
  IMAGE_TAG="$tag" compose pull
  IMAGE_TAG="$tag" compose up -d --remove-orphans
}

backup_db() {
  if ! docker ps --format '{{.Names}}' | grep -qx 'concrete-postgres'; then
    log "未检测到运行中的 concrete-postgres 容器，跳过部署前备份"
    return 0
  fi
  local ts file
  mkdir -p backups
  ts="$(date +%Y%m%d-%H%M%S)"
  file="backups/pre-deploy-${TARGET_TAG//[^A-Za-z0-9._-]/_}-${ts}.sql.gz"
  log "部署前备份数据库到：${file}"
  docker exec -e PGPASSWORD="$DB_PASSWORD_VAL" concrete-postgres \
    pg_dump -U "$DB_USER_VAL" -d "$DB_NAME_VAL" --no-owner | gzip > "$file"
  log "数据库备份完成（$(ls -lh "$file" | awk '{print $5}')）"
}

if [ "$DEPLOY_ACTION" = "deploy" ]; then
  backup_db
fi

if compose_up "$TARGET_TAG" && wait_healthy; then
  if [ "$DEPLOY_ACTION" = "deploy" ]; then
    if [ -n "$CURRENT_TAG" ] && [ "$CURRENT_TAG" != "$TARGET_TAG" ]; then
      printf '%s\n' "$CURRENT_TAG" > .previous_tag
    fi
  fi
  printf '%s\n' "$TARGET_TAG" > .current_tag
  log "部署成功，当前版本：${TARGET_TAG}"
  compose ps || true
  curl -fsS "http://127.0.0.1:${BACKEND_PORT}/api/health" && echo
  exit 0
fi

log "健康检查失败（后端 :${BACKEND_PORT}/api/health 或前端 :${FRONTEND_PORT}/），输出最近容器日志：" >&2
compose logs --tail=100 backend frontend >&2 || true

if [ "$DEPLOY_ACTION" = "deploy" ] && [ -n "$CURRENT_TAG" ] && [ "$CURRENT_TAG" != "$TARGET_TAG" ]; then
  log "触发自动回滚到部署前版本：${CURRENT_TAG}" >&2
  if compose_up "$CURRENT_TAG" && wait_healthy; then
    log "自动回滚成功，当前版本恢复为：${CURRENT_TAG}" >&2
  else
    log "自动回滚失败，请立即人工介入（见 docs/cicd.md 回滚步骤）" >&2
  fi
fi

die "部署未成功（目标版本：${TARGET_TAG}）"
