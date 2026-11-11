# p95부터 SQL 실행계획까지

교대 직전에 생산실적 조회가 느려졌다. DB가 원인이라고 가정하기 전에, 같은 시간대에 **어느 요청이 느렸고 어디서 기다렸는지** 확인해보자.

## 하나씩 범위를 좁힌다

1. [Grafana](http://127.0.0.1:3000/d/dumm2-board/dumm2)의 HTTP 범위를 mini-MES로 바꾼다. 요청량과 p95를 함께 본다. 표본이 적으면 지연된 개별 요청을 먼저 살펴본다.
2. p95 그래프의 표본 점에서 Tempo 트레이스를 연다. 생산실적 조회라면 `mes.production-history.query`가 요청 시간 중 얼마를 차지하는지 확인한다. ERP 발송은 별도 작업이므로 발송 로그의 이벤트 ID로 해당 트레이스를 찾는다. [추적 실습](../production-lab.md#3-grafana에서-요청-따라가기)
3. 이력 조회 구간이 길다면 PostgreSQL에서 같은 SQL의 `EXPLAIN (ANALYZE, BUFFERS)`를 본다. 이 앱의 조회 조건은 품목과 완료 시각이고, 완료 시각과 작업지시 ID 역순으로 50건을 반환한다. 품목·정렬 컬럼을 담은 인덱스가 있을 때 DB가 앞의 50건에서 멈출 수 있는지 비교한다. [이력 조회](../../backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java) · [인덱스](../../backend/src/main/resources/db/vendor/postgresql/V3__report_and_outbox_indexes.sql)
4. 같은 데이터와 동시 요청 수로 k6를 돌려 HTTP p95와 오류율을 기록한다. SQL 실행 시간과 HTTP 지연은 서로 다른 범위를 잰다. 조건을 같이 남겨야 다음 실험에서 원인을 비교할 수 있다. [부하 실습](../production-lab.md#4-조회-부하와-sql-계획)

## 직접 비교하기

[실행계획 스크립트](../../performance/explain.sql)는 인덱스를 쓰는 계획과, 그 트랜잭션에서만 인덱스 스캔을 끈 계획을 출력한다. 두 결과에서 `Index Scan`과 `Seq Scan + Sort`, `actual rows`, `Buffers`를 먼저 비교한다. 운영에 넣는 인덱스는 쓰기 비용도 늘리므로 자주 쓰는 조회의 조건과 정렬에 맞춰 고른다.

## 먼저 답해보기

SQL이 빨라졌는데 HTTP p95는 그대로다. 다음에 어떤 증거를 볼까?

<details>
<summary>풀이</summary>

같은 시간대의 느린 요청 트레이스를 다시 보고 조회 스팬 바깥에서 시간이 든 구간을 찾는다. HikariCP 대기 요청이 늘었는지, 같은 경로에서 응답 크기가 커졌는지, 별도의 외부 요청이 있었는지 확인한다. 다음 실험은 그중 한 가설만 바꾸고 같은 부하로 비교한다.

</details>
