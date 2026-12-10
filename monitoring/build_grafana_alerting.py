#!/usr/bin/env python3
"""Generates Grafana alerting provisioning for Matreshka: alert rules, the Telegram contact point,
the notification policy and the Telegram message template. Edit thresholds here, then run:

    python3 monitoring/build_grafana_alerting.py

Outputs
  grafana-alerting.yaml                         ConfigMap for the cluster (mounted into Grafana)
  local/monitoring/grafana/alerting/*.yaml      same rules for the local stack, sent to a local webhook,
                                                with short "for" durations so failures can be reproduced

Every rule carries the same diagnostic queries (refIds RPS, BASE, LOAD, ERR, P95, CPU, HEAP, RESTARTS, OOM).
The message template uses them to say whether a problem is load, errors, memory or a crashed service.
Grafana expands $VARS in provisioning files, so every literal "$" below is written as "$".
"""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
PROM, LOKI = "prometheus", "loki"
NS = 'namespace="default"'
APP_REQUESTS = 'http_server_requests_seconds_count{uri!~"/actuator.*"}'
POD_TO_APP = '"app", "$1", "pod", "(.+)-[a-z0-9]+-[a-z0-9]+"'

# Diagnostics attached to every service rule, all aggregated "by (app)" so they join with the alert instance.
DIAGNOSTICS = {
    "RPS": f"sum by (app) (rate({APP_REQUESTS}[5m]))",
    "BASE": f"sum by (app) (rate({APP_REQUESTS}[1h] offset 10m))",
    "ERR": 'clamp_max(100 * sum by (app) (rate(http_server_requests_seconds_count{uri!~"/actuator.*", status=~"5.."}[5m]))'
           f' / clamp_min(sum by (app) (rate({APP_REQUESTS}[5m])), 0.001), 100)',
    "P95": '1000 * histogram_quantile(0.95, sum by (app, le) (rate(http_server_requests_seconds_bucket{uri!~"/actuator.*"}[5m])))',
    "CPU": "100 * avg by (app) (process_cpu_usage)",
    "HEAP": '100 * sum by (app) (jvm_memory_used_bytes{area="heap"}) / sum by (app) (jvm_memory_max_bytes{area="heap"} > 0)',
    "RESTARTS": f"sum by (app) (label_replace(increase(kube_pod_container_status_restarts_total{{{NS}}}[15m]), {POD_TO_APP}))",
    "OOM": f'sum by (app) (label_replace(kube_pod_container_status_last_terminated_reason{{{NS}, reason="OOMKilled"}}, {POD_TO_APP}))',
}

RULES = [
    # name, severity, cause, unit, for (prod), main query (refId V), condition math or None, datasource, summary
    dict(uid="matreshka-service-down", title="Сервис недоступен", severity="critical", cause="down", unit="",
         duration="1m", ds=PROM,
         query=f'(max by (app) (up{{app!=""}}) == 0) or label_replace(kube_deployment_status_replicas_available{{{NS}}} == 0, "app", "$1", "deployment", "(.*)")',
         condition="$V >= 0", summary="Нет ни одного работающего экземпляра сервиса."),
    dict(uid="matreshka-crash-looping", title="Сервис перезапускается", severity="critical", cause="down", unit="перезапусков за 15 мин",
         duration="0s", ds=PROM, query=DIAGNOSTICS["RESTARTS"], condition="$V > 2",
         summary="Поды сервиса падают и перезапускаются."),
    dict(uid="matreshka-error-rate", title="Много ошибок 5xx", severity="critical", cause="errors", unit="% запросов с 5xx",
         duration="2m", ds=PROM, query=DIAGNOSTICS["ERR"],
         extra={"N": 'sum by (app) (increase(http_server_requests_seconds_count{uri!~"/actuator.*", status=~"5.."}[5m]))'},
         condition="$V > 5 && $N >= 10", summary="Больше 5% запросов заканчиваются ошибкой сервера."),
    dict(uid="matreshka-auth-broken", title="Вход/регистрация не работают", severity="critical", cause="errors",
         unit="ошибок 5xx за 5 мин", duration="0s", ds=PROM,
         query='sum by (app) (increase(http_server_requests_seconds_count{app=~"auth-service|oauth-service", status=~"5..", uri=~"/api/(auth|oauth)/.*"}[5m]))',
         condition="$V >= 3", summary="Пользователи не могут войти или зарегистрироваться."),
    dict(uid="matreshka-load-spike", title="Резкий рост нагрузки", severity="warning", cause="load", unit="",
         duration="5m", ds=PROM, query=None, condition="$LOAD >= 3 && $RPS >= 2",
         summary="Запросов в 3+ раза больше, чем обычно за последний час."),
    dict(uid="matreshka-slow-responses", title="Медленные ответы", severity="warning", cause="slow", unit="мс (p95)",
         duration="10m", ds=PROM, query=DIAGNOSTICS["P95"], condition="$V > 1500 && $RPS > 0.2",
         summary="95% запросов отвечают дольше 1,5 секунды."),
    dict(uid="matreshka-kafka-lag", title="Kafka: консьюмер отстаёт", severity="warning", cause="lag", unit="сообщений в очереди",
         duration="10m", ds=PROM, query="max by (app) (kafka_consumer_fetch_manager_records_lag_max)", condition="$V > 1000",
         summary="Сервис не успевает обрабатывать сообщения: события доходят с задержкой."),
    dict(uid="matreshka-consumer-failing", title="Kafka: сообщения не обрабатываются", severity="warning", cause="consumer",
         unit="ошибок за 10 мин", duration="0s", ds=LOKI,
         query=f'sum by (app) (count_over_time({{{NS}}} |= "Message handling failed" [10m]))', condition="$V > 5",
         summary="Обработчик Kafka раз за разом падает на сообщениях."),
    dict(uid="matreshka-video-saga-failing", title="Видео не обрабатываются", severity="warning", cause="video",
         unit="неудачных обработок за 15 мин", duration="0s", ds=LOKI,
         query=f'sum by (app) (count_over_time({{{NS}, app="media-service"}} |= "Video processing saga failed" [15m]))',
         condition="$V > 3", summary="Конвертация видео падает или не укладывается в таймаут."),
    dict(uid="matreshka-outbox-stuck", title="События не публикуются (outbox)", severity="warning", cause="outbox",
         unit="ошибок за 10 мин", duration="0s", ds=LOKI,
         query=f'sum by (app) (count_over_time({{{NS}}} |~ "Failed to publish outbox event|Critical error while sending event" [10m]))',
         condition="$V > 3", summary="Новые пользователи не доходят до остальных сервисов."),
    dict(uid="matreshka-db-pool", title="Пул соединений с БД исчерпан", severity="warning", cause="database", unit="% пула занято",
         duration="5m", ds=PROM, query="100 * sum by (app) (hikaricp_connections_active) / sum by (app) (hikaricp_connections_max)",
         condition="$V >= 90", summary="Почти все соединения с базой заняты — скоро начнутся таймауты."),
    dict(uid="matreshka-memory", title="Не хватает памяти", severity="warning", cause="memory", unit="% heap занято",
         duration="10m", ds=PROM, query=DIAGNOSTICS["HEAP"], condition="$V >= 90",
         summary="Heap почти заполнен — возможен OOM и перезапуск."),
    dict(uid="matreshka-disk", title="Заканчивается диск", severity="warning", cause="disk", unit="% диска занято",
         duration="10m", ds=PROM, diagnostics=False,
         query='100 * (1 - max by (instance, mountpoint) (node_filesystem_avail_bytes{fstype!~"tmpfs|overlay|squashfs"})'
               ' / max by (instance, mountpoint) (node_filesystem_size_bytes{fstype!~"tmpfs|overlay|squashfs"}))',
         condition="$V > 85", summary="На сервере кончается место: Postgres, Kafka или Loki перестанут писать."),
]

CAUSE_HINTS = {
    "lag": "Консьюмер не успевает: проверь, не упал ли он и не выросла ли нагрузка на топик.",
    "consumer": "Сообщение роняет обработчик — смотри ERROR и стектрейс в логах сервиса по traceId.",
    "video": "Проверь video-converter (ffmpeg, место на диске) и доступ к S3.",
    "outbox": "Kafka недоступна для сервиса или не проходит отправка — смотри логи outbox.",
    "database": "Медленные запросы или утечка соединений: смотри p95 и логи сервиса.",
    "disk": "Освободи место или увеличь том: логи, Kafka, Postgres.",
    "slow": "Медленная зависимость (БД, Elasticsearch, S3) или тяжёлые запросы.",
}

TEMPLATE = r'''{{ define "matreshka.value" }}{{ printf "%.1f" . }}{{ end }}

{{ define "matreshka.cause" -}}
{{- if eq .Labels.cause "down" -}}
  {{- if gt (index .Values "OOM") 0.0 -}}Процесс убит из-за нехватки памяти (OOMKilled){{ if ge (index .Values "LOAD") 2.0 }} на фоне роста нагрузки ×{{ template "matreshka.value" (index .Values "LOAD") }}{{ end }}.
  {{- else if gt (index .Values "RESTARTS") 0.0 -}}Сервис падает с ошибкой и перезапускается — смотри ERROR в логах последнего запуска.
  {{- else -}}Сервис не отвечает: процесс остановлен, не стартует или не проходит проверку готовности.{{ end -}}
{{- else if and (ge (index .Values "LOAD") 2.0) (ge (index .Values "ERR") 5.0) -}}Рост нагрузки ×{{ template "matreshka.value" (index .Values "LOAD") }} — сервис не справляется: {{ template "matreshka.value" (index .Values "ERR") }}% запросов с ошибкой.
{{- else if ge (index .Values "LOAD") 2.0 -}}Рост нагрузки ×{{ template "matreshka.value" (index .Values "LOAD") }}. Ошибок почти нет — сервис пока справляется.
{{- else if ge (index .Values "ERR") 5.0 -}}Ошибка в сервисе, не нагрузка: трафик обычный, но {{ template "matreshka.value" (index .Values "ERR") }}% запросов падают. Смотри ERROR в логах.
{{- else if ge (index .Values "HEAP") 90.0 -}}Нехватка памяти: heap занят на {{ template "matreshka.value" (index .Values "HEAP") }}%.
{{- else if ge (index .Values "CPU") 85.0 -}}Высокая загрузка CPU: {{ template "matreshka.value" (index .Values "CPU") }}%.
{{- else -}}{{ .Annotations.hint }}{{ end -}}
{{- end }}

{{ define "matreshka.alert" -}}
{{ if eq .Labels.severity "critical" }}🔴{{ else }}🟠{{ end }} <b>{{ .Labels.alertname }}</b>
Сервис: <b>{{ if .Labels.app }}{{ .Labels.app }}{{ else }}{{ .Labels.instance }} {{ .Labels.mountpoint }}{{ end }}</b>
{{ .Annotations.summary }}
{{ if .Annotations.unit }}Значение: {{ template "matreshka.value" (index .Values "V") }} {{ .Annotations.unit }}
{{ end }}
<b>Вероятная причина:</b> {{ template "matreshka.cause" . }}
{{ if .Labels.app }}
<b>Диагностика</b> (5 мин):
• Нагрузка: {{ template "matreshka.value" (index .Values "RPS") }} rps, обычно {{ template "matreshka.value" (index .Values "BASE") }} (×{{ template "matreshka.value" (index .Values "LOAD") }})
• Ошибки 5xx: {{ template "matreshka.value" (index .Values "ERR") }}%
• p95: {{ template "matreshka.value" (index .Values "P95") }} мс
• CPU: {{ template "matreshka.value" (index .Values "CPU") }}%, heap: {{ template "matreshka.value" (index .Values "HEAP") }}%
• Перезапуски за 15 мин: {{ template "matreshka.value" (index .Values "RESTARTS") }}
Логи: Explore → Loki → {app="{{ .Labels.app }}"} |= "ERROR"
{{ end -}}
Открыть в Grafana: {{ .GeneratorURL }}
{{- end }}

{{ define "matreshka.telegram" -}}
{{ range .Alerts.Firing }}{{ template "matreshka.alert" . }}

{{ end -}}
{{ range .Alerts.Resolved }}✅ <b>Восстановлено:</b> {{ .Labels.alertname }} — {{ if .Labels.app }}{{ .Labels.app }}{{ else }}{{ .Labels.instance }}{{ end }}
{{ end -}}
{{- end }}
'''


def with_zero_fallback(expr):
    """Grafana marks the whole rule NoData (and never fires it) when any query is empty. Diagnostics such as
    restarts or OOM kills are usually empty, so they fall back to 0 for every known service."""
    # "> = 0" drops NaN (idle services have NaN latency and lag); Grafana treats a NaN condition as firing.
    return f'(({expr}) >= 0) or (0 * max by (app) (up{{app!=""}}))'


def query(ref, expr, ds):
    if ds == PROM:
        model = {"refId": ref, "expr": expr, "instant": True, "range": False}
    else:
        model = {"refId": ref, "expr": expr, "queryType": "instant"}
    return {"refId": ref, "relativeTimeRange": {"from": 900, "to": 0}, "datasourceUid": ds, "model": model}


def math(ref, expression):
    return {"refId": ref, "datasourceUid": "__expr__",
            "model": {"refId": ref, "type": "math", "expression": expression}}


def build_rule(spec, fast):
    data = []
    if spec["query"] is not None:
        main = f'({spec["query"]}) >= 0' if spec["ds"] == PROM else spec["query"]  # drop NaN
        data.append(query("V", main, spec["ds"]))
    for ref, expr in spec.get("extra", {}).items():
        data.append(query(ref, expr, PROM))
    if spec.get("diagnostics", True):
        for ref, expr in DIAGNOSTICS.items():
            safe = with_zero_fallback(expr)
            if ref == "BASE":
                safe = f"clamp_min({safe}, 0.05)"  # the load ratio never divides by zero
            data.append(query(ref, safe, PROM))
        data.append(math("LOAD", "$RPS / $BASE"))
    data.append(math("C", spec["condition"]))
    return {
        "uid": spec["uid"],
        "title": spec["title"],
        "condition": "C",
        "data": data,
        "noDataState": "OK",
        "execErrState": "Error",
        "for": "30s" if fast and spec["duration"] != "0s" else spec["duration"],
        "labels": {"severity": spec["severity"], "cause": spec["cause"]},
        "annotations": {"summary": spec["summary"], "unit": spec["unit"], "hint": CAUSE_HINTS.get(spec["cause"], "")},
        "isPaused": False,
    }


def rules_file(fast):
    groups = []
    for severity in ("critical", "warning"):
        groups.append({
            "orgId": 1,
            "name": f"matreshka-{severity}",
            "folder": "Matreshka",
            "interval": "30s" if fast else "1m",
            "rules": [build_rule(r, fast) for r in RULES if r["severity"] == severity],
        })
    return {"apiVersion": 1, "groups": groups}


def notifications_file(receiver_settings, receiver_type, fast):
    return {
        "apiVersion": 1,
        "templates": [{"orgId": 1, "name": "matreshka", "template": TEMPLATE}],
        "contactPoints": [{
            "orgId": 1,
            "name": "matreshka-telegram",
            "receivers": [{"uid": "matreshka-telegram", "type": receiver_type, "settings": receiver_settings,
                           "disableResolveMessage": False}],
        }],
        "policies": [{
            "orgId": 1,
            "receiver": "matreshka-telegram",
            "group_by": ["alertname", "app"],
            "group_wait": "10s" if fast else "30s",
            "group_interval": "1m" if fast else "5m",
            "repeat_interval": "4h",
            "routes": [{"receiver": "matreshka-telegram", "object_matchers": [["severity", "=", "critical"]],
                        "repeat_interval": "1h"}],
        }],
    }


def to_yaml(data):
    # JSON is valid YAML; Grafana reads it without needing a YAML library here.
    return json.dumps(data, ensure_ascii=False, indent=2) + "\n"


def indent(text, spaces):
    pad = " " * spaces
    return "".join(pad + line if line.strip() else line for line in text.splitlines(keepends=True))


def main():
    telegram = {"bottoken": "$TELEGRAM_BOT_TOKEN", "chatid": "$TELEGRAM_CHAT_ID", "parse_mode": "HTML",
                "disable_web_page_preview": True, "message": '{{ template "matreshka.telegram" . }}'}
    prod_rules = to_yaml(rules_file(fast=False))
    prod_notifications = to_yaml(notifications_file(telegram, "telegram", fast=False))
    configmap = (
        "# Generated by monitoring/build_grafana_alerting.py — edit the generator, not this file.\n"
        "apiVersion: v1\nkind: ConfigMap\nmetadata:\n  name: grafana-alerting\n  namespace: monitoring\n"
        "data:\n  rules.yaml: |\n" + indent(prod_rules, 4) + "  notifications.yaml: |\n" + indent(prod_notifications, 4)
    )
    (ROOT / "grafana-alerting.yaml").write_text(configmap, encoding="utf-8")

    local = ROOT / "local/monitoring/grafana/alerting"
    local.mkdir(parents=True, exist_ok=True)
    # Passed through an env var like the Telegram secrets in production, which proves the expansion works.
    webhook = {"url": "$ALERT_WEBHOOK_URL", "httpMethod": "POST",
               "title": "matreshka", "message": '{{ template "matreshka.telegram" . }}'}
    (local / "rules.yaml").write_text(to_yaml(rules_file(fast=True)), encoding="utf-8")
    (local / "notifications.yaml").write_text(to_yaml(notifications_file(webhook, "webhook", fast=True)), encoding="utf-8")
    print(f"wrote grafana-alerting.yaml ({len(RULES)} rules) and local/monitoring/grafana/alerting/")


if __name__ == "__main__":
    main()
