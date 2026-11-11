# MES 5xx 증가 (`Dumm2HighServerErrorRate`)

## 증상

최근 5분 동안 MES에 도달한 요청이 20건 이상이고, 그중 5xx 비율이 5%를 넘은 상태가 2분 이어졌다. 화면에는 "요청에 실패했습니다" 같은 오류가 보인다.

## 영향

이 경보는 Spring에 **도달한** 요청만 센다. Nginx가 앱에 연결하지 못해 직접 돌려준 502·504는 여기 포함되지 않는다. 그런 경우는 [메트릭 수집 중단](dumm2-scrape-down.md)과 Nginx 로그에서 찾는다.

400·409는 입력 오류나 업무 규칙 위반이므로 이 경보에 들어가지 않는다. 같은 주문번호에 다른 수량이 오거나 이미 완료된 지시에 다른 값이 오는 경우가 그렇다.

## 먼저 확인 (5분)

1. **어느 경로인가.** Grafana의 **라우트별 요청량**과 **HTTP 오류 응답 / 분**에서 오류가 몰린 `uri`를 찾는다. 상단 **HTTP 범위**로 mini-MES와 게시판을 나눠 본다.
2. **언제부터인가.** 오류가 시작된 시각에 배포가 있었는지 본다. Kubernetes는 `k rollout history deployment/app`, Compose는 `docker compose images app`의 태그다.
3. **무슨 예외인가.** 로그에서 오류만 뽑는다.

   ```bash
   docker compose logs --no-log-prefix --tail=500 app | jq -R 'fromjson? | select(.log.level == "ERROR") | {ts: ."@timestamp", message, error: .error.type}'
   ```

4. **한 요청을 따라간다.** Grafana Explore의 **Dumm2 Tempo**에서 `{ resource.service.name = "dumm2" && status = error }`로 실패한 트레이스를 열고, DB 스팬과 업무 스팬(`mes.complete.transaction` 등) 중 어디서 실패했는지 본다. [추적 실습](../production-lab.md#3-grafana에서-요청-따라가기)

## 원인별 조치

| 확인 결과 | 조치 |
|---|---|
| 배포 직후부터 오류가 났다 | 원인을 찾기 전에 이전 버전으로 되돌린다. Kubernetes는 `k rollout undo deployment/app`, Compose는 이전 태그로 `DUMM2_IMAGE=… docker compose up -d --no-build app`. 새 버전이 마이그레이션을 적용했다면 구버전이 새 스키마를 읽을 수 있는지 먼저 확인한다. [롤백 실습](../production-lab.md#5-ci와-이미지-롤백) |
| **DB 커넥션 풀** 패널에서 대기 요청이 쌓이고, 로그에 연결 시간 초과가 있다 | DB 상태(`docker compose ps postgres`, `k get pods postgres-0`)를 확인한다. 특정 조회가 느려 풀을 오래 잡고 있다면 [느린 조회 수업](../lessons/02-reading-a-slow-query.md)의 순서로 범위를 좁힌다. |
| 한 경로에서만 같은 예외가 반복된다 | 해당 경로의 최근 변경과 입력값을 확인한다. 데이터 문제라면 영향받는 작업지시 ID를 모아 둔다. DB를 직접 고치지 않는다. |
| 오류가 저절로 멈췄다 | 시작·종료 시각과 경로를 기록하고, 같은 시간대의 트레이스를 하나 이상 남겨 둔다. |

## 복구 확인

- **5xx 비율** 패널이 0으로 돌아오고 경보가 해제됐다.
- 오류가 났던 경로를 화면에서 다시 실행해 정상 응답을 본다. 실적 등록이었다면 같은 작업지시에서 실적이 한 건인지 확인한다.

## 기록

오류가 난 경로, 기간, 실패한 요청 수, 롤백 여부를 [장애 기록](../incidents/README.md)에 남긴다.
