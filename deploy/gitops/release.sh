#!/usr/bin/env bash
# 현재 커밋을 배포한다. 실제 회사에서 CI가 하는 두 단계를 차례로 한다.
#   1. 발행: 커밋 SHA를 태그로 이미지를 만들어 레지스트리에 올린다.
#   2. 배포 요청: 그 태그로 렌더링한 매니페스트를 설정 저장소에 커밋한다.
# 클러스터를 직접 바꾸지 않는다. 바꾸는 것은 설정 저장소를 보고 있는 Argo CD다.
#
# 사용법: deploy/gitops/release.sh [--allow-dirty] [--no-wait]
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
cluster=${DUMM2_CD_CLUSTER:-dumm2-cd}
state=${DUMM2_CD_STATE_DIR:-"$repo/.env.cd"}
registry_url=http://127.0.0.1:5001
allow_dirty=false
wait=true
for argument in "$@"; do
  case $argument in
    --allow-dirty) allow_dirty=true ;;
    --no-wait) wait=false ;;
    *) printf '사용법: %s [--allow-dirty] [--no-wait]\n' "$0" >&2; exit 2 ;;
  esac
done

deploy_repo="$state/deploy-repo"
[[ -d "$deploy_repo/.git" ]] || { printf '설정 저장소 작업 사본이 없습니다. 먼저 deploy/gitops/up.sh를 실행합니다.\n' >&2; exit 1; }
kube=(kubectl --kubeconfig "$state/kubeconfig" --context "kind-$cluster")

commit=$(git -C "$repo" rev-parse HEAD)
tag=$(git -C "$repo" rev-parse --short=12 HEAD)
if [[ -n "$(git -C "$repo" status --porcelain)" ]]; then
  if ! "$allow_dirty"; then
    printf '커밋하지 않은 변경이 있습니다. 클러스터에서 도는 이미지는 커밋 하나로 설명돼야 하므로 먼저 커밋합니다.\n' >&2
    printf '연습으로 그대로 올리려면 --allow-dirty를 붙입니다. 태그에 -dirty와 시각이 붙습니다.\n' >&2
    exit 1
  fi
  tag="$tag-dirty-$(date -u +%Y%m%d%H%M%S)"
fi

# 1. 발행. 레지스트리에 같은 태그가 있으면 다시 만들지 않는다. 태그는 한 번 쓰면 바꾸지 않는다.
in_registry() {
  curl -fsS -o /dev/null \
    -H 'Accept: application/vnd.oci.image.index.v1+json, application/vnd.oci.image.manifest.v1+json, application/vnd.docker.distribution.manifest.list.v2+json, application/vnd.docker.distribution.manifest.v2+json' \
    "$registry_url/v2/$1/manifests/$2" 2>/dev/null
}
for target in app nginx erp-sender; do
  image="dumm2-$target"
  if in_registry "$image" "$tag"; then
    printf '%s:%s는 이미 레지스트리에 있습니다. 다시 만들지 않습니다.\n' "$image" "$tag"
    continue
  fi
  printf '%s:%s 이미지를 만드는 중...\n' "$image" "$tag"
  docker build -q --target "$target" --label "org.opencontainers.image.revision=$commit" \
    -t "localhost:5001/$image:$tag" "$repo" >/dev/null
  docker push -q "localhost:5001/$image:$tag" >/dev/null
  printf '%s:%s를 레지스트리에 올렸습니다.\n' "$image" "$tag"
done

# 2. 배포 요청. 렌더링한 결과 그대로를 커밋하므로, 설정 저장소의 diff가 곧 클러스터에 생길 변화다.
overlay=$(mktemp -d "$repo/deploy/.env.gitops.XXXXXX")
trap 'rm -rf -- "$overlay"' EXIT
cat > "$overlay/kustomization.yaml" <<CONFIG
apiVersion: kustomize.config.k8s.io/v1beta1
kind: Kustomization
resources:
  - ../gitops/lab
images:
  - name: localhost:5001/dumm2-app
    newTag: $tag
  - name: localhost:5001/dumm2-nginx
    newTag: $tag
  - name: localhost:5001/dumm2-erp-sender
    newTag: $tag
CONFIG

if git -C "$deploy_repo" ls-remote --exit-code origin main >/dev/null 2>&1; then
  git -C "$deploy_repo" pull -q --ff-only origin main
fi
mkdir -p "$deploy_repo/lab"
kubectl kustomize "$overlay" > "$deploy_repo/lab/dumm2.yaml"
git -C "$deploy_repo" add lab/dumm2.yaml
if git -C "$deploy_repo" diff --cached --quiet; then
  printf '설정 저장소가 이미 %s 상태입니다. 새 커밋을 만들지 않습니다.\n' "$tag"
else
  git -C "$deploy_repo" commit -q -m "deploy dumm2 $tag" -m "source commit: $commit"
  git -C "$deploy_repo" push -q origin HEAD:main
  printf '설정 저장소에 커밋했습니다: %s\n' "$(git -C "$deploy_repo" log -1 --format='%h %s')"
fi
revision=$(git -C "$deploy_repo" rev-parse HEAD)

"$wait" || exit 0

# 3. Argo CD가 그 커밋으로 클러스터를 맞출 때까지 기다린다. 기다리기만 하고 직접 바꾸지 않는다.
"${kube[@]}" -n argocd annotate application dumm2 argocd.argoproj.io/refresh=normal --overwrite >/dev/null
last=''
for ((attempt = 0; attempt < 300; attempt++)); do
  status=$("${kube[@]}" -n argocd get application dumm2 -o json |
    jq -r '[.status.sync.revision // "-", .status.sync.status // "-", .status.health.status // "-"] | @tsv')
  IFS=$'\t' read -r synced sync health <<< "$status"
  if [[ "$synced" == "$revision" && "$sync" == Synced && "$health" == Healthy ]]; then
    printf '배포 완료: %s (설정 커밋 %s)\n' "$tag" "${revision:0:7}"
    exit 0
  fi
  now="${synced:0:7} $sync $health"
  if [[ "$now" != "$last" ]]; then
    printf 'Argo CD: 설정 커밋 %s · %s · %s\n' "${synced:0:7}" "$sync" "$health"
    last=$now
  fi
  sleep 2
done
printf '10분 안에 Synced·Healthy가 되지 않았습니다. 런북: docs/runbooks/gitops-deploy-stuck.md\n' >&2
exit 1
