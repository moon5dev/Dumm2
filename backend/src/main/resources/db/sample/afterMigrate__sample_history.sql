-- 시연용 생산 이력. demo 프로필에서만 읽는다(application-demo.yaml의 spring.flyway.locations).
-- Flyway afterMigrate 콜백이라 기동할 때마다 실행되지만, 이미 넣은 DB에서는 바로 끝난다.
-- 버전 마이그레이션이 아니므로 flyway_schema_history에 남지 않고, demo 프로필을 끄고 띄워도 검증 오류가 나지 않는다.
--
-- 내용: 하루에 트레이 두 개(STK-01 한 개, STK-02 한 개, 트레이당 24셀)씩 14일 동안 만든 셀 672개를
-- 에이징까지 마치고 판정 기준 v1로 판정했다. 판정일은 오늘 기준 최근 14일에 퍼져 있다.
-- 뒤쪽 6일 동안 STK-02는 새 분리막 LOT SEP-B01을 썼고, 그 셀들의 자가방전이 높다.
-- 같은 날 전해액 LOT도 두 설비 모두 EL-102로 바뀌지만 STK-01 셀은 정상이다(원인 후보를 가려내는 연습용).
-- 셀 ID는 900001부터 쓴다. 화면이나 API로 새로 만드는 셀(1, 2, ...)과 겹치지 않는다.
DO $$
DECLARE
    anchor TIMESTAMPTZ := date_trunc('day', now());
BEGIN
    IF EXISTS (SELECT 1 FROM production_order WHERE order_no = 'PO-2026-0101') THEN
        RETURN;
    END IF;

    INSERT INTO production_order (order_no, product_code, quantity, due_date, received_at) VALUES
        ('PO-2026-0101', 'D2-P60', 400, (anchor - interval '10 days')::date, anchor - interval '25 days'),
        ('PO-2026-0102', 'D2-P60', 400, (anchor - interval '3 days')::date, anchor - interval '18 days'),
        ('PO-2026-0103', 'D2-P60', 240, (anchor + interval '10 days')::date, anchor - interval '1 day');

    -- 트레이 하나 = 같은 날 같은 적층기에서 만든 셀 24개.
    CREATE TEMP TABLE sample_tray AS
    SELECT t,
           'TRAY-S' || lpad((t + 1)::text, 2, '0') AS tray_code,
           CASE WHEN t % 2 = 0 THEN 'STK-01' ELSE 'STK-02' END AS stacker_code,
           CASE WHEN t / 2 < 7 THEN 'PO-2026-0101' ELSE 'PO-2026-0102' END AS order_no,
           anchor - interval '23 days' + (t / 2) * interval '1 day' AS produced_on,
           'FRM-0' || ((t / 2 + t) % 4 + 1) AS machine_code,
           (t / 4) % 8 + 1 AS position_no,
           'CA-' || lpad((t / 2 + 1)::text, 3, '0') AS cathode_lot,
           'AN-' || lpad((t / 2 + 1)::text, 3, '0') AS anode_lot,
           CASE WHEN t % 2 = 1 AND t / 2 >= 8 THEN 'SEP-B01' ELSE 'SEP-A0' || (t / 2 / 4 + 1) END AS separator_lot,
           'PF-0' || (t / 2 / 5 + 1) AS pouch_film_lot,
           CASE WHEN t / 2 < 8 THEN 'EL-101' ELSE 'EL-102' END AS electrolyte_lot
    FROM generate_series(0, 27) AS t;

    -- u1~u6: 셀 ID로 정한 0~1 사이 값. 다시 넣어도 같은 측정값이 나온다.
    CREATE TEMP TABLE sample_cell AS
    WITH base AS (
        SELECT tr.*, s.slot_no, 900000 + tr.t * 24 + s.slot_no AS cell_id
        FROM sample_tray tr CROSS JOIN generate_series(1, 24) AS s(slot_no)
    ), noise AS (
        SELECT base.*,
               ('x' || substr(md5(cell_id || 'u1'), 1, 7))::bit(28)::int / 268435456.0 AS u1,
               ('x' || substr(md5(cell_id || 'u2'), 1, 7))::bit(28)::int / 268435456.0 AS u2,
               ('x' || substr(md5(cell_id || 'u3'), 1, 7))::bit(28)::int / 268435456.0 AS u3,
               ('x' || substr(md5(cell_id || 'u4'), 1, 7))::bit(28)::int / 268435456.0 AS u4,
               ('x' || substr(md5(cell_id || 'u5'), 1, 7))::bit(28)::int / 268435456.0 AS u5,
               ('x' || substr(md5(cell_id || 'u6'), 1, 7))::bit(28)::int / 268435456.0 AS u6
        FROM base
    )
    SELECT noise.*,
           round(60.45 + (u1 + u2 - 1) * 0.8, 2) AS capacity_ah,
           round(0.72 + (u3 + u4 - 1) * 0.12, 3) AS acir_milliohm,
           round(CASE WHEN separator_lot = 'SEP-B01' THEN 0.07 + u5 * 0.24
                      ELSE 0.06 + (u5 + u6 - 1) * 0.05 END, 3) AS self_discharge_mv_per_day
    FROM noise;

    INSERT INTO cell (id, order_no, request_id) OVERRIDING SYSTEM VALUE
    SELECT cell_id, order_no, md5('sample-' || cell_id)::uuid FROM sample_cell;

    INSERT INTO cell_process_history (id, cell_id, process_code, completed_at) OVERRIDING SYSTEM VALUE
    SELECT cell_id * 10 + p.n, cell_id, p.code,
           produced_on + interval '8 hours' + p.n * interval '1 hour' + slot_no * interval '2 minutes'
    FROM sample_cell CROSS JOIN (VALUES (1, 'STACKING'), (2, 'PACKAGING'), (3, 'SEALING')) AS p(n, code);

    INSERT INTO stacking_result (history_id, stacker_code, cathode_lot, anode_lot, separator_lot)
    SELECT cell_id * 10 + 1, stacker_code, cathode_lot, anode_lot, separator_lot FROM sample_cell;

    INSERT INTO packaging_result (history_id, pouch_film_lot)
    SELECT cell_id * 10 + 2, pouch_film_lot FROM sample_cell;

    INSERT INTO sealing_result (history_id, electrolyte_lot)
    SELECT cell_id * 10 + 3, electrolyte_lot FROM sample_cell;

    INSERT INTO tray (code) SELECT tray_code FROM sample_tray;

    INSERT INTO tray_slot (tray_code, slot_no, cell_id, loaded_at)
    SELECT tray_code, slot_no, cell_id, produced_on + interval '11 hours' + slot_no * interval '2 minutes'
    FROM sample_cell;

    INSERT INTO tray_pre_aging (tray_code, cell_count, started_at, ready_at, completed_at)
    SELECT tray_code, 24, produced_on + interval '12 hours', produced_on + interval '36 hours',
           produced_on + interval '36 hours 30 minutes'
    FROM sample_tray;

    INSERT INTO tray_formation (tray_code, machine_code, position_no, tracked_in_at, tracked_out_at)
    SELECT tray_code, machine_code, position_no, produced_on + interval '37 hours', produced_on + interval '48 hours'
    FROM sample_tray;

    INSERT INTO tray_aging (tray_code, started_at, ready_at, completed_at)
    SELECT tray_code, produced_on + interval '49 hours', produced_on + interval '217 hours',
           produced_on + interval '218 hours'
    FROM sample_tray;

    -- 등급은 판정 기준 v1과 같은 규칙(경계값은 좋은 쪽에 포함, 세 항목 중 가장 나쁜 등급)으로 계산한다.
    -- 화면이 판정 이유를 다시 계산할 때 저장된 등급과 달라지면 오류가 나므로 규칙을 바꾸지 않는다.
    INSERT INTO cell_grading (cell_id, rule_version, grade, capacity_ah, acir_milliohm, self_discharge_mv_per_day, graded_at)
    SELECT c.cell_id, r.version,
           CASE greatest(
                    CASE WHEN c.capacity_ah >= r.capacity_min_a THEN 0 WHEN c.capacity_ah >= r.capacity_min_b THEN 1 ELSE 2 END,
                    CASE WHEN c.acir_milliohm <= r.acir_max_a THEN 0 WHEN c.acir_milliohm <= r.acir_max_b THEN 1 ELSE 2 END,
                    CASE WHEN c.self_discharge_mv_per_day <= r.self_discharge_max_a THEN 0
                         WHEN c.self_discharge_mv_per_day <= r.self_discharge_max_b THEN 1 ELSE 2 END)
               WHEN 0 THEN 'A' WHEN 1 THEN 'B' ELSE 'NG' END,
           c.capacity_ah, c.acir_milliohm, c.self_discharge_mv_per_day,
           c.produced_on + interval '219 hours' + c.slot_no * interval '1 minute'
    FROM sample_cell c CROSS JOIN grading_rule r
    WHERE r.version = 1;

    DROP TABLE sample_cell;
    DROP TABLE sample_tray;
END $$;
