create index production_result_item_history_idx
    on production_result (item_code, completed_at desc, work_order_id desc);

create index erp_outbox_delivery_idx
    on erp_outbox (available_at, id)
    where status in ('PENDING', 'SENDING');
