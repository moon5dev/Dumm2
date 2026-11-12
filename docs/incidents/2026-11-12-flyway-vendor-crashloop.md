# INC-2026-003 앱이 DB보다 먼저 뜨면 Flyway 재시도 전에 죽는다

> 아차 사고 · **실제 발견**. GitOps 배포 실습을 만들다가 kind 클러스터에서 찾았고, 운영 영향이 생기기 전에 고쳤다.

## 요약

[INC-2026-002](2026-11-11-control-point-name-coupling.md)의 후속으로 Flyway 경로를 `classpath:db/vendor/{vendor}` 하나로 합쳤다. Spring Boot는 `{vendor}`를 채우려고 기동하자마자 DB에 접속한다. 그래서 DB가 아직 뜨지 않았으면 Flyway의 접속 재시도(12회)가 시작되기도 전에 앱이 죽었다. 프로필마다 경로를 직접 적도록 되돌리고, 이 실패를 재현하는 테스트를 추가했다.

## 영향

- **실제 영향:** 없음. GitOps 실습의 첫 배포에서 앱 Pod가 세 번 재시작한 뒤 정상이 됐다.
- **잠재 영향:** 노드 재시작이나 새 클러스터처럼 DB와 앱이 동시에 뜨는 모든 상황에서 앱이 `CrashLoopBackOff`에 들어간다. 재시작 간격이 10초, 20초, 40초…로 늘어나므로, DB가 늦게 뜰수록 앱은 DB보다 훨씬 늦게 준비된다. 그동안 실적 등록이 멈춘다.
- Compose는 영향이 없었다. `app`이 `postgres`의 healthy를 기다린 뒤에 시작하기 때문이다.

## 타임라인 (KST)

| 시각 | 일 |
|---|---|
| 2026-11-11 | Flyway 경로를 `{vendor}`로 합친 변경이 main에 들어감. 단위·H2·PostgreSQL 테스트와 Compose·Kubernetes CI가 모두 통과 |
| 2026-11-12 09:55 | GitOps 실습 첫 배포가 `배포 완료`로 끝났지만, 앱 Pod의 재시작 횟수가 3인 것을 발견 |
| 09:56 | 이전 컨테이너 로그에서 `Could not get Connection for extracting meta-data`를 찾음. Flyway의 재시도 로그(`Retrying in …`) 없이 바로 죽었음 |
| 09:57 | 닫힌 포트로 PostgreSQL 프로필 앱을 띄우는 테스트를 작성. 수정 전 설정에서 실패하는 것을 확인 |
| 09:58 | 기본 설정은 `db/vendor/h2`, `postgres` 프로필은 `db/vendor/postgresql`을 직접 적도록 변경. 단위·H2·PostgreSQL 테스트 통과 |
| 10:00 | kind에서 DB Pod와 앱 Pod를 동시에 지움. 새 앱 Pod가 `Retrying in 1 sec…`으로 DB를 기다렸다가 재시작 없이 준비됨 |

## 원인

- **직접 원인:** `{vendor}` 자리표시자를 채우는 코드가 DB 메타데이터를 읽으려고 접속한다. 이 접속은 Flyway가 아니라 Spring Boot가 하므로 `spring.flyway.connect-retries`가 적용되지 않는다.
- **기여 요인:** 모든 테스트와 Compose는 DB가 먼저 떠 있는 상태에서 앱을 띄운다. 기동 순서가 보장되지 않는 환경을 재현하는 테스트가 없었다.
- **기여 요인:** Kubernetes CI는 마지막 상태(`rollout status` 성공)만 확인하고 재시작 횟수는 보지 않았다. 앱이 몇 번 죽고 나서 결국 떴기 때문에 통과했다.

## 잘된 점과 아쉬운 점

- **잘된 점:** `startupProbe`가 3분을 기다려 주고 `maxUnavailable: 0`이라, 배포 중이었다면 기존 Pod가 계속 요청을 받았을 것이다.
- **잘된 점:** 수정 전에 실패하는 테스트부터 만들어, 고친 것이 정말 이 원인을 막는지 확인했다.
- **아쉬운 점:** 설정을 줄이는 리팩터링이 기동 동작을 바꿀 수 있다는 것을 리뷰에서 보지 못했다. 자리표시자 하나가 DB 접속을 일으킨다는 것은 코드만 봐서는 드러나지 않는다.

## 후속 조치

| 조치 | 상태 | 연결 |
|---|---|---|
| 프로필별 Flyway 경로, `{vendor}` 제거 | 완료 | [기본 설정](../../backend/src/main/resources/application.yaml) · [PostgreSQL 프로필](../../backend/src/main/resources/application-postgres.yaml) |
| DB 없이 기동할 때 Flyway 재시도 경로에서 실패하는지 확인하는 테스트 | 완료 | [DatabaseStartupTest](../../backend/src/test/java/dev/moon5/dumm2/DatabaseStartupTest.java) |
| Kubernetes·GitOps CI에서 첫 배포 뒤 앱 재시작 횟수가 0인지 확인 | 완료 | [Kubernetes 검증](../../deploy/k8s/smoke.sh) · [GitOps 검증](../../deploy/gitops/smoke.sh) |
| 스키마 수업에 경로를 정하는 규칙 추가 | 완료 | [스키마 수업](../lessons/09-schema-migration.md#먼저-지킬-규칙) |

## 재현

수정 후에는 테스트가 통과한다. 수정 전 동작을 보려면 `application.yaml`의 `locations`를 `classpath:db/migration,classpath:db/vendor/{vendor}`로 바꾸고 `application-postgres.yaml`의 `flyway` 설정을 지운 뒤 같은 테스트를 돌린다. 끝나면 되돌린다.

```bash
cd backend
./gradlew test --tests '*DatabaseStartupTest'
```

kind에서는 [GitOps 실습](../lessons/10-gitops-delivery.md#직접-재현하기) 환경을 띄운 뒤, DB와 앱 Pod를 동시에 지우고 앱 로그에 `Retrying in`이 나오는지, 재시작 횟수가 0인지 본다.

```bash
k() { kubectl --kubeconfig .env.cd/kubeconfig --context kind-dumm2-cd -n dumm2 "$@"; }
k delete pod/postgres-0 $(k get pods -l app=dumm2-app -o name) --wait=false
k get pods -w
```
