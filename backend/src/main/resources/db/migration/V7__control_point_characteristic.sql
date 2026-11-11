-- 관리 항목을 화면용 이름이 아닌 특성 코드로 식별한다.
-- 이름은 번역·표기 변경으로 바뀔 수 있지만, 작업지시가 고정할 기준은 코드로 찾는다.
alter table control_point add column characteristic varchar(40);

update control_point set characteristic = 'TORQUE' where name = '체결 토크';
update control_point set characteristic = 'SPEED' where name = '회전수';

-- 알 수 없는 이름이 남아 있으면 여기서 실패한다. 추측한 코드로 채우지 않는다.
alter table control_point alter column characteristic set not null;
alter table control_point add constraint control_point_characteristic_check
    check (characteristic in ('TORQUE', 'SPEED'));

create unique index control_point_plan_step_characteristic_idx
    on control_point (plan_id, step_id, characteristic);
