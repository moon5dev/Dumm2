# 런북

경보가 울리거나 현업 문의가 들어왔을 때 당번이 순서대로 따라가는 문서다. 원인을 다 이해하지 못했어도 첫 5분 안에 영향을 확인하고 실적을 지키는 조치를 할 수 있게 쓴다. 왜 그렇게 설계했는지는 각 런북이 연결한 수업 문서에서 읽는다.

| 런북 | 언제 여나 | 심각도 |
|---|---|---|
| [MES 메트릭 수집 중단](dumm2-scrape-down.md) | `Dumm2ScrapeDown` 경보 | critical |
| [MES 5xx 증가](dumm2-high-5xx.md) | `Dumm2HighServerErrorRate` 경보, 화면의 "요청에 실패했습니다" 문의 | warning |
| [ERP 실적 전송 실패](erp-delivery-failed.md) | 작업지시 상세의 **ERP 실패**, 일일 실적표의 ERP 미전송 증가, ERP팀 문의. 경보는 아직 없다 | 문의 기반 |
| [GitOps 배포가 Synced·Healthy가 되지 않음](gitops-deploy-stuck.md) | `release.sh`가 시간 초과로 끝남, Argo CD의 `Progressing`·`Degraded`·`OutOfSync`. 경보는 아직 없다 | 배포한 사람이 확인 |

## 공통 준비

명령은 저장소 루트에서 실행한다. `docker compose` 명령이 낯설면 [Compose 기초](../basics/02-compose.md)를, `kubectl`과 Pod·Service가 낯설면 [Kubernetes 기초](../basics/05-kubernetes.md)를 먼저 본다. 용어는 [용어집](../glossary.md)에 있다.

Kubernetes 실습 환경에서는 먼저 아래 함수를 등록한다. `k get pods`처럼 짧게 쓰면 연습 클러스터의 `dumm2` 네임스페이스로 명령이 간다.

```bash
k() { kubectl --kubeconfig .env.kind/kubeconfig --context kind-dumm2-lab -n dumm2 "$@"; }
```

| 도구 | Compose | Kubernetes |
|---|---|---|
| Grafana | [127.0.0.1:3000](http://127.0.0.1:3000/d/dumm2-board/dumm2) | `k port-forward svc/grafana 3000:3000` |
| Prometheus 경보 | [127.0.0.1:9090/alerts](http://127.0.0.1:9090/alerts) | `k port-forward svc/prometheus 9090:9090` |
| 앱 로그 | `docker compose logs --no-log-prefix --tail=200 app` | `k logs deployment/app --tail=200` |

Compose와 Kubernetes의 앱 로그는 ECS 형식의 JSON 한 줄이다. 수준은 `.log.level`, 예외는 `.error.type`에 중첩돼 있다. 오류만 보려면 `| jq -R 'fromjson? | select(.log.level == "ERROR")'`를 붙인다.

## 런북을 쓰는 법

- 증상 → 영향 → 먼저 확인 → 원인별 조치 → 복구 확인 → 기록 순서로 쓴다.
- 명령은 실습 환경에서 실제로 실행해 본 것만 적는다. 운영 DB를 직접 고치는 SQL은 적지 않고, 앱이 제공하는 경로(API·화면)를 쓴다.
- 경보 규칙의 `runbook_url`이 이 디렉터리의 파일을 가리키게 한다. 파일 이름을 바꾸면 경보 규칙도 고친다.
- 조치 후에는 영향과 시간을 [장애 기록](../incidents/README.md)에 남긴다.
