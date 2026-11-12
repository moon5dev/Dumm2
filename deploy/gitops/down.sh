#!/usr/bin/env bash
# GitOps 실습 환경을 모두 지운다. 클러스터, 레지스트리의 이미지, 설정 저장소, 실습 DB가 함께 사라진다.
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
cluster=${DUMM2_CD_CLUSTER:-dumm2-cd}
state=${DUMM2_CD_STATE_DIR:-"$repo/.env.cd"}

if kind get clusters 2>/dev/null | grep -Fxq "$cluster"; then
  kind delete cluster --name "$cluster" --kubeconfig "$state/kubeconfig"
fi
docker rm -f dumm2-registry dumm2-git >/dev/null 2>&1 || true
docker volume rm dumm2-cd-registry dumm2-cd-git >/dev/null 2>&1 || true
# 서버 쪽 설정 저장소를 지웠으므로 작업 사본도 지운다. 다음 up.sh가 새로 만든다.
rm -rf -- "$state/deploy-repo" "$state/kubeconfig" "$state/demo-password"
printf 'GitOps 실습 환경을 지웠습니다.\n'
