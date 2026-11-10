create index work_order_release_history_idx
    on work_order (released_at desc, id desc);
