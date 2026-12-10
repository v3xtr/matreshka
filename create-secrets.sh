#!/usr/bin/env bash
set -euo pipefail

NS="${NS:-default}"

ask() {
  local var="$1" value
  if [[ -n "${!var:-}" ]]; then return; fi
  read -rsp "$var: " value
  echo
  printf -v "$var" '%s' "$value"
}

secret() {
  local ns="$1" name="$2" var key
  shift 2
  local args=()
  for pair in "$@"; do
    var="${pair%%=*}"
    key="${pair#*=}"
    ask "$var"
    args+=("--from-literal=${key}=${!var}")
  done
  kubectl create secret generic "$name" -n "$ns" "${args[@]}" --dry-run=client -o yaml | kubectl apply -f -
}

secret "$NS" jwt-secrets \
  JWT_ACCESS_TOKEN_SECRET=JWT_ACCESS_TOKEN_SECRET \
  JWT_REFRESH_TOKEN_SECRET=JWT_REFRESH_TOKEN_SECRET

secret "$NS" s3-secrets \
  AWS_S3_ACCESS_KEY=AWS_S3_ACCESS_KEY \
  AWS_S3_SECRET_KEY=AWS_S3_SECRET_KEY

for svc in auth chat feed media notification products profile oauth admin; do
  up="$(tr '[:lower:]' '[:upper:]' <<< "$svc")"
  keys=(SPRING_DATASOURCE_USERNAME SPRING_DATASOURCE_PASSWORD SPRING_DATA_REDIS_PASSWORD)
  case "$svc" in
    auth) keys+=(EMAIL_USER EMAIL_PASS sms-ru-api-id) ;;
    oauth) keys+=(EMAIL_USER EMAIL_PASS) ;;
    chat) keys+=(SPRING_DATA_MONGODB_URI) ;;
  esac
  pairs=()
  for key in "${keys[@]}"; do
    pairs+=("${up}_$(tr '[:lower:]-' '[:upper:]_' <<< "$key")=$key")
  done
  secret "$NS" "${svc}-service-secrets" "${pairs[@]}"
done

secret "$NS" thumbnail-service-secrets \
  THUMBNAIL_SPRING_RABBITMQ_USERNAME=SPRING_RABBITMQ_USERNAME \
  THUMBNAIL_SPRING_RABBITMQ_PASSWORD=SPRING_RABBITMQ_PASSWORD

secret monitoring grafana-admin GRAFANA_ADMIN_PASSWORD=password
# Telegram bot for Grafana alerts: token from @BotFather, chat id of the chat/group that receives alerts.
secret monitoring grafana-telegram TELEGRAM_BOT_TOKEN=bot-token TELEGRAM_CHAT_ID=chat-id
