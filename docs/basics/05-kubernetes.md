# Kubernetes: 원하는 상태를 선언하면 유지해 준다

> 처음 보는 사람을 위한 기초 문서다. [Docker 기초](01-docker.md)와 [Compose 기초](02-compose.md)를 먼저 읽는다. 다 읽고 나면 [deploy/k8s](../../deploy/k8s/)의 YAML이 Compose의 어느 부분에 해당하는지 짝지을 수 있다. 연습 클러스터를 띄우고, Pod 하나를 지워 Kubernetes가 되살리는 것도 볼 수 있다. 모르는 용어는 [용어집](../glossary.md)에서 찾는다.

## 왜 필요한가

Compose는 PC 한 대에서 여러 컨테이너를 띄우는 도구다. 운영 환경에서는 그 이상이 필요하다.

- 앱 컨테이너가 죽으면 누가 다시 띄우나? (Dumm2의 Compose 설정에는 자동 재시작이 없다)
- 새 버전을 올리는 동안 작업자의 요청이 끊기지 않게 하려면?
- DB가 잠깐 끊겼을 때, 요청을 처리할 수 없는 앱 쪽으로 트래픽을 보내지 않으려면?
- 서버가 여러 대라면 컨테이너를 어디에 둘까?

Kubernetes에는 "앱 Pod 1개를 항상 유지하라", "준비된 Pod에만 요청을 보내라" 같은 **원하는 상태**를 선언한다. 그러면 Kubernetes가 현재 상태를 계속 보면서 차이를 메운다. 라인 반장에게 "이 설비는 항상 한 대 가동"이라고 지시해 두면, 고장 났을 때 반장이 알아서 교체하는 것과 같다.

## Compose와 짝지어 보기

| Compose(`compose.yaml`) | Kubernetes(`deploy/k8s/`) | 달라지는 점 |
|---|---|---|
| `services.app` | `Deployment app` + `Service app` | 실행(Deployment)과 주소(Service)가 나뉜다 |
| `ports: "127.0.0.1:8080:80"` | `Service nginx` + `kubectl port-forward` | 클러스터 밖에서는 기본적으로 접속할 수 없다. 연습에서는 port-forward로 잠깐 연다 |
| `volumes: postgres-data` | `StatefulSet postgres`의 PVC `data-postgres-0` | 저장소를 Pod와 별개 리소스로 요청한다 |
| `environment:` | `ConfigMap app-settings` | 설정을 따로 두고 Pod에 주입한다 |
| `secrets:` | `Secret dumm2-credentials` | `up.sh`가 무작위 값으로 만든다 |
| `healthcheck:` | `startupProbe`·`readinessProbe`·`livenessProbe` | 확인을 세 종류로 나눈다(아래) |
| `depends_on: condition: service_healthy` | 없음 | 순서를 보장하지 않는다. 앱이 DB를 기다리며 재시도한다 |
| `compose.yaml` 한 파일 | 여러 YAML + `kustomization.yaml` | Kustomize가 파일들을 묶는다 |

## 핵심 개념

| 개념 | 한 줄 설명 | Dumm2 예 |
|---|---|---|
| 클러스터 · 노드 | 컨테이너를 실행하는 컴퓨터(노드)들의 묶음 | 연습에서는 kind가 Docker 컨테이너 하나를 노드로 쓴다 |
| 네임스페이스 | 클러스터 안의 칸막이 | `dumm2` |
| Pod | 실행의 최소 단위. 컨테이너가 들어 있다. 언제든 지워지고 새로 만들어질 수 있다 | `app-7c9…` |
| Deployment | "이 모양의 Pod를 N개 유지하라". 새 버전은 Pod를 하나씩 바꿔 끼운다 | `app`, `nginx`, `erp-sender` 등 |
| 레이블 · 셀렉터 | Pod에 붙인 이름표와, 그 이름표로 Pod를 고르는 조건 | `app: dumm2-app` |
| Service | 셀렉터에 맞는 Pod들 앞의 고정 주소. Pod가 바뀌어도 이름은 같다 | `app` → `app.dumm2.svc.cluster.local:8080` |
| StatefulSet · PVC | 이름과 저장소가 고정된 Pod. DB처럼 데이터를 가진 것에 쓴다 | `postgres-0` + `data-postgres-0` |
| 프로브 | Kubernetes가 Pod를 확인하는 방법 | `/livez`, `/readyz` |

프로브는 세 종류이며 실패했을 때 하는 일이 다르다.

| 프로브 | 질문 | 실패하면 | Dumm2 설정 |
|---|---|---|---|
| startup | 기동이 끝났나? | 끝날 때까지 다른 프로브를 미룬다. 너무 오래 걸리면 재시작 | `/livez`, 2초마다 최대 90번(3분). Flyway가 DB를 기다리는 시간을 준다 |
| readiness | 지금 요청을 받을 수 있나? | 재시작하지 않고 Service에서 **뺀다** | `/readyz`. DB 연결 확인이 들어 있다 |
| liveness | 살아 있나? | 컨테이너를 **재시작**한다 | `/livez`. DB는 보지 않는다 |

DB가 끊겼을 때 앱을 재시작해 봐야 DB는 돌아오지 않는다. 그래서 DB 확인은 readiness에만 넣었다. 앱은 살려 둔 채 트래픽에서만 빼는 것이다.

## Dumm2에서 보기

### app.yaml: Deployment와 Service

[app.yaml](../../deploy/k8s/app.yaml)의 핵심만 보면 이렇다.

```yaml
kind: Service
metadata:
  name: app
spec:
  selector:
    app: dumm2-app          # ← 이 이름표를 단 Pod에게 보낸다
  ports:
    - port: 8080
      targetPort: http
---
kind: Deployment
metadata:
  name: app
spec:
  replicas: 1
  strategy:
    rollingUpdate:
      maxSurge: 1           # 교체 중 잠깐 1개 더 띄워도 된다
      maxUnavailable: 0     # 준비된 Pod가 0개가 되는 순간은 없게 한다
  selector:
    matchLabels:
      app: dumm2-app
  template:                 # ← 이 아래가 Pod의 모양
    metadata:
      labels:
        app: dumm2-app      # ← Service와 Deployment가 이 이름표로 Pod를 찾는다
    spec:
      containers:
        - name: app
          image: dumm2-app:lab
          imagePullPolicy: Never
          envFrom:
            - configMapRef: {name: app-settings}
          volumeMounts:
            - name: credentials
              mountPath: /run/secrets
```

- `template`은 Pod 설계도다. Deployment는 이 설계도로 Pod를 `replicas`만큼 유지한다.
- Service의 `selector`, Deployment의 `selector`, Pod의 `labels`가 같은 이름표(`app: dumm2-app`)여야 서로 이어진다. 하나라도 다르면 Service가 보낼 Pod가 없다.
- `imagePullPolicy: Never`는 "인터넷에서 받지 말고 노드에 이미 있는 이미지를 써라"이다. `up.sh`가 이미지를 kind 노드에 직접 넣어 주기 때문이다.
- Secret은 Compose처럼 `/run/secrets`에 파일로 붙는다. 그래서 Spring 설정(`configtree:`)을 그대로 쓴다.

### postgres.yaml: 데이터를 가진 Pod

[postgres.yaml](../../deploy/k8s/postgres.yaml)은 Deployment가 아니라 StatefulSet이다. Pod 이름이 항상 `postgres-0`이고, `volumeClaimTemplates`로 만든 PVC `data-postgres-0`이 계속 같은 Pod에 붙는다. Pod를 지워도 PVC는 남는다. 새 `postgres-0`이 같은 PVC를 다시 붙이므로 실적이 그대로 보인다.

### kustomization.yaml: 파일들을 묶는 법

[kustomization.yaml](../../deploy/k8s/kustomization.yaml)은 어떤 YAML을 묶을지(`resources`)와 ConfigMap을 어떻게 만들지(`configMapGenerator`)를 적는다. 만들어진 ConfigMap 이름 뒤에는 내용의 해시가 붙는다(예: `app-settings-4c5fcgh565`). 설정을 바꾸면 이름이 바뀌고, 그 이름을 참조하는 Deployment도 바뀌므로 Pod가 새 설정으로 교체된다.

### up.sh: 연습 클러스터를 세우는 순서

[up.sh](../../deploy/k8s/up.sh)는 아래 순서로 움직인다.

1. kind로 `dumm2-lab` 클러스터를 만든다. 접속 정보(kubeconfig)는 저장소의 `.env.kind/`에 둔다. 내 PC의 다른 Kubernetes 설정을 건드리지 않기 위해서다.
2. Dockerfile로 이미지 세 개를 만들고, 커밋과 시각이 들어간 고유 태그를 붙여 kind 노드에 넣는다.
3. Secret이 없으면 무작위 비밀번호로 만든다.
4. 고유 태그로 이미지 이름을 덮어쓰는 임시 Kustomize 파일을 만들고 `kubectl apply -k`로 적용한다.
5. 모든 Deployment와 StatefulSet이 준비될 때까지 기다린다(`rollout status`).

## 직접 해보기

### 클러스터 없이: 무엇이 만들어질지 보기

`kubectl`만 있으면 된다. Kustomize가 묶은 결과를 출력만 하고 적용하지는 않는다.

```bash
kubectl kustomize deploy/k8s | grep '^kind:' | sort | uniq -c
```

```text
   7 kind: ConfigMap
   7 kind: Deployment
   1 kind: Namespace
   9 kind: Service
   1 kind: StatefulSet
```

전체 출력에서 `name: app-settings-`로 시작하는 줄을 찾아 해시가 붙은 이름도 확인한다. Secret은 이 목록에 없다. `up.sh`가 따로 만들기 때문이다.

### 연습 클러스터에서: Pod를 지워 보기

Docker Desktop이 실행 중이어야 한다. macOS라면 `brew install kind kubectl`로 설치한다. 다른 OS는 [kind 설치](https://kind.sigs.k8s.io/docs/user/quick-start/#installation)와 [kubectl 설치](https://kubernetes.io/docs/tasks/tools/)를 따른다. 첫 실행은 이미지 빌드 때문에 수 분 걸린다.

```bash
bash deploy/k8s/up.sh
k() { kubectl --kubeconfig .env.kind/kubeconfig --context kind-dumm2-lab -n dumm2 "$@"; }
```

`k`는 매번 긴 옵션을 쓰지 않으려고 만든 짧은 함수다. 터미널을 새로 열면 다시 등록한다.

**1. 무엇이 떠 있나 본다.**

```bash
k get pods
k get services
k get pvc
```

`app-…`, `nginx-…`, `postgres-0` 등이 `1/1 Running`이고, PVC `data-postgres-0`이 `Bound`면 정상이다. `1/1`은 "컨테이너 1개 중 1개가 준비됨"이라는 뜻이다.

**2. 화면을 연다.** 아래 명령은 터미널을 붙잡고 있는 동안만 연결을 유지한다.

```bash
k port-forward svc/nginx 8080:80
```

[127.0.0.1:8080/erp/orders](http://127.0.0.1:8080/erp/orders)에서 `demo`와 `.env.kind/demo-password` 파일의 값으로 로그인하고, 생산오더 하나를 보내 실적까지 등록한다.

**3. 앱 Pod를 지운다.** 다른 터미널에서 `k`를 다시 등록하고 실행한다.

```bash
k get pods -l app=dumm2-app -w
```

`-w`는 변화를 계속 보여 준다. 또 다른 터미널에서 Pod를 지운다.

```bash
k delete pod -l app=dumm2-app
```

첫 터미널에서 기존 Pod가 `Terminating`이 되고, 새 이름의 Pod가 `0/1 Running`을 거쳐 `1/1 Running`이 되는 것을 본다. 아무도 다시 띄우라고 하지 않았는데 Deployment가 원하는 상태(1개)를 맞췄다.

**4. 결과를 확인한다.** port-forward는 nginx Pod에 붙어 있으므로 그대로다. 새 앱 Pod가 `1/1`이 되기 전에 새로고침하면 API가 502·504를 낸다. 복제본이 하나뿐이기 때문이다. `1/1`이 된 뒤 새로고침하면 **로그인이 풀려 있다.** 세션이 지운 Pod의 메모리에 있었기 때문이다. 반면 아까 등록한 실적은 DB에 있으므로 그대로다.

**5. 들여다보는 명령.**

```bash
k describe pod -l app=dumm2-app      # 이벤트: 이미지, 프로브 실패, 재시작 이유
k logs deployment/app --tail=20       # 앱 로그
k rollout history deployment/app      # 배포 이력
```

다음은 [Kubernetes 수업](../lessons/08-kubernetes-delivery.md)에서 DB 중단, 잘못된 이미지 롤백, 백업 복원을 이어서 한다. 배포를 Git 커밋으로 하는 방식(GitOps)은 그다음 [GitOps 수업](../lessons/10-gitops-delivery.md)에서 다룬다. 연습을 마치면 아래 명령으로 클러스터를 지운다. 클러스터 안의 데이터도 함께 사라진다.

```bash
kind delete cluster --name dumm2-lab --kubeconfig .env.kind/kubeconfig
```

## 자주 막히는 곳

| 보이는 상태 | 뜻 | 볼 곳 |
|---|---|---|
| `Pending` | 노드에 자리가 없거나 PVC를 못 붙였다 | `k describe pod …`의 Events |
| `ErrImageNeverPull` | 노드에 그 이미지가 없다. 태그를 잘못 썼거나 kind에 넣지 않았다 | `k describe pod …`, `up.sh` 다시 실행 |
| `CrashLoopBackOff` | 컨테이너가 시작하자마자 죽기를 반복한다 | `k logs <pod> --previous`로 직전 실행의 로그 |
| `0/1 Running` | 살아 있지만 준비가 안 됐다. Dumm2에서는 DB가 끊겼을 때가 많다 | `k get pods postgres-0`, [수집 중단 런북](../runbooks/dumm2-scrape-down.md) |
| Service로 접속이 안 된다 | 셀렉터와 Pod 레이블이 다르거나, 준비된 Pod가 없다 | `k get endpointslices -l kubernetes.io/service-name=app` |
| `kubectl`이 엉뚱한 클러스터에 붙는다 | 기본 kubeconfig를 쓰고 있다 | 항상 `k` 함수로 `.env.kind/kubeconfig`를 지정한다 |

## 확인 질문

**1.** DB가 끊겼을 때 앱 Pod는 재시작되지 않고 `0/1 Running`으로 남는다. 왜 이렇게 설계했을까?

<details>
<summary>풀이</summary>

DB 확인은 readiness에만 들어 있고 liveness에는 없다. 앱을 재시작해도 DB 문제는 풀리지 않고, 재시작하는 동안 기동 시간만 낭비한다. 그래서 앱은 살려 두고 Service에서만 빼서 실패할 요청이 들어오지 않게 한다. DB가 돌아오면 readiness가 통과해 바로 트래픽을 다시 받는다.

</details>

**2.** Compose에는 "DB가 healthy가 된 뒤 앱 시작"이라는 설정이 있다. Kubernetes 설정에는 그런 순서가 없다. 앱이 DB보다 먼저 뜨면 어떻게 될까?

<details>
<summary>풀이</summary>

앱은 DB 연결을 재시도하며 기다린다. ConfigMap의 `SPRING_FLYWAY_CONNECTRETRIES=12`와 `SPRING_FLYWAY_CONNECTRETRIESINTERVAL=5s`가 Flyway를 최대 1분 동안 재시도하게 한다. startup 프로브는 최대 3분을 기다려 준다. 그 사이 DB가 뜨면 정상 기동한다. Kubernetes에서는 순서를 강제하기보다 각자 기다리고 재시도하게 만드는 것이 기본이다.

</details>

**3.** `maxUnavailable: 0`과 `maxSurge: 1`을 바꿔 `maxUnavailable: 1`, `maxSurge: 0`으로 하면 새 버전 배포 중에 무슨 일이 생길까?

<details>
<summary>풀이</summary>

복제본이 1개뿐이므로 기존 Pod를 먼저 내리고 새 Pod를 띄운다. 새 Pod가 준비될 때까지 준비된 Pod가 0개가 되어, 그동안 API가 502·504를 반환한다. 지금 설정은 새 Pod가 준비된 뒤에 기존 Pod를 내리므로 끊기지 않는다. 대신 교체 중에는 Pod 2개분의 자원이 잠깐 필요하다.

</details>

이전: [웹 보안 기초](04-web-security.md)
