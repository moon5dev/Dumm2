#!/usr/bin/env bash
# GitOps 배포 실습 환경을 만든다.
#   레지스트리(dumm2-registry) · 설정 저장소 서버(dumm2-git) · kind 클러스터 · Argo CD
# 그리고 현재 커밋을 처음으로 배포한다. 다시 실행해도 이미 있는 것은 그대로 둔다.
set -euo pipefail

repo=$(cd "$(dirname "$0")/../.." && pwd)
cluster=${DUMM2_CD_CLUSTER:-dumm2-cd}
state=${DUMM2_CD_STATE_DIR:-"$repo/.env.cd"}
node_image='kindest/node:v1.35.5@sha256:ce977ae6d65918d0b58a5f8b5e940429c2ce42fa3a5619ec2bbc60b949c0ac95'
registry=dumm2-registry
git_server=dumm2-git

for command in docker kind kubectl openssl git curl jq; do
  command -v "$command" >/dev/null || { printf '%s 명령이 필요합니다.\n' "$command" >&2; exit 1; }
done

umask 077
mkdir -p "$state"
state=$(cd "$state" && pwd)
kube=(kubectl --kubeconfig "$state/kubeconfig" --context "kind-$cluster")
k() { "${kube[@]}" "$@"; }

# 컨테이너가 없으면 만들고, 멈춰 있으면 다시 켠다. 데이터는 이름 있는 볼륨에 둔다.
ensure_container() {
  local name=$1
  shift
  if docker container inspect "$name" >/dev/null 2>&1; then
    if [[ "$(docker container inspect -f '{{.State.Running}}' "$name")" != true ]]; then
      docker start "$name" >/dev/null
    fi
  else
    docker run -d --restart=unless-stopped --name "$name" "$@" >/dev/null
  fi
}

printf '1/5 레지스트리와 설정 저장소 서버\n'
ensure_container "$registry" -p 127.0.0.1:5001:5000 -v dumm2-cd-registry:/var/lib/registry registry:3.0.0
docker build -q -t dumm2-git-server:lab "$repo/deploy/gitops/git-server" >/dev/null
ensure_container "$git_server" -p 127.0.0.1:5002:80 -v dumm2-cd-git:/srv/git dumm2-git-server:lab

printf '2/5 kind 클러스터 %s\n' "$cluster"
if kind get clusters | grep -Fxq "$cluster"; then
  kind export kubeconfig --name "$cluster" --kubeconfig "$state/kubeconfig"
else
  kind create cluster --name "$cluster" --image "$node_image" --kubeconfig "$state/kubeconfig" --wait 120s
fi
# 두 컨테이너를 kind 네트워크에 붙인다. 노드와 Pod가 이름(dumm2-registry, dumm2-git)으로 찾을 수 있다.
for name in "$registry" "$git_server"; do
  if [[ "$(docker container inspect -f '{{json .NetworkSettings.Networks.kind}}' "$name")" == null ]]; then
    docker network connect kind "$name"
  fi
done
# 노드의 containerd가 localhost:5001 이미지를 dumm2-registry 컨테이너에서 받게 한다.
for node in $(kind get nodes --name "$cluster"); do
  docker exec "$node" mkdir -p /etc/containerd/certs.d/localhost:5001
  printf '[host."http://%s:5000"]\n' "$registry" |
    docker exec -i "$node" cp /dev/stdin /etc/containerd/certs.d/localhost:5001/hosts.toml
done

printf '3/5 네임스페이스와 비밀값 (Argo CD 밖에서 관리)\n'
k create namespace dumm2 --dry-run=client -o yaml | k apply -f - >/dev/null
if [[ -z "$(k -n dumm2 get secret dumm2-credentials --ignore-not-found -o name)" ]]; then
  if [[ ! -s "$state/demo-password" ]]; then
    printf '%s' "$(openssl rand -hex 24)" > "$state/demo-password"
  fi
  db_password=$(mktemp "$state/db-password.XXXXXX")
  printf '%s' "$(openssl rand -hex 24)" > "$db_password"
  k -n dumm2 create secret generic dumm2-credentials \
    --from-file="DUMM2_DB_PASSWORD=$db_password" \
    --from-file="DUMM2_DEMO_PASSWORD=$state/demo-password" >/dev/null
  rm -- "$db_password"
fi

printf '4/5 Argo CD\n'
k apply --server-side --force-conflicts -k "$repo/deploy/gitops/argocd" >/dev/null
k -n argocd rollout status statefulset/argocd-application-controller --timeout=300s
for deployment in argocd-redis argocd-repo-server argocd-server; do
  k -n argocd rollout status "deployment/$deployment" --timeout=300s
done
k apply -f "$repo/deploy/gitops/argocd/application.yaml" >/dev/null

# 설정 저장소의 작업 사본. release.sh와 사람이 여기서 커밋하고 push한다.
deploy_repo="$state/deploy-repo"
if [[ ! -d "$deploy_repo/.git" ]]; then
  git init -q -b main "$deploy_repo"
  git -C "$deploy_repo" remote add origin http://127.0.0.1:5002/dumm2-deploy.git
fi
git -C "$deploy_repo" config user.name 'Dumm2 release'
git -C "$deploy_repo" config user.email 'release@dumm2.invalid'

printf '5/5 첫 배포\n'
DUMM2_CD_CLUSTER="$cluster" DUMM2_CD_STATE_DIR="$state" "$repo/deploy/gitops/release.sh" "$@"

cat <<GUIDE

Argo CD 화면: kubectl --kubeconfig "$state/kubeconfig" --context kind-$cluster -n argocd port-forward svc/argocd-server 8081:80
              → http://127.0.0.1:8081 , 사용자 admin
admin 비밀번호: kubectl --kubeconfig "$state/kubeconfig" --context kind-$cluster -n argocd get secret argocd-initial-admin-secret -o jsonpath='{.data.password}' | base64 -d; echo
앱:           kubectl --kubeconfig "$state/kubeconfig" --context kind-$cluster -n dumm2 port-forward svc/nginx 8080:80
데모 비밀번호 파일: $state/demo-password
설정 저장소 작업 사본: $deploy_repo
GUIDE
