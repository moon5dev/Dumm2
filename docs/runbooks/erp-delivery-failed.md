# ERP 실적 전송 실패

## 증상

다음 중 하나로 알게 된다. **아직 경보는 없다.** [INC-2026-001](../incidents/2026-10-14-erp-delivery-backlog.md)의 후속 조치로 남아 있다.

- 작업지시 상세에 **ERP 실패 · 시도 3회**와 **ERP 재전송** 버튼이 보인다.
- 일일 생산실적표의 **ERP 미전송** 건수가 줄지 않는다.
- ERP팀이 "MES 실적이 안 들어온다"고 문의한다.
- 앱 로그에 `ERP result delivery failed`가 반복된다.

## 영향

MES의 실적은 안전하다. 실적과 ERP 발송 건은 같은 트랜잭션으로 저장됐으므로 실적이 사라지지 않는다. ERP 쪽에서만 생산 실적 반영이 늦어지며, ERP의 재고와 원가 마감에 영향을 줄 수 있다. 같은 건을 여러 번 보내도 ERP는 `Idempotency-Key`로 한 번만 반영해야 한다. [Outbox 수업](../lessons/01-completion-and-outbox.md)

## 먼저 확인 (5분)

1. **실패인가 대기인가.** 상세의 상태가 **실패**면 3회 시도가 끝났다. **대기**에서 움직이지 않고 상세에 "ERP 발송기가 꺼져 있어" 안내가 보이면, 이 인스턴스는 발송하지 않는 설정(`DUMM2_ERP_ENABLED=false`)이다.
2. **이유는 무엇인가.** 상세의 오류 문구나 로그의 `reason`을 본다.

   | 기록된 이유 | 뜻 |
   |---|---|
   | `HTTP 503` 등 `HTTP 숫자` | ERP가 요청을 받고 거절했다 |
   | `HttpTimeoutException` | 연결은 됐지만 2초 안에 응답이 없었다 |
   | `ClosedChannelException` 등 연결 계열 예외 | 수신기에 연결하지 못했다. 로컬 실습에서 수신기를 멈췄을 때 이 이름이 남았다. 네트워크 구성에 따라 `ConnectException` 같은 다른 이름일 수 있다 |

   ```bash
   docker compose logs --no-log-prefix app | jq -R 'fromjson? | select(.message == "ERP result delivery failed") | {ts: ."@timestamp", eventId, attempt, reason}'
   ```

3. **수신기가 살아 있나.** Compose는 `docker compose ps wiremock`, Kubernetes는 `k get deployment wiremock`.
4. **몇 건인가.** 재전송할 작업지시 목록을 만든다. 조회만 하고 값을 바꾸지 않는다.

   ```bash
   docker compose exec postgres psql -U dumm2 -d dumm2 -c "select e.work_order_id, w.erp_order_number, e.attempts, e.last_error from erp_outbox e join work_order w on w.id = e.work_order_id where e.status = 'FAILED' order by e.available_at;"
   ```

   화면에서는 작업지시 목록의 **ERP 실적 전송 상태**를 **실패**로 거르면 같은 목록이 나온다.

## 조치

1. **ERP 쪽을 먼저 살린다.** 수신기가 멈췄으면 `docker compose start wiremock` 또는 `k scale deployment/wiremock --replicas=1`. 실제 ERP라면 ERP팀에 장애 시작 시각과 실패한 이벤트 ID 몇 개를 전달한다.
2. **수신이 정상인지 확인한다.** 새로 완료한 실적 한 건이 **전송 완료**가 되는지 본다. 수신기가 아직 불안정하면 재전송해도 다시 3회 만에 실패한다.
3. **실패 건을 재전송한다.** 4번 목록의 각 작업지시 상세에서 **ERP 재전송**을 누른다. 재전송은 시도 횟수를 0으로 되돌리고 같은 이벤트 ID로 다시 보낸다. 일괄 재전송 기능은 아직 없다.
4. **대기 건이 많으면 기다린다.** 발송기는 초당 한 건 정도 처리한다. 밀린 건수에 비례해 시간이 걸린다.

DB의 `erp_outbox`를 직접 `PENDING`으로 바꾸지 않는다. 앱의 재전송 경로는 상태, 시도 횟수, 잠금 토큰을 함께 정리하고 그 과정이 요청 로그와 트레이스에 남는다.

## 복구 확인

- 4번 목록의 모든 작업지시가 **전송 완료**다.
- 일일 생산실적표의 해당 날짜 **ERP 미전송**이 0이다.
- ERP팀이 같은 이벤트 ID들을 받았는지 확인해 준다. 모의 환경에서는 `curl -s http://127.0.0.1:8089/__admin/requests | jq '.requests | length'`로 수신 요청 수를 본다.

## 기록

장애 시간, 실패 건수, 재전송에 걸린 시간을 [장애 기록](../incidents/README.md)에 남긴다. 연습은 [ERP 실패와 복구 실습](../production-lab.md#2-erp-실패와-복구)으로 한다.
