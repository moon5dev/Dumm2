create table if not exists work_order (
    id uuid primary key,
    control_plan_id bigint not null references control_plan(id),
    item_code varchar(255) not null,
    plan_revision integer not null,
    quantity integer not null check (quantity between 1 and 100000),
    torque_min numeric(12,3) not null,
    torque_max numeric(12,3) not null,
    released_at timestamp with time zone not null,
    check (torque_min <= torque_max)
);

create table if not exists production_result (
    work_order_id uuid primary key references work_order(id),
    request_id uuid not null,
    item_code varchar(255) not null,
    torque numeric(12,3) not null,
    good_quantity integer not null check (good_quantity >= 0),
    bad_quantity integer not null check (bad_quantity >= 0),
    completed_at timestamp with time zone not null
);

create table if not exists erp_outbox (
    id uuid primary key,
    work_order_id uuid not null unique references production_result(work_order_id),
    status varchar(16) not null check (status in ('PENDING', 'SENDING', 'SENT', 'FAILED')),
    attempts integer not null default 0 check (attempts >= 0),
    available_at timestamp with time zone not null,
    lease_token uuid,
    last_error varchar(160)
);
