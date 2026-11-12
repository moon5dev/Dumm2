#!/usr/bin/env bash
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
cluster=${DUMM2_KIND_CLUSTER:-dumm2-lab}
state=${DUMM2_KIND_STATE_DIR:-"$repo/.env.kind"}
kube=(kubectl --kubeconfig "$state/kubeconfig" --context "kind-$cluster" -n dumm2)
k() { "${kube[@]}" "$@"; }

umask 077
tmp=$(mktemp -d)
forwarders=()
db_stopped=false
cleanup() {
  if "$db_stopped"; then k scale statefulset/postgres --replicas=1 || true; fi
  if [[ -n "${forwarders[*]:-}" ]]; then
    kill "${forwarders[@]}" 2>/dev/null || true
    wait "${forwarders[@]}" 2>/dev/null || true
  fi
  rm -rf -- "$tmp"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

retry() {
  local description=$1 attempt
  shift
  for ((attempt = 0; attempt < 60; attempt++)); do
    if "$@"; then return 0; fi
    sleep 2
  done
  printf '검증 시간 초과 — %s\n' "$description" >&2
  return 1
}

forward() {
  local service=$1 remote_port=$2 log="$tmp/$1.log" attempt
  "${kube[@]}" port-forward --address 127.0.0.1 "svc/$service" ":$remote_port" > "$log" 2>&1 &
  forwarders+=("$!")
  for ((attempt = 0; attempt < 30; attempt++)); do
    forwarded_port=$(awk -F'[: ]+' '/Forwarding from 127[.]0[.]0[.]1:/ {print $4; exit}' "$log")
    if [[ -n "$forwarded_port" ]]; then return 0; fi
    sleep 1
  done
  cat "$log" >&2
  return 1
}

forward nginx 80
site="http://127.0.0.1:$forwarded_port"
forward prometheus 9090
prometheus="http://127.0.0.1:$forwarded_port"
forward grafana 3000
grafana="http://127.0.0.1:$forwarded_port"
forward tempo 3200
tempo="http://127.0.0.1:$forwarded_port"

http() { curl --silent --show-error --connect-timeout 3 --max-time 8 "$@"; }
api() { http --cookie "$tmp/cookies" --cookie-jar "$tmp/cookies" "$@"; }
csrf() { api -f "$site/api/csrf" | jq -er .token; }
prom_scrapes() {
  http -fsS -G "$prometheus/api/v1/query" --data-urlencode 'query=up{job="dumm2"} == 1' |
    jq -e '.data.result | length > 0' >/dev/null
}
has_alert() {
  http -fsS "$prometheus/api/v1/alerts" |
    jq -e 'any(.data.alerts[]; .labels.alertname == "Dumm2ScrapeDown" and .state == "firing")' >/dev/null
}
has_completion_trace() {
  http -fsS -G "$tempo/api/search" \
    --data-urlencode 'q={ resource.service.name = "dumm2" && span:name = "mes.complete.transaction" }' |
    jq -e '.traces | length > 0' >/dev/null
}

# DB와 앱이 동시에 떠도 앱은 죽지 않고 Flyway 접속 재시도로 DB를 기다려야 한다(INC-2026-003).
k get pods -l app=dumm2-app -o json |
  jq -e 'all(.items[] | select(.metadata.deletionTimestamp == null); .status.containerStatuses[0].restartCount == 0)' >/dev/null
http -f "$site/erp/orders" | grep -q 'id="root"'
[[ "$(http -o /dev/null -w '%{http_code}' "$site/actuator/prometheus")" == 404 ]]
[[ "$(http -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d '{}' "$site/api/erp/production-orders")" == 403 ]]
[[ "$(api -o /dev/null -w '%{http_code}' -H "X-CSRF-TOKEN: $(csrf)" --data-urlencode username=demo \
  --data-urlencode "password@$state/demo-password" "$site/api/login")" == 204 ]]

order="ERP-K8S-$(openssl rand -hex 8)"
payload=$(jq -nc --arg order "$order" '{orderNumber:$order,itemCode:"DM-100",quantity:100}')
token=$(csrf)
receive() {
  api -o "$tmp/receipt" -w '%{http_code}' -H "X-CSRF-TOKEN: $token" \
    -H 'Content-Type: application/json' -d "$payload" "$site/api/erp/production-orders"
}
[[ "$(receive)" == 201 ]]
id=$(jq -er '.id' "$tmp/receipt")
[[ "$(receive)" == 200 ]]
[[ "$(jq -er '.id' "$tmp/receipt")" == "$id" ]]

detail="$site/api/mes/work-orders/$id"
completion=$(jq -nc --arg id "$id" '{requestId:$id,torque:0.32}')
api -f -H "X-CSRF-TOKEN: $token" -H 'Content-Type: application/json' -d "$completion" "$detail/completion" |
  jq -e '.goodQuantity == 100 and .badQuantity == 0' >/dev/null
delivered() {
  http -f "$detail" |
    jq -e --arg order "$order" '.order.erpOrderNumber == $order and .result.goodQuantity == 100 and .erp.status == "SENT"' >/dev/null
}
retry "MES 실적의 ERP 전송" delivered
event_id=$(http -f "$detail" | jq -er '.erp.id')
retry "Prometheus 수집" prom_scrapes
http -f "$grafana/api/dashboards/uid/dumm2-board" | jq -e '.dashboard.uid == "dumm2-board"' >/dev/null
retry "Tempo 완료 트레이스" has_completion_trace
printf 'ERP 주문 중복 방지, MES 실적, ERP 전송, Prometheus·Grafana·Tempo 확인\n'

app_instance() {
  k get pods -l app=dumm2-app -o json |
    jq -er '.items | map(select(.metadata.deletionTimestamp == null)) | .[0] |
      [.metadata.uid, .status.containerStatuses[0].restartCount] | @tsv'
}
app_before=$(app_instance)
pvc_before=$(k get pvc data-postgres-0 -o jsonpath='{.metadata.uid}')
db_stopped=true
k scale statefulset/postgres --replicas=0
k wait --for=delete pod/postgres-0 --timeout=60s
app_removed() {
  k get endpointslices -l kubernetes.io/service-name=app -o json |
    jq -e 'all(.items[].endpoints[]; .conditions.ready != true)' >/dev/null
}
retry "DB 장애에서 앱의 트래픽 제외" app_removed
retry "Prometheus 경보 발화" has_alert
[[ "$(app_instance)" == "$app_before" ]]

k scale statefulset/postgres --replicas=1
db_stopped=false
k rollout status statefulset/postgres --timeout=120s
k wait --for=condition=Ready pod -l app=dumm2-app --timeout=120s
retry "DB 복구 후 기존 실적 조회" delivered
retry "Prometheus 수집 복구" prom_scrapes
[[ "$(http -f "$detail" | jq -er '.erp.id')" == "$event_id" ]]
[[ "$(app_instance)" == "$app_before" ]]
[[ "$(k get pvc data-postgres-0 -o jsonpath='{.metadata.uid}')" == "$pvc_before" ]]
printf 'DB 중단·경보·복구, 앱 재시작 없이 기존 작업실적과 PVC 유지 확인\n'
