# Kubernetes에서 한 건의 생산오더를 운영하기

> Kubernetes가 처음이라면 [Kubernetes 기초](../basics/05-kubernetes.md)부터 읽는다. Pod, Service, 프로브를 이 수업은 설명 없이 쓴다.

공장 교대 중에 새 버전을 올려야 한다. 작업자가 ERP에서 받은 지시를 처리하는 동안 앱 Pod는 바뀔 수 있고, DB가 잠깐 끊겨도 이미 저장한 실적은 남아야 한다. 첫 실습은 개발 PC의 kind 클러스터에서 한 건을 끝까지 따라가며 배포와 복구를 확인한다.

## 먼저 지킬 규칙

- 브라우저는 Nginx 한 곳에 접속한다. Nginx와 ERP 송신기는 내부 Service 이름으로 다음 서비스에 연결한다.
- Spring이 기동을 마치고 DB에 연결할 수 있을 때 새 연결을 받는다. DB 장애 때는 앱의 생존 확인이 계속 통과하고, 준비 확인이 실패해 Service의 새 연결 대상에서 빠진다.
- Postgres Pod를 교체해도 같은 PVC를 붙인다. 백업은 별도 DB에 복원해 확인한다.
- 데모 로그인과 DB 비밀번호는 실습 환경에서 생성해 Secret 파일로 전달한다.

## 무엇을 언제 쓰나

```text
브라우저 → port-forward → Nginx → ERP 송신기 → MES(Spring Boot) → PostgreSQL/PVC
                            └── MES 화면의 조회·실적 API ──→ MES
                                       ERP 실적 수신기(WireMock) ← Outbox 발송
                             Grafana ← Prometheus ← Spring 메트릭
                             Grafana ← Tempo      ← Spring 트레이스
```

Nginx·Spring·ERP 시뮬레이터는 Deployment가 관리한다. Service는 Pod가 바뀌어도 유지되는 주소를 제공한다. PostgreSQL은 StatefulSet의 `postgres-0`이 `data-postgres-0` PVC를 사용한다. DB 한 대의 재기동과 저장 장치 재연결을 보는 구성이라 DB가 중단된 동안에는 작업 요청도 대기해야 한다. [Deployment](https://kubernetes.io/docs/concepts/workloads/controllers/deployment/) · [StatefulSet](https://kubernetes.io/docs/concepts/workloads/controllers/statefulset/)

Compose의 Dockerfile과 Grafana·Prometheus·Tempo 설정을 재사용한다. Kustomize는 파일을 ConfigMap으로 묶고 설정 내용이 바뀌면 이름의 해시도 갱신한다. 실습 스크립트가 매번 고유 태그를 붙여 Docker 이미지를 빌드하고 kind 노드에 적재한다. 운영용 이미지 레지스트리 계정 없이 같은 배포 과정을 따라갈 수 있다. [kind 이미지 적재](https://kind.sigs.k8s.io/docs/user/quick-start/#loading-an-image-into-your-cluster) · [Kustomize](https://kubernetes.io/docs/tasks/manage-kubernetes-objects/kustomization/)

## 코드 따라 읽기

1. `up.sh`의 kubeconfig 경로와 이미지 태그를 확인한다. `kubectl kustomize deploy/k8s`에서 Service의 selector와 Deployment Pod의 labels를 맞춰 본다. [기동 스크립트](../../deploy/k8s/up.sh) · [Kustomize](../../deploy/k8s/kustomization.yaml)
2. `/livez`와 `/readyz`가 앱의 8080 포트에서 응답한다. Startup은 Flyway와 Spring의 초기화를 기다리고, readiness에만 DB 확인을 넣었다. Prometheus는 headless Service `app-metrics`의 DNS를 조회해 준비된 Pod별로 9091 포트를 수집한다. [앱 매니페스트](../../deploy/k8s/app.yaml) · [Prometheus 수집 설정](../../observability/prometheus/kubernetes.yml) · [Spring Boot 프로브](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes) · [Kubernetes Service DNS](https://kubernetes.io/docs/concepts/services-networking/dns-pod-service/)
3. `volumeClaimTemplates`가 만드는 PVC와 `/run/secrets`로 마운트되는 파일을 찾아본다. Secret의 base64 값도 읽을 권한이 있으면 복원할 수 있다. [PostgreSQL 매니페스트](../../deploy/k8s/postgres.yaml) · [Kubernetes Secret](https://kubernetes.io/docs/concepts/security/secrets-good-practices/)
4. Nginx는 실행 환경의 DNS 주소를 읽어 설정을 렌더링한다. kind에서는 `*.dumm2.svc.cluster.local` 서비스 주소로 보낸다. 같은 Nginx 이미지가 Compose에서는 `app`과 `erp-sender`를 사용한다. [Nginx 템플릿](../../nginx/default.conf.template) · [Nginx 배포](../../deploy/k8s/edge.yaml)
5. CI는 실제 kind에서 ERP 오더 재접수, 실적 전송, Grafana 대시보드, Tempo 완료 스팬, DB 장애 중 경보와 복구 후 원래 실적을 확인한다. [워크플로](../../.github/workflows/kubernetes.yml) · [스모크 테스트](../../deploy/k8s/smoke.sh)

## 직접 재현하기

### 1. 기동하고 ERP에서 한 건 보내기

Docker, kind v0.32.0 이상, Kubernetes v1.35와 호환되는 `kubectl`, Bash와 OpenSSL을 준비한다. Windows에서는 Docker Desktop의 WSL 2 통합을 켜고 WSL에서 Linux용 도구를 사용한다. 스모크 테스트를 직접 실행하려면 `curl`과 `jq`도 필요하다. [kind 설치](https://kind.sigs.k8s.io/docs/user/quick-start/#installation) · [kubectl 설치](https://kubernetes.io/docs/tasks/tools/)

저장소 루트에서 실행한다. 첫 실행은 이미지 내려받기와 빌드 때문에 시간이 걸린다. Compose가 8080을 쓰고 있으면 아래 포워딩에서 로컬 포트를 18080으로 바꾸고 브라우저 주소도 맞춘다.

```bash
bash deploy/k8s/up.sh
k() { kubectl --kubeconfig .env.kind/kubeconfig --context kind-dumm2-lab -n dumm2 "$@"; }
k get pods,services,pvc
k port-forward svc/nginx 8080:80
```

[모의 ERP](http://127.0.0.1:8080/erp/orders)에서 `demo`와 로컬 `.env.kind/demo-password` 파일의 값으로 로그인한다. DM-100 100개를 전송하고, 같은 번호로 한 번 더 보내도 MES 상세 주소가 같은지 확인한다. 상세에서 `0.320`으로 **실적 등록**을 하고 양품 100개와 **ERP 전송 완료**를 본다. 이후 실습에서 다시 열 수 있게 작업지시 상세 주소를 적는다.

다른 터미널에서도 위 `k()`를 등록한 뒤 `k port-forward svc/grafana 3000:3000`을 실행한다. Grafana에서 **mini-MES** 범위를 골라 요청량과 p95를 본다. Explore에서 **Dumm2 Tempo**를 선택하고 TraceQL `{ resource.service.name = "dumm2" && span:name = "mes.complete.transaction" }`로 방금 완료한 트레이스를 찾는다. [Dumm2 Grafana](http://127.0.0.1:3000/d/dumm2-board/dumm2) · [TraceQL 검색](https://grafana.com/docs/grafana/latest/datasources/tempo/query-editor/traceql-editor/)

### 2. DB를 중단하고 같은 실적 복구하기

별도 터미널에 Prometheus를 `k port-forward svc/prometheus 9090:9090`으로 연다. 아래 명령은 로컬 실습 클러스터에서 실행한다.

```bash
k get pods -l app=dumm2-app
k scale statefulset/postgres --replicas=0
k wait --for=delete pod/postgres-0 --timeout=60s
k get endpointslices -l kubernetes.io/service-name=app -o wide
k get pvc
```

몇 초 뒤 `kubectl`에서 앱이 `0/1 Running`이 되는지 본다. Nginx는 React 화면을 제공하고 MES API는 502나 504를 반환할 수 있다. 준비된 Pod가 DNS에서 빠지면 Prometheus의 수집 대상도 사라진다. 그 상태가 30초간 이어지면 `Dumm2ScrapeDown`이 Firing이 된다. 준비가 안 된 동안에는 그 Pod의 JVM 지표도 끊기므로 원인을 조사할 때 `k describe pod`와 `k logs deployment/app`을 함께 본다. [Prometheus 경보](http://127.0.0.1:9090/alerts) · [Kubernetes 프로브](https://kubernetes.io/docs/concepts/workloads/pods/probes/)

```bash
k scale statefulset/postgres --replicas=1
k rollout status statefulset/postgres --timeout=120s
k wait --for=condition=Ready pod -l app=dumm2-app --timeout=120s
k get pods,pvc
```

앱 Pod 이름과 재시작 횟수가 같고, 기존 상세 주소에 양품 100개와 기존 ERP 이벤트 ID가 보이면 복구된 것이다. Prometheus의 `up{job="dumm2"}` 값은 다시 1로 돌아간다. 전체 흐름을 자동으로 검증하려면 `bash deploy/k8s/smoke.sh`를 실행한다. 새 주문 한 건을 만들고 경보가 울릴 때까지 실습 DB를 중단한 뒤 다시 올린다.

ERP 실적 수신기만 멈추려면 `k scale deployment/wiremock --replicas=0`을 실행한다. 새 생산오더를 보내고 MES에서 완료한 뒤 실적은 보이는데 ERP 전송은 실패하는 상태를 확인한다. `k scale deployment/wiremock --replicas=1`로 올리고 `k rollout status deployment/wiremock --timeout=120s`가 통과하면 상세에서 **ERP 재전송**을 누른다. [Outbox와 재시도 실습](../production-lab.md#2-erp-실패와-복구)

### 3. 잘못된 이미지에서 롤백하기

Kubernetes는 새 Pod가 준비되기까지 기존 앱 Pod를 유지하도록 설정했다. 존재하지 않는 로컬 태그를 지정하면 새 Pod의 상태에 `ErrImageNeverPull`이 보인다. 기존 Pod가 살아 있는 동안 열어 둔 작업지시를 새로고침해 본다.

```bash
k set image deployment/app app=dumm2-app:lab-missing
k rollout status deployment/app --timeout=25s  # 이 실습에서는 시간 초과
k get pods -l app=dumm2-app
k rollout history deployment/app
k rollout undo deployment/app
k rollout status deployment/app --timeout=120s
```

`bash deploy/k8s/up.sh`를 다시 실행하면 새 태그로 정상 배포도 해볼 수 있다. Nginx Pod가 교체되면 포트 포워딩을 다시 열고, Spring Pod가 교체되면 데모 로그인을 다시 한다. 세션은 앱 Pod 메모리에 있으므로 실습은 앱 복제본 한 개를 기준으로 한다. 롤백은 Deployment의 Pod 설정에 적용된다. Flyway가 적용한 DB 변경을 되돌리려면 스키마 호환과 데이터 복구를 별도로 준비해야 한다. [Kubernetes 롤백](https://kubernetes.io/docs/tasks/run-application/update-deployment-rolling/)

`kubectl rollout undo`는 Deployment 하나만 되돌리고 기록을 클러스터 안에만 남긴다. 여러 사람이 배포하는 환경에서 되돌리기를 Git 커밋으로 남기는 방법은 [GitOps 수업](10-gitops-delivery.md)에서 이어서 다룬다. GitOps 환경에서는 이 명령으로 되돌려도 Argo CD가 곧 Git의 상태로 다시 바꾼다.

### 4. 실적 DB를 백업하고 별도 DB로 복원하기

같은 PVC에 재연결하는 2번과 달리, 아래 실습은 백업 파일에서 실적을 다시 읽을 수 있는지 확인한다. 백업 파일은 Git에서 제외되는 로컬 실습 폴더에 저장한다. 복원 DB 이름은 매번 새로 만든다.

```bash
backup=.env.kind/production.dump
restore_db="restore_lab_$(date +%s)"
(umask 077; k exec postgres-0 -- pg_dump -U dumm2 -Fc dumm2 > "$backup")
k exec postgres-0 -- createdb -U dumm2 "$restore_db"
k exec -i postgres-0 -- pg_restore -U dumm2 -d "$restore_db" --exit-on-error < "$backup"
k exec postgres-0 -- psql -U dumm2 -d "$restore_db" -c 'select count(*) from production_result;'
k exec postgres-0 -- dropdb -U dumm2 "$restore_db"
```

`kind delete cluster --name dumm2-lab --kubeconfig .env.kind/kubeconfig`를 실행하면 kind 노드와 실습 PVC가 함께 삭제된다. 로컬에 받은 백업 파일은 남는다. 관측 데이터는 각 Pod의 `emptyDir`에 있으므로 관측 Pod를 교체하면 다시 쌓인다.

## 먼저 답해보기

DB가 끊겼는데 앱의 `RESTARTS`는 그대로고 브라우저에서는 페이지가 열린다. Prometheus 경보는 울린다. 어느 단계에서 실패했고 어떤 데이터가 복구의 기준일까?

<details>
<summary>풀이</summary>

Nginx는 프론트 파일을 계속 준다. Spring의 liveness는 통과하지만 DB를 포함하는 readiness는 실패해서 앱 Pod가 Service의 요청 대상에서 빠진다. Prometheus 수집에 쓰는 DNS 응답에서도 해당 Pod가 빠진다. Postgres가 같은 PVC를 연결하고 앱이 다시 준비되면 원래 작업지시 ID, 실적 수량, ERP 이벤트 ID를 대조한다. 볼륨이 없어졌다면 백업을 복원해 같은 항목을 확인한다.

</details>
