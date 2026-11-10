\set ON_ERROR_STOP on
begin;

insert into work_order (id, control_plan_id, item_code, plan_revision, quantity, torque_min, torque_max, released_at)
select md5('dumm2-load-' || n)::uuid, plan.id, plan.item_code, plan.revision, 100,
       point.lower_limit, point.upper_limit, now() - interval '7 days' - n * interval '30 seconds'
from generate_series(1, 50000) as fixture(n)
join control_plan plan on plan.item_code = case when n % 2 = 0 then 'DM-100' else 'DM-200' end
                      and plan.revision = 1
join control_point point on point.plan_id = plan.id and point.name = '체결 토크'
on conflict (id) do nothing;

-- Imported historical results have already been delivered to ERP.
insert into production_result (work_order_id, request_id, item_code, torque, good_quantity, bad_quantity, completed_at)
select w.id, md5('dumm2-request-' || n)::uuid, w.item_code,
       (w.torque_min + w.torque_max) / 2, 100, 0, w.released_at + interval '1 minute'
from generate_series(1, 50000) as fixture(n)
join work_order w on w.id = md5('dumm2-load-' || n)::uuid
on conflict (work_order_id) do nothing;

commit;
analyze production_result;
