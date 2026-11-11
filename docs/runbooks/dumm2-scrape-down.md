# MES 메트릭 수집 중단 (`Dumm2ScrapeDown`)

## 증상

Prometheus가 30초 넘게 MES(`job="dumm2"`)의 메트릭을 하나도 읽지 못했다. Grafana의 **메트릭 수집** 패널이 0이고 다른 그래프가 끊긴다.

## 영향

경보 자체는 "관측이 끊겼다"는 뜻이다. 그러나 대부분은 MES가 요청을 못 받는 상태와 겹친다.

- **Compose**는 `app:9091`을 고정 대상으로 수집한다. 이 경보가 울리면 앱 프로세스가 멈췄거나 재시작 중일 가능성이 크다.
- **Kubernetes**는 준비(readiness)된 Pod만 DNS로 찾아 수집한다. 앱은 살아 있어도 DB가 끊겨 준비 상태가 실패하면 수집 대상에서 빠지고 이 경보가 울린다.

어느 쪽이든 실적 등록이 멈췄을 수 있다. 이미 저장된 실적과 ERP 발송 대기 건은 DB에 남는다.

## 먼저 확인 (5분)

1. 화면에서 아무 작업지시 상세를 연다. 열리면 관측 경로 문제이고, 502·504면 앱이나 DB 문제다.
2. 앱과 DB 상태를 본다.

   ```bash
   docker compose ps -a app postgres
   ```

   ```bash
   k get pods -l app=dumm2-app
   k get pods postgres-0
   k get endpointslices -l kubernetes.io/service-name=app -o wide
   ```

3. 최근 배포가 있었는지 본다. Kubernetes라면 `k rollout history deployment/app`, Compose라면 실행 중인 이미지 태그(`docker compose images app`)를 확인한다.

## 원인별 조치

| 확인 결과 | 조치 |
|---|---|
| Compose의 `app`이 `exited`다 | `docker compose logs --tail=100 app`에서 마지막 오류를 본다. DB 비밀번호·연결 오류면 [로컬 비밀번호 교체](../production-lab.md#로컬-비밀번호-교체)를 확인하고, 아니면 `docker compose up -d app`으로 다시 띄운다. |
| Kubernetes의 앱이 `0/1 Running`이고 `postgres-0`이 없거나 준비되지 않았다 | DB 문제다. `k describe pod postgres-0`과 `k get pvc`를 보고 `k scale statefulset/postgres --replicas=1`로 되돌린다. 같은 PVC가 붙으면 기존 실적이 그대로 보인다. [DB 중단 실습](../lessons/08-kubernetes-delivery.md#2-db를-중단하고-같은-실적-복구하기) |
| 새 앱 Pod가 `ErrImageNeverPull`·`CrashLoopBackOff`다 | 배포 문제다. 기존 Pod가 살아 있으면 서두르지 말고 `k rollout undo deployment/app`으로 되돌린다. [롤백 실습](../lessons/08-kubernetes-delivery.md#3-잘못된-이미지에서-롤백하기) |
| 앱과 DB는 정상이고 화면도 열린다 | Prometheus 쪽 문제다. [수집 대상](http://127.0.0.1:9090/targets)의 오류 메시지를 보고, 설정을 바꿨다면 [Compose 설정](../../observability/prometheus/prometheus.yml)·[Kubernetes 설정](../../observability/prometheus/kubernetes.yml)을 비교한다. |

## 복구 확인

- Prometheus에서 `up{job="dumm2"}`가 1이고 경보가 해제됐다.
- 장애 전에 열어 둔 작업지시 상세에서 같은 양품·불량 수량과 ERP 이벤트 ID가 보인다.
- 장애 중 완료하려던 작업이 있었다면 작업자에게 다시 등록하게 한다. 응답을 못 받은 요청을 다시 보내도 같은 실적이 반환된다. [중복 완료 처리](../lessons/01-completion-and-outbox.md)

## 기록

중단 시간, 실적 등록이 막힌 시간, 원인과 조치를 [장애 기록](../incidents/README.md)에 남긴다. 연습은 `docker compose stop app` 또는 [Kubernetes DB 중단 실습](../lessons/08-kubernetes-delivery.md#2-db를-중단하고-같은-실적-복구하기)으로 한다.
