\set ON_ERROR_STOP on
\echo '1. Indexed production history'
explain (analyze, buffers)
select work_order_id, request_id, item_code, torque, good_quantity, bad_quantity, completed_at
from production_result
where item_code = 'DM-100' and completed_at >= timestamptz '1970-01-01T00:00:00Z'
order by completed_at desc, work_order_id desc
limit 50;

\echo '2. Same query with index scans disabled for this transaction'
begin;
set local enable_indexscan = off;
set local enable_indexonlyscan = off;
set local enable_bitmapscan = off;
explain (analyze, buffers)
select work_order_id, request_id, item_code, torque, good_quantity, bad_quantity, completed_at
from production_result
where item_code = 'DM-100' and completed_at >= timestamptz '1970-01-01T00:00:00Z'
order by completed_at desc, work_order_id desc
limit 50;
rollback;
