#!/usr/bin/env bash
# GitOps 배포 실습을 검증한다. up.sh가 끝난 뒤 실행한다.
#   1. 클러스터의 이미지가 설정 저장소의 태그와 같다.
#   2. 같은 커밋을 다시 배포하면 이미지도 설정 커밋도 새로 생기지 않는다(작업 트리가 깨끗할 때).
#   3. kubectl로 직접 바꾼 것(drift)을 Argo CD가 되돌린다.
#   4. 없는 이미지 태그를 배포해도 기존 Pod가 계속 응답하고, git revert로 되돌아온다.
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
cluster=${DUMM2_CD_CLUSTER:-dumm2-cd}
state=${DUMM2_CD_STATE_DIR:-"$repo/.env.cd"}
deploy_repo="$state/deploy-repo"
kube=(kubectl --kubeconfig "$state/kubeconfig" --context "kind-$cluster")
k() { "${kube[@]}" -n dumm2 "$@"; }

umask 077
tmp=$(mktemp -d)
forwarder=''
cleanup() {
  if [[ -n "$forwarder" ]]; then kill "$forwarder" 2>/dev/null || true; wait "$forwarder" 2>/dev/null || true; fi
  rm -rf -- "$tmp"
}
trap cleanup EXIT

retry() {
  local description=$1 attempt
  shift
  for ((attempt = 0; attempt < 90; attempt++)); do
    if "$@"; then return 0; fi
    sleep 2
  done
  printf '검증 시간 초과 — %s\n' "$description" >&2
  "${kube[@]}" -n argocd get application dumm2 -o json |
    jq '{sync: .status.sync, health: .status.health, conditions: .status.conditions}' >&2 || true
  return 1
}

application() {
  "${kube[@]}" -n argocd get application dumm2 -o json |
    jq -r '[.status.sync.revision // "-", .status.sync.status // "-", .status.health.status // "-"] | @tsv'
}
refresh() { "${kube[@]}" -n argocd annotate application dumm2 argocd.argoproj.io/refresh=normal --overwrite >/dev/null; }
synced_at() {
  local revision sync health
  IFS=$'\t' read -r revision sync health <<< "$(application)"
  [[ "$revision" == "$1" && "$sync" == Synced && ( -z "${2:-}" || "$health" == "$2" ) ]]
}
deployed_image() { k get deployment app -o jsonpath='{.spec.template.spec.containers[0].image}'; }
desired_image() { awk '$1 == "image:" && $2 ~ /^localhost:5001\/dumm2-app:/ {print $2; exit}' "$deploy_repo/lab/dumm2.yaml"; }

"${kube[@]}" -n dumm2 port-forward --address 127.0.0.1 svc/nginx :80 > "$tmp/forward.log" 2>&1 &
forwarder=$!
for ((attempt = 0; attempt < 30; attempt++)); do
  port=$(awk -F'[: ]+' '/Forwarding from 127[.]0[.]0[.]1:/ {print $4; exit}' "$tmp/forward.log")
  [[ -n "$port" ]] && break
  sleep 1
done
[[ -n "${port:-}" ]] || { cat "$tmp/forward.log" >&2; exit 1; }
api_ok() { curl -fsS -o /dev/null --max-time 5 "http://127.0.0.1:$port/api/mes/control-plans"; }

good_revision=$(git -C "$deploy_repo" rev-parse HEAD)
good_image=$(desired_image)
retry "첫 배포가 Synced·Healthy" synced_at "$good_revision" Healthy
[[ "$(deployed_image)" == "$good_image" ]]
retry "화면 API 응답" api_ok
# Argo CD는 DB와 앱을 동시에 띄운다. 앱은 죽지 않고 Flyway 접속 재시도로 DB를 기다려야 한다(INC-2026-003).
k get pods -l app=dumm2-app -o json |
  jq -e 'all(.items[] | select(.metadata.deletionTimestamp == null); .status.containerStatuses[0].restartCount == 0)' >/dev/null
printf '설정 저장소의 이미지 %s가 재시작 없이 클러스터에서 돌고 있다\n' "${good_image##*/}"

if [[ -z "$(git -C "$repo" status --porcelain)" ]]; then
  output=$("$repo/deploy/gitops/release.sh" --no-wait)
  [[ "$(grep -c '이미 레지스트리에 있습니다' <<< "$output")" == 3 ]]
  grep -q '새 커밋을 만들지 않습니다' <<< "$output"
  [[ "$(git -C "$deploy_repo" rev-parse HEAD)" == "$good_revision" ]]
  printf '같은 커밋을 다시 배포하면 이미지와 설정 커밋이 그대로다\n'
else
  printf '작업 트리에 변경이 있어 재배포 확인은 건너뛴다\n'
fi

# app 매니페스트에는 replicas: 1이 적혀 있다. Git에 적힌 값을 kubectl로 바꾸면 drift다.
# (erp-sender처럼 replicas를 적지 않은 Deployment는 Git이 그 값을 정하지 않으므로 되돌리지 않는다.)
k scale deployment/app --replicas=2 >/dev/null
restored() { [[ "$(k get deployment app -o jsonpath='{.spec.replicas}')" == 1 ]]; }
retry "kubectl로 바꾼 replicas를 Argo CD가 되돌림" restored
k rollout status deployment/app --timeout=120s >/dev/null
api_ok
printf 'kubectl scale로 만든 drift를 Argo CD가 되돌렸다\n'

bad_image="${good_image}-missing"
sed -i.bak "s#image: ${good_image}\$#image: ${bad_image}#" "$deploy_repo/lab/dumm2.yaml"
rm -f -- "$deploy_repo/lab/dumm2.yaml.bak"
git -C "$deploy_repo" commit -q -am "deploy dumm2 ${bad_image##*:}"
git -C "$deploy_repo" push -q origin HEAD:main
bad_revision=$(git -C "$deploy_repo" rev-parse HEAD)
refresh
retry "잘못된 태그가 적용됨" synced_at "$bad_revision"
pull_failing() {
  k get pods -l app=dumm2-app -o json |
    jq -e 'any(.items[].status.containerStatuses[]?; .state.waiting.reason == "ErrImagePull" or .state.waiting.reason == "ImagePullBackOff")' >/dev/null
}
retry "새 Pod가 이미지를 받지 못함" pull_failing
for ((check = 0; check < 5; check++)); do api_ok; sleep 1; done
[[ "$(k get pods -l app=dumm2-app -o json | jq '[.items[] | select(.status.containerStatuses[0].ready == true)] | length')" == 1 ]]
[[ "$(application | cut -f3)" != Healthy ]]
printf '없는 태그를 배포해도 기존 Pod가 계속 응답했다 (Argo CD 상태: %s)\n' "$(application | cut -f3)"

git -C "$deploy_repo" revert --no-edit HEAD >/dev/null
git -C "$deploy_repo" push -q origin HEAD:main
revert_revision=$(git -C "$deploy_repo" rev-parse HEAD)
refresh
retry "git revert 뒤 Synced·Healthy" synced_at "$revert_revision" Healthy
[[ "$(deployed_image)" == "$good_image" ]]
no_failing_pods() { ! pull_failing; }
retry "실패한 Pod 정리" no_failing_pods
api_ok
[[ "$("${kube[@]}" -n argocd get application dumm2 -o json | jq '.status.history | length')" -ge 3 ]]
printf 'git revert로 이전 이미지에 돌아왔고, Argo CD 배포 이력에 남았다\n'
