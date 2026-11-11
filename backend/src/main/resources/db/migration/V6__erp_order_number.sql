alter table work_order add column if not exists erp_order_number varchar(80);

create unique index if not exists work_order_erp_order_number_idx on work_order (erp_order_number);
