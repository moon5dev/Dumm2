-- H2는 부분 인덱스(where 절)를 지원하지 않는다. 같은 번호와 이름으로 전체 인덱스를 만든다.
-- 운영 DB의 인덱스 설계는 ../postgresql/V3__report_and_outbox_indexes.sql을 기준으로 읽는다.
create index production_result_item_history_idx
    on production_result (item_code, completed_at desc, work_order_id desc);

create index erp_outbox_delivery_idx
    on erp_outbox (available_at, id);
