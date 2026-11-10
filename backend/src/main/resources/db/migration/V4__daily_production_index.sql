create index production_result_day_history_idx
    on production_result (completed_at desc, work_order_id desc);
