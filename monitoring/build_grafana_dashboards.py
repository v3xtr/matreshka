#!/usr/bin/env python3
"""Generates the Matreshka Grafana dashboards. Edit panels here, then run:

    python3 monitoring/build_grafana_dashboards.py

Outputs
  grafana-dashboards.yaml                      ConfigMaps for the cluster (picked up by the Grafana dashboard sidecar)
  local/monitoring/grafana/dashboards/*.json   the same dashboards for the local monitoring stack

Every query selects services by the pod label "app" (Kubernetes Deployment name), like the alert rules.
"""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
PROM = {"type": "prometheus", "uid": "prometheus"}
LOKI = {"type": "loki", "uid": "loki"}
SERVICES = ("auth-service|oauth-service|profile-service|media-service|chat-service|products-service|feed-service"
            "|notifications-service|video-converter|admin-service|thumbnail-service")
REQ = 'http_server_requests_seconds_count{app=~"$app", uri!~"/actuator.*"}'
REQ_BUCKET = 'http_server_requests_seconds_bucket{app=~"$app", uri!~"/actuator.*"}'
LEVEL = '| regexp "^\\\\S+\\\\s+(?P<level>TRACE|DEBUG|INFO|WARN|ERROR)\\\\s" | level != ""'

GREEN, YELLOW, ORANGE, RED, BLUE = "green", "#EAB839", "orange", "red", "blue"


# ---------------------------------------------------------------- panel helpers

class Layout:
    """Places panels left to right in a 24-column grid, wrapping to a new line."""

    def __init__(self):
        self.x = self.y = self.row_h = 0
        self.panels = []
        self.next_id = 1

    def add(self, panel, w, h):
        if self.x + w > 24:
            self.x, self.y, self.row_h = 0, self.y + self.row_h, 0
        panel["id"] = self.next_id
        panel["gridPos"] = {"x": self.x, "y": self.y, "w": w, "h": h}
        self.next_id += 1
        self.panels.append(panel)
        self.x += w
        self.row_h = max(self.row_h, h)

    def row(self, title):
        self.x, self.y = 0, self.y + self.row_h
        self.row_h = 0
        self.add({"type": "row", "title": title, "collapsed": False, "panels": []}, 24, 1)
        self.x, self.y, self.row_h = 0, self.y + 1, 0


def target(expr, legend="", ds=PROM, ref="A", instant=False, fmt=None):
    t = {"refId": ref, "datasource": ds, "expr": expr}
    if ds is PROM:
        t.update({"legendFormat": legend or "__auto", "range": not instant, "instant": instant})
        if fmt:
            t["format"] = fmt
    else:
        t.update({"legendFormat": legend, "queryType": "instant" if instant else "range"})
    return t


def thresholds(*steps):
    """steps: (value, color) pairs; the first value is the base (None)."""
    return {"mode": "absolute", "steps": [{"value": v, "color": c} for v, c in steps]}


def stat(title, expr, unit="short", steps=((None, GREEN),), decimals=None, desc="", ds=PROM, mappings=None,
         color_mode="background", graph=True):
    defaults = {"unit": unit, "thresholds": thresholds(*steps), "color": {"mode": "thresholds"}}
    if decimals is not None:
        defaults["decimals"] = decimals
    if mappings:
        defaults["mappings"] = mappings
    # Log counts over the whole period are one number: an instant query is exact and cheap.
    return {"type": "stat", "title": title, "description": desc, "datasource": ds,
            "targets": [target(expr, ds=ds, instant=ds is LOKI)],
            "fieldConfig": {"defaults": defaults, "overrides": []},
            "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                        "colorMode": color_mode, "graphMode": "area" if graph else "none", "textMode": "value",
                        "justifyMode": "center", "orientation": "auto"}}


def timeseries(title, targets, unit="short", desc="", stack=False, bars=False, steps=None, min0=True,
               legend_calcs=("mean", "max"), fill=12):
    custom = {"drawStyle": "bars" if bars else "line", "lineWidth": 2, "fillOpacity": 70 if bars else fill,
              "gradientMode": "opacity", "showPoints": "never", "spanNulls": True,
              "stacking": {"mode": "normal" if stack else "none", "group": "A"}}
    defaults = {"unit": unit, "custom": custom, "color": {"mode": "palette-classic"}}
    if min0:
        defaults["min"] = 0
    if steps:
        defaults["thresholds"] = thresholds(*steps)
        custom["thresholdsStyle"] = {"mode": "dashed"}
    sources = {t["datasource"]["uid"] for t in targets}
    panel_ds = targets[0]["datasource"] if len(sources) == 1 else {"type": "datasource", "uid": "-- Mixed --"}
    return {"type": "timeseries", "title": title, "description": desc,
            "datasource": panel_ds, "targets": targets,
            "fieldConfig": {"defaults": defaults, "overrides": []},
            "options": {"legend": {"displayMode": "table", "placement": "right", "calcs": list(legend_calcs),
                                   "sortBy": "Max", "sortDesc": True},
                        "tooltip": {"mode": "multi", "sort": "desc"}}}


def logs(title, expr, desc=""):
    return {"type": "logs", "title": title, "description": desc, "datasource": LOKI,
            "targets": [target(expr, ds=LOKI)],
            "options": {"showTime": True, "wrapLogMessage": True, "sortOrder": "Descending",
                        "enableLogDetails": True, "dedupStrategy": "none", "prettifyLogMessage": False}}


def text(title, content):
    return {"type": "text", "title": title, "options": {"mode": "markdown", "content": content}}


def link(title, uid, keep_vars=True):
    return {"title": title, "type": "link", "url": f"/d/{uid}", "keepTime": True, "includeVars": keep_vars,
            "icon": "dashboard", "targetBlank": False}


def nav_links(current):
    pages = [("Обзор", "matreshka-overview"), ("Сервис", "matreshka-service"),
             ("Бизнес-события", "matreshka-business"), ("Поиск по логам", "matreshka-logs"),
             ("Кластер", "matreshka-cluster")]
    return [link(title, uid, keep_vars=False) for title, uid in pages if uid != current]


def var_services(multi=True, include_all=True, current_all=True):
    return {"type": "custom", "name": "app", "label": "Сервис", "query": SERVICES.replace("|", ","),
            "multi": multi, "includeAll": include_all, "allValue": SERVICES,
            "current": {"text": "All", "value": "$__all"} if current_all else {}}


def var_textbox(name, label):
    return {"type": "textbox", "name": name, "label": label, "query": "", "current": {"text": "", "value": ""}}


def dashboard(uid, title, layout, variables=(), desc="", refresh="30s", time_from="now-3h"):
    board = {
        "uid": uid, "title": title, "description": desc, "tags": ["matreshka"], "timezone": "browser",
        "editable": True, "graphTooltip": 1, "schemaVersion": 39, "version": 1,
        "time": {"from": time_from, "to": "now"}, "links": nav_links(uid),
        "templating": {"list": list(variables)}, "panels": layout.panels,
        "annotations": {"list": []},
    }
    if refresh:  # an empty "refresh" string stops Grafana 12 from rendering any panel
        board["refresh"] = refresh
    return board


# ---------------------------------------------------------------- shared queries

def rps(by="app"):
    return f"sum by ({by}) (rate({REQ}[$__rate_interval]))"


def err_rate(by="app"):
    return f'sum by ({by}) (rate(http_server_requests_seconds_count{{app=~"$app", uri!~"/actuator.*", status=~"5.."}}[$__rate_interval]))'


def p95(by="app"):
    return f"1000 * histogram_quantile(0.95, sum by ({by}, le) (rate({REQ_BUCKET}[$__rate_interval])))"


def loki_count(selector, line_filter, rng="$__auto", by=""):
    grouping = f" by ({by})" if by else ""
    return f'sum{grouping} (count_over_time({selector} {line_filter} [{rng}]))'


ALL_APPS = '{app=~"$app"}'

# ---------------------------------------------------------------- 1. overview


def overview():
    lay = Layout()
    lay.add(text("", "### 🪆 Матрешка — состояние системы\n"
                     "Зелёное — всё хорошо. Клик по сервису в таблице открывает его подробный дашборд. "
                     "Алерты приходят в Telegram, здесь видно, *что* именно происходит."), 24, 2)
    lay.add(stat("Сервисов работает", f'count(max by (app) (up{{app=~"$app"}}) == 1) or vector(0)',
                 desc="Сервисы, у которых отвечает хотя бы один экземпляр.", graph=False), 4, 4)
    lay.add(stat("Сервисов лежит", f'count(max by (app) (up{{app=~"$app"}}) == 0) or vector(0)',
                 steps=((None, GREEN), (1, RED)), desc="Сервисы, у которых не отвечает ни один экземпляр.",
                 graph=False), 4, 4)
    lay.add(stat("Запросов в секунду", f"sum(rate({REQ}[$__rate_interval]))", unit="reqps", decimals=1,
                 steps=((None, BLUE),), color_mode="value"), 4, 4)
    lay.add(stat("Ошибки 5xx", f'100 * sum(rate(http_server_requests_seconds_count{{app=~"$app", uri!~"/actuator.*", status=~"5.."}}[$__rate_interval]))'
                               f" / clamp_min(sum(rate({REQ}[$__rate_interval])), 0.0001) or vector(0)",
                 unit="percent", decimals=2, steps=((None, GREEN), (1, YELLOW), (5, RED)),
                 desc="Доля запросов, завершившихся ошибкой сервера."), 4, 4)
    lay.add(stat("Время ответа p95", f"1000 * histogram_quantile(0.95, sum by (le) (rate({REQ_BUCKET}[$__rate_interval])))",
                 unit="ms", decimals=0, steps=((None, GREEN), (500, YELLOW), (1500, RED)),
                 desc="95% запросов быстрее этого значения."), 4, 4)
    lay.add(stat("Ошибок в логах (5 мин)", loki_count('{app=~"$app"}', '|= " ERROR "', "5m") + " or vector(0)",
                 ds=LOKI, steps=((None, GREEN), (1, YELLOW), (20, RED)),
                 desc="Строки уровня ERROR во всех сервисах за последние 5 минут."), 4, 4)

    # Health table: one row per service, several instant queries merged by "app".
    table_targets = [
        target(f'max by (app) (up{{app=~"$app"}})', ref="UP", instant=True, fmt="table"),
        target(f"sum by (app) (rate({REQ}[5m]))", ref="RPS", instant=True, fmt="table"),
        target(f'100 * sum by (app) (rate(http_server_requests_seconds_count{{app=~"$app", uri!~"/actuator.*", status=~"5.."}}[5m]))'
               f" / clamp_min(sum by (app) (rate({REQ}[5m])), 0.0001)", ref="ERR", instant=True, fmt="table"),
        target(f"1000 * histogram_quantile(0.95, sum by (app, le) (rate({REQ_BUCKET}[5m])))", ref="P95", instant=True, fmt="table"),
        target('100 * avg by (app) (process_cpu_usage{app=~"$app"})', ref="CPU", instant=True, fmt="table"),
        target('100 * sum by (app) (jvm_memory_used_bytes{app=~"$app", area="heap"}) / sum by (app) (jvm_memory_max_bytes{app=~"$app", area="heap"} > 0)',
               ref="HEAP", instant=True, fmt="table"),
        target('max by (app) (kafka_consumer_fetch_manager_records_lag_max{app=~"$app"} >= 0)', ref="LAG", instant=True, fmt="table"),
        target('count by (app) (up{app=~"$app"} == 1)', ref="PODS", instant=True, fmt="table"),
    ]
    names = {"Value #UP": "Статус", "Value #RPS": "Запросов/с", "Value #ERR": "Ошибки 5xx", "Value #P95": "p95",
             "Value #CPU": "CPU", "Value #HEAP": "Heap", "Value #LAG": "Kafka lag", "Value #PODS": "Экземпляров",
             "app": "Сервис"}

    def col(name, props):
        return {"matcher": {"id": "byName", "options": name}, "properties": props}

    def cell(steps):
        return [{"id": "custom.cellOptions", "value": {"type": "color-background", "mode": "gradient"}},
                {"id": "thresholds", "value": thresholds(*steps)}]

    lay.add({
        "type": "table", "title": "Сервисы сейчас", "datasource": PROM, "targets": table_targets,
        "description": "Последние 5 минут. Клик по имени сервиса открывает его дашборд.",
        "transformations": [{"id": "merge", "options": {}},
                            {"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": names,
                                                           "indexByName": {"app": 0, "Value #UP": 1, "Value #PODS": 2,
                                                                           "Value #RPS": 3, "Value #ERR": 4, "Value #P95": 5,
                                                                           "Value #CPU": 6, "Value #HEAP": 7, "Value #LAG": 8}}}],
        "fieldConfig": {"defaults": {"custom": {"align": "center"}, "decimals": 1}, "overrides": [
            col("Сервис", [{"id": "links", "value": [{"title": "Открыть сервис",
                                                      "url": "/d/matreshka-service?var-app=${__value.raw}&${__url_time_range}"}]},
                          {"id": "custom.align", "value": "left"}, {"id": "custom.width", "value": 210}]),
            col("Статус", [{"id": "mappings", "value": [{"type": "value", "options": {
                "1": {"text": "✅ работает", "color": GREEN}, "0": {"text": "🔴 лежит", "color": RED}}}]},
                {"id": "custom.cellOptions", "value": {"type": "color-background"}}]),
            col("Запросов/с", [{"id": "unit", "value": "reqps"}]),
            col("Ошибки 5xx", [{"id": "unit", "value": "percent"}] + cell(((None, GREEN), (1, YELLOW), (5, RED)))),
            col("p95", [{"id": "unit", "value": "ms"}, {"id": "decimals", "value": 0}] + cell(((None, GREEN), (500, YELLOW), (1500, RED)))),
            col("CPU", [{"id": "unit", "value": "percent"}] + cell(((None, GREEN), (70, YELLOW), (85, RED)))),
            col("Heap", [{"id": "unit", "value": "percent"}] + cell(((None, GREEN), (75, YELLOW), (90, RED)))),
            col("Kafka lag", [{"id": "decimals", "value": 0}] + cell(((None, GREEN), (100, YELLOW), (1000, RED)))),
            col("Экземпляров", [{"id": "decimals", "value": 0}]),
        ]},
        "options": {"showHeader": True, "cellHeight": "md", "sortBy": [{"displayName": "Статус", "desc": False}]},
    }, 24, 14)

    lay.row("Трафик и ошибки")
    lay.add(timeseries("Запросы в секунду по сервисам", [target(rps(), "{{app}}")], unit="reqps", stack=True), 12, 8)
    lay.add(timeseries("Ошибки 5xx в секунду по сервисам", [target(err_rate(), "{{app}}")], unit="reqps", bars=True,
                       stack=True, desc="Каждый столбик — ошибки сервера за интервал."), 12, 8)
    lay.add(timeseries("Время ответа p95 по сервисам", [target(p95(), "{{app}}")], unit="ms",
                       steps=((None, GREEN), (1500, RED)), desc="Пунктир — порог алерта «Медленные ответы»."), 12, 8)
    lay.add(timeseries("Ответы по статусам", [target(f'sum by (status) (rate({REQ}[$__rate_interval]))', "{{status}}")],
                       unit="reqps", stack=True), 12, 8)

    lay.row("Kafka и логи")
    lay.add(timeseries("Kafka: отставание консьюмеров", [target('max by (app) (kafka_consumer_fetch_manager_records_lag_max{app=~"$app"} >= 0)', "{{app}}")],
                       steps=((None, GREEN), (1000, RED)), desc="Сколько сообщений ждут обработки. Пунктир — порог алерта."), 8, 8)
    lay.add(timeseries("Kafka: события по топикам", [target(
        loki_count('{app=~"$app"}', '|= "Message published" | regexp "destination=(?P<destination>\\\\S+)"', by="destination"),
        "{{destination}}", ds=LOKI)], bars=True, stack=True, desc="Опубликованные сообщения по топикам (из логов)."), 8, 8)
    lay.add(timeseries("Ошибки в логах по сервисам", [target(
        loki_count('{app=~"$app"}', '|= " ERROR "', by="app"), "{{app}}", ds=LOKI)], bars=True, stack=True), 8, 8)
    # Kafka client internals ("o.a.k.") log routine rebalancing at WARN; they are not problems of the app.
    lay.add(logs("Последние ошибки и предупреждения", '{app=~"$app"} |~ " (ERROR|WARN) " !~ "o\\\\.a\\\\.k\\\\."',
                 desc="Раскрой строку, чтобы увидеть traceId и стектрейс. Ссылка «View trace in Zipkin» откроет весь запрос."), 24, 12)

    return dashboard("matreshka-overview", "Матрешка — Обзор системы", lay, [var_services()],
                     desc="Состояние всех сервисов на одном экране.")


# ---------------------------------------------------------------- 2. service


def service():
    lay = Layout()
    one = '{app=~"$app"}'
    lay.add(stat("Статус", 'max(up{app=~"$app"})', graph=False,
                 mappings=[{"type": "value", "options": {"1": {"text": "работает", "color": GREEN},
                                                         "0": {"text": "лежит", "color": RED}}}],
                 steps=((None, RED), (1, GREEN))), 4, 4)
    lay.add(stat("Экземпляров", 'count(up{app=~"$app"} == 1) or vector(0)', graph=False, steps=((None, BLUE),),
                 color_mode="value"), 3, 4)
    lay.add(stat("Запросов/с", f"sum(rate({REQ}[$__rate_interval]))", unit="reqps", decimals=1,
                 steps=((None, BLUE),), color_mode="value"), 4, 4)
    lay.add(stat("Ошибки 5xx", f'100 * sum(rate(http_server_requests_seconds_count{{app=~"$app", uri!~"/actuator.*", status=~"5.."}}[$__rate_interval]))'
                               f" / clamp_min(sum(rate({REQ}[$__rate_interval])), 0.0001) or vector(0)",
                 unit="percent", decimals=2, steps=((None, GREEN), (1, YELLOW), (5, RED))), 4, 4)
    lay.add(stat("p95", f"1000 * histogram_quantile(0.95, sum by (le) (rate({REQ_BUCKET}[$__rate_interval])))",
                 unit="ms", decimals=0, steps=((None, GREEN), (500, YELLOW), (1500, RED))), 3, 4)
    lay.add(stat("Работает без перезапуска", 'min(process_uptime_seconds{app=~"$app"})', unit="s", graph=False,
                 steps=((None, ORANGE), (600, GREEN)), color_mode="value"), 6, 4)

    lay.row("HTTP")
    lay.add(timeseries("Запросы по эндпоинтам", [target(f'sum by (method, uri) (rate({REQ}[$__rate_interval]))',
                                                        "{{method}} {{uri}}")], unit="reqps", stack=True), 12, 9)
    lay.add(timeseries("Ответы по статусам", [target(f'sum by (status) (rate({REQ}[$__rate_interval]))', "{{status}}")],
                       unit="reqps", stack=True, bars=True), 12, 9)
    lay.add(timeseries("Время ответа: p50 / p95 / p99", [
        target(f"1000 * histogram_quantile(0.50, sum by (le) (rate({REQ_BUCKET}[$__rate_interval])))", "p50", ref="A"),
        target(f"1000 * histogram_quantile(0.95, sum by (le) (rate({REQ_BUCKET}[$__rate_interval])))", "p95", ref="B"),
        target(f"1000 * histogram_quantile(0.99, sum by (le) (rate({REQ_BUCKET}[$__rate_interval])))", "p99", ref="C"),
    ], unit="ms", steps=((None, GREEN), (1500, RED))), 12, 9)
    lay.add({
        "type": "table", "title": "Эндпоинты: самые медленные и нагруженные", "datasource": PROM,
        "description": "За выбранный период. Сортировка по клику на заголовок.",
        "targets": [
            target(f'sum by (method, uri) (increase({REQ}[$__range]))', ref="CNT", instant=True, fmt="table"),
            target(f'1000 * sum by (method, uri) (increase(http_server_requests_seconds_sum{{app=~"$app", uri!~"/actuator.*"}}[$__range]))'
                   f' / clamp_min(sum by (method, uri) (increase({REQ}[$__range])), 1)', ref="AVG", instant=True, fmt="table"),
            target(f'1000 * max by (method, uri) (http_server_requests_seconds_max{{app=~"$app", uri!~"/actuator.*"}})', ref="MAX", instant=True, fmt="table"),
            target(f'sum by (method, uri) (increase(http_server_requests_seconds_count{{app=~"$app", uri!~"/actuator.*", status=~"5.."}}[$__range]))',
                   ref="ERR", instant=True, fmt="table"),
        ],
        "transformations": [{"id": "merge", "options": {}},
                            {"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {
                                "method": "Метод", "uri": "Эндпоинт", "Value #CNT": "Запросов", "Value #AVG": "Среднее, мс",
                                "Value #MAX": "Максимум, мс", "Value #ERR": "Ошибок 5xx"}}}],
        "fieldConfig": {"defaults": {"decimals": 0, "custom": {"align": "auto"}}, "overrides": [
            {"matcher": {"id": "byName", "options": "Метод"}, "properties": [{"id": "custom.width", "value": 75}]},
            {"matcher": {"id": "byName", "options": "Запросов"}, "properties": [{"id": "custom.width", "value": 90}]},
            {"matcher": {"id": "byName", "options": "Среднее, мс"}, "properties": [
                {"id": "custom.cellOptions", "value": {"type": "color-background", "mode": "gradient"}},
                {"id": "thresholds", "value": thresholds((None, GREEN), (300, YELLOW), (1000, RED))}]},
            {"matcher": {"id": "byName", "options": "Ошибок 5xx"}, "properties": [
                {"id": "custom.cellOptions", "value": {"type": "color-text"}},
                {"id": "thresholds", "value": thresholds((None, GREEN), (1, RED))}]},
        ]},
        "options": {"sortBy": [{"displayName": "Среднее, мс", "desc": True}], "cellHeight": "sm"},
    }, 12, 9)

    lay.row("JVM и ресурсы")
    lay.add(timeseries("Память heap", [
        target('sum(jvm_memory_used_bytes{app=~"$app", area="heap"})', "занято", ref="A"),
        target('sum(jvm_memory_committed_bytes{app=~"$app", area="heap"})', "выделено", ref="B"),
        target('sum(jvm_memory_max_bytes{app=~"$app", area="heap"} > 0)', "максимум", ref="C"),
    ], unit="bytes", legend_calcs=("lastNotNull", "max")), 8, 8)
    lay.add(timeseries("CPU", [
        target('100 * avg(process_cpu_usage{app=~"$app"})', "процесс", ref="A"),
        target('100 * avg(system_cpu_usage{app=~"$app"})', "машина", ref="B"),
    ], unit="percent", steps=((None, GREEN), (85, RED))), 8, 8)
    lay.add(timeseries("GC и потоки", [
        target('1000 * sum(rate(jvm_gc_pause_seconds_sum{app=~"$app"}[$__rate_interval]))', "пауза GC, мс/с", ref="A"),
        target('sum(jvm_threads_live_threads{app=~"$app"})', "живых потоков", ref="B"),
    ]), 8, 8)

    lay.row("База данных")
    lay.add(timeseries("Пул соединений", [
        target('sum(hikaricp_connections_active{app=~"$app"})', "заняты", ref="A"),
        target('sum(hikaricp_connections_idle{app=~"$app"})', "свободны", ref="B"),
        target('sum(hikaricp_connections_pending{app=~"$app"})', "ждут соединения", ref="C"),
        target('sum(hikaricp_connections_max{app=~"$app"})', "максимум", ref="D"),
    ], legend_calcs=("lastNotNull", "max")), 12, 8)
    lay.add(timeseries("Ожидание соединения", [
        target('1000 * sum(rate(hikaricp_connections_acquire_seconds_sum{app=~"$app"}[$__rate_interval]))'
               ' / clamp_min(sum(rate(hikaricp_connections_acquire_seconds_count{app=~"$app"}[$__rate_interval])), 0.0001)', "среднее"),
    ], unit="ms", desc="Растёт, если пулу не хватает соединений или база тормозит."), 12, 8)

    lay.row("Kafka")
    lay.add(timeseries("Отставание по топикам", [target('max by (topic) (kafka_consumer_fetch_manager_records_lag_max{app=~"$app", topic!=""} >= 0)', "{{topic}}")],
                       steps=((None, GREEN), (1000, RED))), 8, 8)
    lay.add(timeseries("Сообщения: получено / отправлено", [
        target(loki_count(one, '|= "Message received" | regexp "destination=(?P<destination>\\\\S+)"', by="destination"),
               "получено {{destination}}", ds=LOKI, ref="A"),
        target(loki_count(one, '|= "Message published" | regexp "destination=(?P<destination>\\\\S+)"', by="destination"),
               "отправлено {{destination}}", ds=LOKI, ref="B"),
    ], bars=True), 8, 8)
    lay.add(timeseries("Обработка сообщений", [
        target('sum(rate(spring_kafka_listener_seconds_count{app=~"$app"}[$__rate_interval]))', "обработано/с", ref="A"),
        target(loki_count(one, '|= "Message handling failed"'), "ошибок обработки", ds=LOKI, ref="B"),
    ]), 8, 8)

    lay.row("Логи")
    lay.add(timeseries("Строки логов по уровням", [target(loki_count(one, LEVEL, by="level"), "{{level}}", ds=LOKI)],
                       bars=True, stack=True), 24, 7)
    lay.add(logs("Логи сервиса", '{app=~"$app"} != " DEBUG " |= "$search"',
                 desc="Поле «Поиск» сверху фильтрует строки. Раскрой строку → traceId → «View trace in Zipkin»."), 24, 14)

    return dashboard("matreshka-service", "Матрешка — Сервис", lay,
                     [{**var_services(multi=False, include_all=False, current_all=False),
                       "current": {"text": "products-service", "value": "products-service"}},
                      var_textbox("search", "Поиск в логах")],
                     desc="Всё об одном сервисе: HTTP, JVM, база, Kafka, логи.")


# ---------------------------------------------------------------- 3. business events

EVENTS = [
    # title, selector, line filter, color
    ("Регистрации", '{app=~"auth-service|oauth-service"}', '|~ "User \\\\S+ registered|Creating new user"', GREEN),
    ("Входы", '{app="auth-service"}', '|= "logged in"', BLUE),
    ("Неудачные входы", '{app="auth-service"}', '|= "Login rejected"', ORANGE),
    ("Объявлений создано", '{app="products-service"}', '|~ "Advert \\\\S+ created"', GREEN),
    ("Объявлений удалено", '{app="products-service"}', '|~ "Advert \\\\S+ deleted"', ORANGE),
    ("Видео загружено", '{app="media-service"}', '|= "media item(s)"', BLUE),
    ("Видео готово", '{app="media-service"}', '|~ "saga completed|is READY"', GREEN),
    ("Видео с ошибкой", '{app="media-service"}', '|= "Video processing saga failed"', RED),
    ("Сообщений в чатах", '{app="chat-service"}', '|= "sent message"', BLUE),
    ("Отзывов", '{app="profile-service"}', '|= "Review for user"', BLUE),
    ("Лайков", '{app="feed-service"}', '|= "liked video"', BLUE),
    ("Уведомлений", '{app="notifications-service"}', '|= "Stored notification"', BLUE),
]


def flow_table(title, columns, expr):
    """Messages per Kafka topic over the selected period. An instant Loki query arrives as one table
    (label columns + "Value #A", one row per series); columns maps label names to column titles."""
    return {
        "type": "table", "title": title, "datasource": LOKI,
        "targets": [target(expr, ds=LOKI, instant=True)],
        "transformations": [{"id": "organize", "options": {
            "excludeByName": {"Time": True},
            "renameByName": {**columns, "Value #A": "Сообщений"}}}],
        "fieldConfig": {"defaults": {"custom": {"align": "auto"}}, "overrides": [
            {"matcher": {"id": "byName", "options": "Сообщений"}, "properties": [
                {"id": "custom.cellOptions", "value": {"type": "gauge", "mode": "gradient", "valueDisplayMode": "text"}},
                {"id": "color", "value": {"mode": "continuous-BlYlRd"}}, {"id": "min", "value": 0},
                {"id": "decimals", "value": 0}]},
        ]},
        "options": {"cellHeight": "sm", "sortBy": [{"displayName": "Сообщений", "desc": True}]},
    }


def business():
    lay = Layout()
    lay.add(text("", "### Что делают пользователи\nСчитается по строкам логов сервисов за выбранный период "
                     "(правый верхний угол). Цвет — красный, если что-то идёт не так."), 24, 2)
    for title, selector, line, color in EVENTS:
        steps = ((None, color),) if color != RED else ((None, GREEN), (1, RED))
        lay.add(stat(title, f'{loki_count(selector, line, "$__range")} or vector(0)', ds=LOKI, steps=steps,
                     color_mode="value" if color != RED else "background", graph=False), 4, 4)

    lay.row("Во времени")
    lay.add(timeseries("Пользователи", [
        target(loki_count(EVENTS[0][1], EVENTS[0][2]), "регистрации", ds=LOKI, ref="A"),
        target(loki_count(EVENTS[1][1], EVENTS[1][2]), "входы", ds=LOKI, ref="B"),
        target(loki_count(EVENTS[2][1], EVENTS[2][2]), "неудачные входы", ds=LOKI, ref="C"),
    ], bars=True), 12, 8)
    lay.add(timeseries("Объявления и видео", [
        target(loki_count(EVENTS[3][1], EVENTS[3][2]), "объявление создано", ds=LOKI, ref="A"),
        target(loki_count(EVENTS[4][1], EVENTS[4][2]), "объявление удалено", ds=LOKI, ref="B"),
        target(loki_count(EVENTS[6][1], EVENTS[6][2]), "видео готово", ds=LOKI, ref="C"),
        target(loki_count(EVENTS[7][1], EVENTS[7][2]), "видео с ошибкой", ds=LOKI, ref="D"),
    ], bars=True), 12, 8)
    lay.add(timeseries("Общение", [
        target(loki_count(EVENTS[8][1], EVENTS[8][2]), "сообщения в чатах", ds=LOKI, ref="A"),
        target(loki_count(EVENTS[9][1], EVENTS[9][2]), "отзывы", ds=LOKI, ref="B"),
        target(loki_count(EVENTS[10][1], EVENTS[10][2]), "лайки", ds=LOKI, ref="C"),
        target(loki_count(EVENTS[11][1], EVENTS[11][2]), "уведомления", ds=LOKI, ref="D"),
    ], bars=True), 24, 8)

    lay.row("Kafka: поток событий между сервисами")
    lay.add(flow_table("Опубликовано по топикам", {"destination": "Топик"}, loki_count(
        '{app=~"$app"}', '|= "Message published" | regexp "destination=(?P<destination>\\\\S+)"', "$__range", by="destination")), 12, 9)
    lay.add(flow_table("Получено сервисами", {"app": "Сервис", "destination": "Топик"}, loki_count(
        '{app=~"$app"}', '|= "Message received" | regexp "destination=(?P<destination>\\\\S+)"', "$__range", by="app, destination")), 12, 9)
    lay.add(timeseries("Ошибки обработки сообщений", [target(
        loki_count('{app=~"$app"}', '|= "Message handling failed" | regexp "destination=(?P<destination>\\\\S+)"', by="app, destination"),
        "{{app}} ← {{destination}}", ds=LOKI)], bars=True, desc="Если тут не пусто — смотри «Поиск по логам»."), 24, 7)

    return dashboard("matreshka-business", "Матрешка — Бизнес-события", lay, [var_services()], time_from="now-24h",
                     refresh="1m", desc="Регистрации, объявления, видео, чаты, уведомления и поток событий Kafka.")


# ---------------------------------------------------------------- 4. log search


def log_search():
    lay = Layout()
    lay.add(text("", "### Найти запрос\nВставь **traceId** (из Telegram-алерта, ответа сервиса или лога), "
                     "**userId** или любой текст. Поля можно комбинировать. "
                     "Раскрой строку → «View trace in Zipkin», чтобы увидеть весь путь запроса по сервисам."), 24, 3)
    # The level is matched as a parsed label, not a line filter, so Grafana does not highlight whole lines.
    query = ('{app=~"$app"} |= "$traceId" |= "$userId" |= "$search" '
             '| regexp "^\\\\S+\\\\s+(?P<level>[A-Z]+)\\\\s" | level=~"$level"')
    lay.add(timeseries("Найдено строк по сервисам", [target(f"sum by (app) (count_over_time({query} [$__auto]))", "{{app}}", ds=LOKI)],
                       bars=True, stack=True), 24, 6)
    lay.add(logs("Логи", query), 24, 22)
    level = {"type": "custom", "name": "level", "label": "Уровень", "query": "ERROR,WARN,INFO,DEBUG",
             "multi": True, "includeAll": True, "allValue": ".*",
             "current": {"text": "All", "value": "$__all"}}
    return dashboard("matreshka-logs", "Матрешка — Поиск по логам", lay,
                     [var_services(), var_textbox("traceId", "traceId"), var_textbox("userId", "userId"), level,
                      var_textbox("search", "Текст")], refresh="", time_from="now-1h",
                     desc="Поиск по traceId, userId, уровню и тексту во всех сервисах.")


# ---------------------------------------------------------------- 5. cluster


def cluster():
    lay = Layout()
    ns = 'namespace="default"'
    lay.add(stat("Подов работает", f'sum(kube_pod_status_phase{{{ns}, phase="Running"}}) or vector(0)', graph=False,
                 steps=((None, BLUE),), color_mode="value"), 6, 4)
    lay.add(stat("Подов не готово", f'sum(kube_pod_status_ready{{{ns}, condition="false"}}) or vector(0)', graph=False,
                 steps=((None, GREEN), (1, RED))), 6, 4)
    lay.add(stat("Перезапусков за час", f'sum(increase(kube_pod_container_status_restarts_total{{{ns}}}[1h])) or vector(0)',
                 decimals=0, graph=False, steps=((None, GREEN), (1, YELLOW), (5, RED))), 6, 4)
    lay.add(stat("Заполнение диска (макс.)",
                 '100 * max(1 - node_filesystem_avail_bytes{fstype!~"tmpfs|overlay|squashfs"} / node_filesystem_size_bytes{fstype!~"tmpfs|overlay|squashfs"})',
                 unit="percent", decimals=0, steps=((None, GREEN), (75, YELLOW), (85, RED))), 6, 4)

    lay.row("Деплойменты и поды")
    lay.add({
        "type": "table", "title": "Деплойменты", "datasource": PROM,
        "targets": [
            target(f'max by (deployment) (kube_deployment_spec_replicas{{{ns}}})', ref="WANT", instant=True, fmt="table"),
            target(f'max by (deployment) (kube_deployment_status_replicas_available{{{ns}}})', ref="AVAIL", instant=True, fmt="table"),
        ],
        "transformations": [{"id": "merge", "options": {}},
                            {"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {
                                "deployment": "Деплоймент", "Value #WANT": "Нужно подов", "Value #AVAIL": "Доступно"}}}],
        "fieldConfig": {"defaults": {"decimals": 0}, "overrides": [
            {"matcher": {"id": "byName", "options": "Доступно"}, "properties": [
                {"id": "custom.cellOptions", "value": {"type": "color-background"}},
                {"id": "thresholds", "value": thresholds((None, RED), (1, GREEN))}]}]},
        "options": {"cellHeight": "sm"},
    }, 8, 10)
    lay.add(timeseries("Перезапуски подов", [target(
        f'sum by (pod) (increase(kube_pod_container_status_restarts_total{{{ns}}}[$__rate_interval]))', "{{pod}}")],
        bars=True, stack=True, desc="Если растёт — смотри причину: OOMKilled или ошибка при старте."), 16, 10)

    lay.row("Ресурсы контейнеров")
    lay.add(timeseries("CPU по подам", [target(
        f'sum by (pod) (rate(container_cpu_usage_seconds_total{{{ns}, container!="", container!="POD"}}[$__rate_interval]))', "{{pod}}")],
        unit="cores"), 12, 9)
    lay.add(timeseries("Память по подам", [target(
        f'sum by (pod) (container_memory_working_set_bytes{{{ns}, container!="", container!="POD"}})', "{{pod}}")],
        unit="bytes", legend_calcs=("lastNotNull", "max")), 12, 9)

    lay.row("Ноды")
    lay.add(timeseries("CPU нод", [target('100 * (1 - avg by (instance) (rate(node_cpu_seconds_total{mode="idle"}[$__rate_interval])))', "{{instance}}")],
                       unit="percent", steps=((None, GREEN), (85, RED))), 8, 8)
    lay.add(timeseries("Память нод", [target('100 * (1 - node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes)', "{{instance}}")],
                       unit="percent", steps=((None, GREEN), (90, RED))), 8, 8)
    lay.add(timeseries("Диски", [target(
        '100 * (1 - node_filesystem_avail_bytes{fstype!~"tmpfs|overlay|squashfs"} / node_filesystem_size_bytes{fstype!~"tmpfs|overlay|squashfs"})',
        "{{instance}} {{mountpoint}}")], unit="percent", steps=((None, GREEN), (85, RED))), 8, 8)

    return dashboard("matreshka-cluster", "Матрешка — Кластер", lay, [], desc="Поды, рестарты, ресурсы контейнеров и нод.")


DASHBOARDS = [overview, service, business, log_search, cluster]


def main():
    local = ROOT / "local/monitoring/grafana/dashboards"
    local.mkdir(parents=True, exist_ok=True)
    configmaps = ["# Generated by monitoring/build_grafana_dashboards.py — edit the generator, not this file."]
    for build in DASHBOARDS:
        board = build()
        body = json.dumps(board, ensure_ascii=False, indent=2)
        (local / f"{board['uid']}.json").write_text(body + "\n", encoding="utf-8")
        configmaps.append(
            "---\napiVersion: v1\nkind: ConfigMap\nmetadata:\n"
            f"  name: grafana-dashboard-{board['uid']}\n  namespace: monitoring\n"
            "  labels:\n    grafana_dashboard: \"1\"\n"
            f"data:\n  {board['uid']}.json: |\n" + "".join("    " + line + "\n" for line in body.splitlines()))
    (ROOT / "grafana-dashboards.yaml").write_text("\n".join(configmaps), encoding="utf-8")
    print(f"wrote grafana-dashboards.yaml ({len(DASHBOARDS)} dashboards) and local/monitoring/grafana/dashboards/")


if __name__ == "__main__":
    main()
