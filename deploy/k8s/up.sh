#!/usr/bin/env bash
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
cluster=${DUMM2_KIND_CLUSTER:-dumm2-lab}
state=${DUMM2_KIND_STATE_DIR:-"$repo/.env.kind"}
node_image='kindest/node:v1.35.5@sha256:ce977ae6d65918d0b58a5f8b5e940429c2ce42fa3a5619ec2bbc60b949c0ac95'

for command in docker kind kubectl openssl; do
  command -v "$command" >/dev/null || { printf '%s 명령이 필요합니다.\n' "$command" >&2; exit 1; }
done

umask 077
mkdir -p "$state"
state=$(cd "$state" && pwd)
k() { kubectl --kubeconfig "$state/kubeconfig" --context "kind-$cluster" -n dumm2 "$@"; }

if kind get clusters | grep -Fxq "$cluster"; then
  kind export kubeconfig --name "$cluster" --kubeconfig "$state/kubeconfig"
else
  kind create cluster --name "$cluster" --image "$node_image" --kubeconfig "$state/kubeconfig" --wait 120s
fi

overlay=$(mktemp -d "$repo/deploy/.env.k8s.XXXXXX")
trap 'rm -rf -- "$overlay"' EXIT
tag="lab-$(git -C "$repo" rev-parse --short HEAD)-$(date -u +%Y%m%d%H%M%S)-$$"
images=()
for target in app nginx erp-sender; do
  image="dumm2-$target:$tag"
  docker build --target "$target" -t "$image" "$repo"
  images+=("$image")
done
kind load docker-image --name "$cluster" "${images[@]}"

k apply -f "$repo/deploy/k8s/namespace.yaml"
if [[ -z "$(k get secret dumm2-credentials --ignore-not-found -o name)" ]]; then
  if [[ ! -s "$state/demo-password" ]]; then
    printf '%s' "$(openssl rand -hex 24)" > "$state/demo-password"
  fi
  printf '%s' "$(openssl rand -hex 24)" > "$overlay/db-password"
  k create secret generic dumm2-credentials \
    --from-file="DUMM2_DB_PASSWORD=$overlay/db-password" \
    --from-file="DUMM2_DEMO_PASSWORD=$state/demo-password"
  rm -- "$overlay/db-password"
fi

cat > "$overlay/kustomization.yaml" <<CONFIG
apiVersion: kustomize.config.k8s.io/v1beta1
kind: Kustomization
resources:
  - ../k8s
images:
  - name: dumm2-app
    newTag: $tag
  - name: dumm2-nginx
    newTag: $tag
  - name: dumm2-erp-sender
    newTag: $tag
CONFIG
k apply -k "$overlay"
k rollout status statefulset/postgres --timeout=180s
for service in app nginx erp-sender wiremock prometheus grafana tempo; do
  k rollout status "deployment/$service" --timeout=240s
done

printf '\n앱: kubectl --kubeconfig "%s/kubeconfig" --context kind-%s -n dumm2 port-forward svc/nginx 8080:80\n' "$state" "$cluster"
printf '데모 비밀번호 파일: %s/demo-password\n' "$state"
