# 설정 저장소와 Argo CD로 배포하기 (GitOps)

> Kubernetes가 처음이면 [Kubernetes 기초](../basics/05-kubernetes.md)와 [Kubernetes 수업](08-kubernetes-delivery.md)을 먼저 본다. 모르는 말은 [용어집](../glossary.md#컨테이너와-배포)에 있다.

지금까지 Kubernetes 실습 클러스터에 배포하는 방법은 누군가의 노트북에서 [`deploy/k8s/up.sh`](../../deploy/k8s/up.sh)를 실행하는 것이었다. 스크립트가 그 노트북의 작업 트리로 이미지를 만들고, `kind load`로 노드에 밀어 넣은 뒤 `kubectl apply`를 한다. 혼자 쓰는 연습 클러스터에서는 충분하지만, 여러 사람이 같은 환경에 배포하기 시작하면 세 가지 질문에 답할 수 없다.

1. **지금 클러스터에서 도는 것이 무엇인가?** 이미지 태그에는 실행한 시각이 붙고, 커밋하지 않은 변경이 들어갔을 수도 있다.
2. **어제 상태로 어떻게 돌아가나?** `kubectl rollout undo`는 Deployment 하나를 이전 ReplicaSet으로 돌릴 뿐이다. 같이 바뀐 ConfigMap이나 다른 Deployment는 그대로다.
3. **누가 클러스터를 직접 바꿨나?** 누군가 `kubectl`로 고치면 아무 기록도 남지 않고, 다음 배포가 그 변경을 덮어쓸 때까지 아무도 모른다.

GitOps는 이 질문의 답을 Git에 둔다. 클러스터의 원하는 상태를 **설정 저장소**에 커밋하고, 클러스터 안의 **Argo CD**가 그 저장소를 계속 읽어 클러스터를 맞춘다. 배포하는 사람은 클러스터를 만지지 않고 설정 저장소에 커밋한다.

## 먼저 지킬 규칙

- 배포 중에도 실적 등록이 멈추지 않는다. 새 Pod가 준비되지 않으면 기존 Pod가 계속 요청을 받는다(`maxUnavailable: 0`).
- 클러스터의 원하는 상태는 설정 저장소의 커밋 하나로 설명된다. 배포와 롤백의 이력이 곧 그 저장소의 커밋 이력이다.
- 이미지 태그는 소스 커밋의 SHA다. 한 번 레지스트리에 올린 태그는 다른 내용으로 다시 쓰지 않는다. 커밋하지 않은 변경은 배포하지 않는다. 연습으로 올릴 때는 `--allow-dirty`를 붙이고, 태그에 `-dirty`가 남는다.
- 비밀값과 네임스페이스는 설정 저장소에 넣지 않는다. Argo CD 밖에서 만들고, Argo CD 설정(Application)을 지워도 DB 볼륨과 비밀번호는 남는다.
- 되돌리기는 설정 저장소의 `git revert`다. 클러스터를 직접 고치면 Argo CD가 Git의 상태로 다시 바꾼다.
- 롤백은 DB 스키마를 되돌리지 않는다. Flyway가 적용한 마이그레이션은 그대로 남으므로, 이전 앱 버전이 새 스키마에서도 돌아야 한다. [스키마 수업](09-schema-migration.md#먼저-답해보기) · [로드맵 R-04](../roadmap.md#운영-개선)

## 무엇을 언제 쓰나

| 선택지 | 맞는 상황 | 치르는 비용 |
|---|---|---|
| 노트북에서 `kubectl apply` (기존 `deploy/k8s/up.sh`) | 혼자 쓰는 연습 클러스터 | 이력과 감사 기록이 없다. 결과가 실행한 사람의 작업 트리에 따라 달라진다. |
| CI가 `kubectl apply` (push 방식) | 클러스터가 하나이고 배포가 드물 때. 가장 단순하다 | CI에 클러스터 쓰기 권한을 줘야 한다. CI 밖에서 바뀐 것을 알 수 없고, 롤백은 예전 파이프라인을 다시 돌리는 것이다. |
| **설정 저장소 + Argo CD (pull 방식, 선택)** | 환경이 여러 개이고, 여러 사람이 배포하며, "지금 무엇이 돌고 누가 바꿨나"에 답해야 할 때 | Argo CD 자체를 운영해야 한다. 저장소가 하나 더 생긴다. 커밋부터 반영까지 확인 주기만큼 늦다. |

Argo CD는 요청 경로에 있지 않다. Argo CD가 멈추면 새 배포와 drift 복구가 멈출 뿐, 이미 돌고 있는 MES는 그대로 실적을 받는다.

설정 저장소에는 kustomize 원본이 아니라 **렌더링한 결과**를 커밋한다. 그래서 설정 저장소의 diff가 곧 클러스터에 생길 변화다. 이미지 태그 한 줄만 바뀌는지, ConfigMap 이름(내용 해시)까지 바뀌는지가 커밋에서 보인다. 대신 파일이 크고(약 40KB) 사람이 손으로 고치기보다 스크립트가 쓴다.

### 실습용으로 단순화한 부분

| 이 실습 | 실제 회사라면 |
|---|---|
| `release.sh`가 노트북에서 이미지를 만들어 올린다 | CI가 main에 병합될 때마다 빌드·테스트 뒤 사내 레지스트리(Harbor, ECR, GHCR 등)에 올린다. 이미지 서명(cosign)과 취약점 검사를 붙인다. |
| 레지스트리와 Git 서버가 인증 없는 로컬 컨테이너다 | 사내 SSO와 저장소 권한을 쓴다. Argo CD는 읽기 전용 키로 설정 저장소를 읽는다. |
| `release.sh`가 설정 저장소 main에 바로 커밋한다 | CI 봇이 환경별 폴더(staging·prod)에 PR을 연다. 스테이징에서 검증한 같은 태그를 운영으로 올리고(promotion), 운영은 사람이 승인한다. |
| Argo CD가 30초마다 저장소를 확인한다 | Git 서버의 웹훅으로 즉시 알린다. |
| Argo CD 화면을 port-forward로 열고 TLS를 끄며 admin 계정을 쓴다 | Ingress와 TLS, SSO를 붙이고 팀별 권한(AppProject·RBAC)을 나눈다. |
| 환경이 하나(lab)다 | dev → staging → prod로 나누고, 점진 배포(Argo Rollouts의 canary)와 배포 알림을 붙인다. |
| GitHub Actions가 GHCR에 이미지를 올리지 않는다 | 실습 클러스터가 노트북 안에 있어 CI가 만든 이미지를 쓰지 않는다. 비공개 패키지는 저장 용량도 든다. [로드맵 R-08](../roadmap.md#운영-개선) |

## 코드 따라 읽기

1. **배포 요청 만들기.** [release.sh](../../deploy/gitops/release.sh)가 작업 트리가 깨끗한지 보고, 커밋 SHA 12자리를 태그로 정한다. 레지스트리에 같은 태그가 있으면 다시 만들지 않는다. 그다음 kustomize로 렌더링해 설정 저장소에 커밋·push하고, Argo CD가 그 커밋에서 `Synced`·`Healthy`가 될 때까지 기다린다. 클러스터에 직접 쓰는 명령은 상태를 새로 읽으라는 주석(annotate) 하나뿐이다.
2. **실습 환경에 맞춘 오버레이.** [lab/kustomization.yaml](../../deploy/gitops/lab/kustomization.yaml)이 [기존 매니페스트](../../deploy/k8s/kustomization.yaml)를 그대로 가져와 세 가지만 바꾼다. 이미지를 `localhost:5001/…`에서 받고, `imagePullPolicy`를 `IfNotPresent`로 바꾸고, Namespace를 결과에서 뺀다.
3. **Argo CD에 맡기는 범위.** [application.yaml](../../deploy/gitops/argocd/application.yaml)의 `source`는 "설정 저장소 main 브랜치의 `lab` 폴더", `destination`은 "같은 클러스터의 `dumm2` 네임스페이스"다. `prune`은 Git에서 사라진 리소스를 지우고, `selfHeal`은 직접 바꾼 것을 되돌린다.
4. **Argo CD 설치.** [argocd/kustomization.yaml](../../deploy/gitops/argocd/kustomization.yaml)이 공식 설치 매니페스트를 v3.5.7로 고정하고, TLS 끄기·30초 확인 주기·쓰지 않는 구성요소 끄기만 덧붙인다.
5. **환경 만들기.** [up.sh](../../deploy/gitops/up.sh)가 레지스트리와 [Git 서버](../../deploy/gitops/git-server/) 컨테이너를 kind 네트워크에 붙이고, 노드의 containerd가 `localhost:5001`을 레지스트리 컨테이너로 보내게 설정한다. 네임스페이스와 비밀값을 만든 뒤 Argo CD와 Application을 올리고 첫 배포를 한다.
6. **검증.** [smoke.sh](../../deploy/gitops/smoke.sh)가 재배포·drift·잘못된 태그·revert를 차례로 확인한다. CI의 [Kubernetes 워크플로](../../.github/workflows/kubernetes.yml) `gitops` 작업이 같은 스크립트를 돌린다.

이 실습을 만들다가 앱이 DB보다 먼저 뜨면 재시작을 반복하는 문제를 찾았다. 앱이 DB 종류를 알아내려고 기동하자마자 DB에 접속해서, Flyway의 접속 재시도가 시작되기도 전에 죽었다. [INC-2026-003](../incidents/2026-11-12-flyway-vendor-crashloop.md)에 기록했다.

## 직접 재현하기

Docker Desktop, kind, kubectl, jq가 필요하다([준비물](../basics/README.md#준비물)). 기존 Kubernetes 실습(`dumm2-lab`)과 동시에 띄우면 메모리가 모자랄 수 있으니, 그쪽은 먼저 지운다. 명령은 모두 저장소 루트에서 실행하고, 먼저 함수를 등록한다.

```bash
k() { kubectl --kubeconfig .env.cd/kubeconfig --context kind-dumm2-cd "$@"; }
```

### 1. 환경을 만들고 첫 배포하기

```bash
bash deploy/gitops/up.sh
```

처음에는 이미지를 받고 만드느라 10분쯤 걸린다. 다섯 단계(`1/5`~`5/5`)를 차례로 출력하고, 마지막에 이런 줄이 보이면 정상이다.

```text
설정 저장소에 커밋했습니다: f2a727f deploy dumm2 4c9374534651
Argo CD: 설정 커밋 f2a727f · Synced · Progressing
배포 완료: 4c9374534651 (설정 커밋 f2a727f)
```

커밋하지 않은 변경이 있으면 `커밋하지 않은 변경이 있습니다`로 멈춘다. 연습으로 그대로 올리려면 `bash deploy/gitops/up.sh --allow-dirty`로 실행한다.

`4/5 Argo CD`에서 멈추면 네트워크를 의심한다. Argo CD 설치 매니페스트는 `raw.githubusercontent.com`에서, 이미지는 `quay.io`와 Docker Hub에서 받는다. 회사 프록시가 이 주소를 막으면 `kubectl apply`가 실패하거나 Pod가 `ImagePullBackOff`에 머문다. `k -n argocd get pods`로 어느 쪽인지 본다.

무엇이 생겼는지 본다.

```bash
git -C .env.cd/deploy-repo log --oneline
curl -s http://127.0.0.1:5001/v2/dumm2-app/tags/list
k -n argocd get application dumm2
```

설정 저장소에 `deploy dumm2 <태그>` 커밋이 있고, 레지스트리에 같은 태그가 있으며, Application이 `Synced`·`Healthy`다. Argo CD 화면은 `up.sh`가 마지막에 출력한 port-forward 명령으로 연다. 사용자는 `admin`이고, 비밀번호는 같이 출력된 명령으로 읽는다. 리소스 나무에서 Deployment → ReplicaSet → Pod가 이어지는 것을 본다.

같은 커밋에서 `bash deploy/gitops/release.sh`를 한 번 더 실행하면 `이미 레지스트리에 있습니다`가 세 번, `새 커밋을 만들지 않습니다`가 한 번 나온다. 같은 커밋은 같은 태그이고, 같은 태그는 같은 상태다.

### 2. 클러스터를 직접 바꿔 보기 (drift)

```bash
k -n dumm2 scale deployment/app --replicas=2
k -n dumm2 get deployment app -w
```

몇 초 안에 `READY`가 `1/1`로 돌아온다. Git에 `replicas: 1`이 적혀 있으므로 2는 drift이고, Argo CD가 되돌렸다. `Ctrl+C`로 멈춘다.

이번에는 `erp-sender`를 0으로 줄여 본다.

```bash
k -n dumm2 scale deployment/erp-sender --replicas=0
k -n argocd get application dumm2
```

Application은 계속 `Synced`이고 `erp-sender`는 0개로 남는다. [erp.yaml](../../deploy/k8s/erp.yaml)에는 `replicas`가 없어서 Git이 이 값을 정하지 않기 때문이다. **Argo CD는 Git에 적힌 것만 지킨다.** `k -n dumm2 scale deployment/erp-sender --replicas=1`로 되돌린다.

### 3. 잘못된 태그를 배포하고 git revert로 되돌리기

ERP팀 배포 담당이 설정 저장소의 태그를 잘못 고쳤다고 하자. 앱 이미지 태그 끝에 `-typo`를 붙여 커밋한다.

```bash
sed -i.bak 's#\(image: localhost:5001/dumm2-app:[^ ]*\)$#\1-typo#' .env.cd/deploy-repo/lab/dumm2.yaml
rm .env.cd/deploy-repo/lab/dumm2.yaml.bak
git -C .env.cd/deploy-repo diff
git -C .env.cd/deploy-repo commit -qam "deploy dumm2 typo"
git -C .env.cd/deploy-repo push -q origin HEAD:main
```

`git diff`에는 이미지 한 줄만 바뀐 것이 보인다. 30초 안에 Argo CD가 커밋을 읽는다.

```bash
k -n argocd get application dumm2 -w
k -n dumm2 get pods -l app=dumm2-app
```

Application은 `Synced`(Git대로 적용했다)지만 `Progressing`(아직 잘 돌지 않는다)이다. 새 Pod는 `ErrImagePull`·`ImagePullBackOff`이고, 기존 Pod는 `1/1 Running`으로 계속 요청을 받는다. 4분(`progressDeadlineSeconds: 240`)이 지나면 `Degraded`로 바뀐다. 어느 쪽이든 MES는 응답한다.

되돌리기는 설정 저장소에서 한다.

```bash
git -C .env.cd/deploy-repo revert --no-edit HEAD
git -C .env.cd/deploy-repo push -q origin HEAD:main
k -n argocd get application dumm2 -w
```

`Synced`·`Healthy`로 돌아오고, 실패한 Pod는 정리된다. 설정 저장소의 `git log`에는 잘못된 배포와 그 되돌리기가 모두 남는다. Argo CD의 배포 이력은 `k -n argocd get application dumm2 -o json | jq -r '.status.history[] | "\(.id) \(.revision[0:7]) \(.deployedAt)"'`으로 본다.

`kubectl rollout undo deployment/app`으로 되돌리면 어떻게 될까? 잠깐 이전 이미지로 돌아가지만, Git에는 여전히 잘못된 태그가 있으므로 Argo CD가 곧 다시 잘못된 태그로 바꾼다. GitOps에서는 되돌리기도 Git으로 한다. [Kubernetes 수업의 롤백](08-kubernetes-delivery.md#3-잘못된-이미지에서-롤백하기)과 비교한다.

### 4. 정리

```bash
bash deploy/gitops/down.sh
```

클러스터, 레지스트리의 이미지, 설정 저장소, 실습 DB를 모두 지운다. 다음 `up.sh`는 처음부터 다시 만든다.

배포가 `Synced`·`Healthy`가 되지 않을 때 보는 순서는 [배포 런북](../runbooks/gitops-deploy-stuck.md)에 있다.

## 먼저 답해보기

1. `release.sh`가 레지스트리에 같은 태그가 있으면 이미지를 다시 만들지 않는다. 태그를 덮어쓰도록 바꾸면 무엇이 깨지나?
2. 잘못된 태그를 배포했을 때 Argo CD는 `Synced`인데 `Progressing`이었다. 두 상태가 각각 무엇을 말하나?
3. 당번이 새벽에 `kubectl set image`로 급하게 이전 이미지로 돌렸다. 아침에 무슨 일이 생기나?
4. Application `dumm2`를 지우면 실적 DB는 어떻게 되나?
5. 새 버전이 V8 마이그레이션으로 컬럼 이름을 바꿨고, 배포 직후 문제가 생겨 `git revert`했다. 이전 버전 앱은 정상으로 돌아오나?

### 풀이

1. 같은 태그가 다른 내용을 가리키게 된다. 노드는 `IfNotPresent`라 이미 받은 옛 이미지를 그대로 쓰고, 새 노드는 새 이미지를 받아 Pod마다 다른 코드가 돈다. 설정 저장소의 커밋으로도 무엇이 돌았는지 설명할 수 없어서, revert해도 예전 상태로 돌아간다는 보장이 사라진다.
2. Sync는 "클러스터가 Git과 같은가"이고, Health는 "맞춘 리소스가 실제로 잘 도는가"다. Deployment의 이미지 필드는 Git대로 바뀌었으니 `Synced`다. 새 Pod는 이미지를 받지 못해 준비되지 않았으니 `Progressing`이고, 기한을 넘기면 `Degraded`다.
3. `selfHeal`이 켜져 있으므로 Argo CD가 몇 초 안에 Git의 이미지로 되돌린다. 밤새 고친 것이 사라진다. 급할 때도 설정 저장소에 revert를 push한다. 정말 Argo CD를 멈춰야 하면 Application의 자동 동기화를 끄고, 그 사실을 기록에 남긴 뒤 나중에 Git을 맞춘다.
4. 남는다. 이 실습의 Application에는 삭제 finalizer(`resources-finalizer.argocd.argoproj.io`)가 없어서, `kubectl delete application`은 Argo CD 설정만 지우고 Deployment·StatefulSet·PVC는 그대로 둔다. 다만 그때부터는 아무도 Git과 맞춰 주지 않는다. `application.yaml`을 다시 적용하면 Argo CD가 기존 리소스를 그대로 이어받아 `Synced`·`Healthy`가 된다. 화면에서 하위 리소스까지 지우는(cascade) 삭제를 골라도 네임스페이스와 비밀값은 Argo CD 밖에서 만들었고 PVC는 StatefulSet이 만든 것이라 남는다. 다시 배포하면 같은 PVC를 붙여 기존 실적이 보인다.
5. 아니다. revert는 이미지와 매니페스트만 되돌리고 DB는 V8 그대로다. 이전 앱은 바뀐 컬럼 이름을 몰라 실패한다. 그래서 컬럼 이름 변경은 한 번에 하지 않는다. 새 컬럼 추가(확장) → 두 버전이 함께 쓰기 → 옛 컬럼 삭제(축소)로 나눠 배포해야, 어느 단계에서 revert해도 앱이 돈다. [로드맵 R-04](../roadmap.md#운영-개선)
