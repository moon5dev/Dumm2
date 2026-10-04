-- =====================================================================
-- 시나리오: DM 시리즈 12V BLDC 쿨링팬 모터
--   DM-100 (표준형), DM-200 (고풍량형)
--   두 모델은 라우팅(공정 흐름)을 공유하고, 규격값만 관리계획서에서 다르다.
--
--   operation / operation_characteristic : 표준 공정과 측정 항목 (규격값 없음)
--   routing / routing_operation          : 공유 공정 흐름 (품목과 무관)
--   control_plan / control_plan_item     : 관리계획서 = 품목 × 라우팅, 품목별 규격값
--   (런시트는 관리계획서를 공정 순서대로 펼친 출력 뷰. 테이블이 아니다)
--
-- ID는 IDENTITY에 맡기고, 참조는 코드로 조인한다.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 품목
-- ---------------------------------------------------------------------
INSERT INTO item (code, name, type, unit, created_date, created_by) VALUES
  ('FG-DM100',       'DM-100 BLDC 쿨링팬 모터 (표준형)',   'FINISHED',      'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('FG-DM200',       'DM-200 BLDC 쿨링팬 모터 (고풍량형)', 'FINISHED',      'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('SA-STATOR-100',  'DM-100 권선 스테이터',               'SEMI_FINISHED', 'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('SA-STATOR-200',  'DM-200 권선 스테이터',               'SEMI_FINISHED', 'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-CORE-100',    '스테이터 코어 (적층)',               'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-WIRE-032',    '에나멜 동선 0.32mm',                 'RAW',           'KG', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-WIRE-040',    '에나멜 동선 0.40mm',                 'RAW',           'KG', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-ROTOR-100',   '로터 (마그넷 일체형)',               'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-SHAFT-100',   '샤프트 Ø3',                          'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-HOUSING-100', '하우징 (PBT)',                       'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-PCB-100',     '드라이버 PCB ASSY (표준형)',         'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-PCB-200',     '드라이버 PCB ASSY (고풍량형)',       'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED'),
  ('RM-SCREW-M2',    '태핑 스크류 M2x6',                   'RAW',           'EA', CURRENT_TIMESTAMP, 'SEED');

-- ---------------------------------------------------------------------
-- 작업장
-- ---------------------------------------------------------------------
INSERT INTO work_center (code, name, created_date, created_by) VALUES
  ('WC-WIND',  '권선기 #1',       CURRENT_TIMESTAMP, 'SEED'),
  ('WC-PRESS', '서보 압입기',     CURRENT_TIMESTAMP, 'SEED'),
  ('WC-ASSY',  '조립 셀 A',       CURRENT_TIMESTAMP, 'SEED'),
  ('WC-SCREW', '자동 체결기',     CURRENT_TIMESTAMP, 'SEED'),
  ('WC-EOL',   'EOL 성능 검사기', CURRENT_TIMESTAMP, 'SEED'),
  ('WC-PACK',  '라벨/포장',       CURRENT_TIMESTAMP, 'SEED');

-- ---------------------------------------------------------------------
-- 표준 공정 + 측정 항목
-- ---------------------------------------------------------------------
INSERT INTO operation (code, name, default_work_center_id, description, created_date, created_by)
SELECT v.code, v.name, wc.id, v.description, CURRENT_TIMESTAMP, 'SEED'
FROM (VALUES
  ('OP-WIND',  '스테이터 권선',     'WC-WIND',  '코어에 동선을 규정 턴수만큼 감는다.'),
  ('OP-PRESS', '로터 샤프트 압입',  'WC-PRESS', '로터에 샤프트를 규정 깊이까지 압입한다.'),
  ('OP-ASSY',  '하우징 조립',       'WC-ASSY',  '스테이터, 로터, PCB를 하우징에 조립한다.'),
  ('OP-SCREW', 'PCB 나사 체결',     'WC-SCREW', 'PCB를 하우징에 나사로 고정한다.'),
  ('OP-EOL',   'EOL 성능 검사',     'WC-EOL',   '완성품의 전기적 성능과 소음을 검사한다.'),
  ('OP-PACK',  '라벨 부착 및 포장', 'WC-PACK',  '제품 라벨을 부착하고 트레이에 포장한다.')
) AS v(code, name, wc_code, description)
JOIN work_center wc ON wc.code = v.wc_code;

INSERT INTO operation_characteristic (operation_id, seq, name, type, unit, method, created_date, created_by)
SELECT o.id, v.seq, v.name, v.type, v.unit, v.method, CURRENT_TIMESTAMP, 'SEED'
FROM (VALUES
  ('OP-WIND',  1, '상간 저항',      'VARIABLE',  'Ω',     '저항 측정기 (4단자)'),
  ('OP-WIND',  2, '권선 수',        'VARIABLE',  'T',     '권선기 카운터'),
  ('OP-WIND',  3, '피복 손상',      'ATTRIBUTE', NULL,    '육안 검사'),
  ('OP-PRESS', 1, '압입력',         'VARIABLE',  'N',     '압입기 로드셀'),
  ('OP-PRESS', 2, '압입 깊이',      'VARIABLE',  'mm',    '압입기 변위 센서'),
  ('OP-ASSY',  1, '커넥터 체결',    'ATTRIBUTE', NULL,    '육안 + 당김 확인'),
  ('OP-SCREW', 1, '체결 토크',      'VARIABLE',  'N·m',   '체결기 토크 센서'),
  ('OP-EOL',   1, '무부하 전류',    'VARIABLE',  'A',     'EOL 검사기'),
  ('OP-EOL',   2, '회전수',         'VARIABLE',  'rpm',   'EOL 검사기'),
  ('OP-EOL',   3, '소음',           'VARIABLE',  'dB(A)', 'EOL 검사기 (무향 박스)'),
  ('OP-PACK',  1, '라벨 내용 일치', 'ATTRIBUTE', NULL,    '바코드 스캔 대조')
) AS v(op_code, seq, name, type, unit, method)
JOIN operation o ON o.code = v.op_code;

-- ---------------------------------------------------------------------
-- 라우팅 (공유 공정 흐름)
-- ---------------------------------------------------------------------
INSERT INTO routing (code, name, revision, status, change_reason, approved_by, approved_at, created_date, created_by) VALUES
  ('RT-STATOR',   '스테이터 권선',     1, 'APPROVED', '최초 제정', 'PE-PARK', TIMESTAMP '2026-01-02 09:00:00', CURRENT_TIMESTAMP, 'SEED'),
  ('RT-FAN-ASSY', '쿨링팬 모터 조립',  1, 'APPROVED', '최초 제정', 'PE-PARK', TIMESTAMP '2026-01-02 09:30:00', CURRENT_TIMESTAMP, 'SEED');

INSERT INTO routing_operation (routing_id, seq, operation_id, work_center_id, standard_time_sec, instruction, created_date, created_by)
SELECT r.id, v.seq, o.id, o.default_work_center_id, v.std_sec, v.instruction, CURRENT_TIMESTAMP, 'SEED'
FROM (VALUES
  ('RT-STATOR',   10, 'OP-WIND',  45, '코어를 지그에 안착 후 품목별 권선 프로그램 선택. 시작 전 선경 게이지 확인.'),
  ('RT-FAN-ASSY', 10, 'OP-PRESS', 20, '샤프트 방향 마킹 확인 후 압입. 압입 그래프 이상 시 즉시 정지.'),
  ('RT-FAN-ASSY', 20, 'OP-ASSY',  35, '스테이터 LOT 스캔 → 하우징 삽입 → PCB 커넥터 체결.'),
  ('RT-FAN-ASSY', 30, 'OP-SCREW', 15, '체결 순서 1→2→3 (대각선). 체결기 채널은 품목별 관리계획서 참조.'),
  ('RT-FAN-ASSY', 40, 'OP-EOL',   30, '품목별 검사 레시피 선택. 교대 시작 시 마스터 샘플 확인.'),
  ('RT-FAN-ASSY', 50, 'OP-PACK',  20, 'OK품만 라벨 발행. 트레이당 50EA.')
) AS v(routing_code, seq, op_code, std_sec, instruction)
JOIN routing r ON r.code = v.routing_code AND r.revision = 1
JOIN operation o ON o.code = v.op_code;

-- ---------------------------------------------------------------------
-- 관리계획서 (품목 × 라우팅)
-- ---------------------------------------------------------------------
INSERT INTO control_plan (code, revision, item_id, routing_id, status, is_default, change_reason, effective_from, approved_by, approved_at, created_date, created_by)
SELECT v.code, v.revision, i.id, r.id, v.status, TRUE, v.reason, v.effective_from, v.approved_by, v.approved_at, CURRENT_TIMESTAMP, 'SEED'
FROM (VALUES
  ('CP-SA-STATOR-100', 1, 'SA-STATOR-100', 'RT-STATOR',   'APPROVED', '최초 제정', DATE '2026-01-05', 'QA-KIM', TIMESTAMP '2026-01-02 10:00:00'),
  ('CP-SA-STATOR-200', 1, 'SA-STATOR-200', 'RT-STATOR',   'APPROVED', '최초 제정', DATE '2026-01-05', 'QA-KIM', TIMESTAMP '2026-01-02 10:00:00'),
  ('CP-FG-DM100',      1, 'FG-DM100',      'RT-FAN-ASSY', 'APPROVED', '최초 제정', DATE '2026-01-05', 'QA-KIM', TIMESTAMP '2026-01-02 10:30:00'),
  ('CP-FG-DM200',      1, 'FG-DM200',      'RT-FAN-ASSY', 'APPROVED', '최초 제정', DATE '2026-03-02', 'QA-KIM', TIMESTAMP '2026-02-25 14:00:00')
) AS v(code, revision, item_code, routing_code, status, reason, effective_from, approved_by, approved_at)
JOIN item i ON i.code = v.item_code
JOIN routing r ON r.code = v.routing_code AND r.revision = 1;

-- 관리포인트: (관리계획서, 공정 seq, 측정 항목명)으로 routing_operation과 operation_characteristic을 찾는다
INSERT INTO control_plan_item (control_plan_id, routing_operation_id, characteristic_id, nominal, lsl, usl, frequency, sample_size, reaction_plan, created_date, created_by)
SELECT cp.id, ro.id, oc.id, v.nominal, v.lsl, v.usl, v.freq, v.sample_size, v.reaction, CURRENT_TIMESTAMP, 'SEED'
FROM (VALUES
  -- 스테이터: 같은 라우팅, 다른 규격
  ('CP-SA-STATOR-100', 10, '상간 저항',      2.40,  2.28,  2.52,  'EVERY_UNIT',   1, 'NG품 격리, 3연속 NG 시 권선기 정지'),
  ('CP-SA-STATOR-100', 10, '권선 수',        60,    60,    60,    'FIRST_OF_LOT', 3, '프로그램 확인 후 재설정'),
  ('CP-SA-STATOR-100', 10, '피복 손상',      NULL,  NULL,  NULL,  'EVERY_UNIT',   1, 'NG품 격리'),
  ('CP-SA-STATOR-200', 10, '상간 저항',      1.80,  1.71,  1.89,  'EVERY_UNIT',   1, 'NG품 격리, 3연속 NG 시 권선기 정지'),
  ('CP-SA-STATOR-200', 10, '권선 수',        80,    80,    80,    'FIRST_OF_LOT', 3, '프로그램 확인 후 재설정'),
  ('CP-SA-STATOR-200', 10, '피복 손상',      NULL,  NULL,  NULL,  'EVERY_UNIT',   1, 'NG품 격리'),
  -- DM-100
  ('CP-FG-DM100', 10, '압입력',         350,   250,   450,   'EVERY_UNIT',   1, 'NG품 격리, 설비 점검'),
  ('CP-FG-DM100', 10, '압입 깊이',      12.00, 11.95, 12.05, 'EVERY_UNIT',   1, 'NG품 격리, 설비 점검'),
  ('CP-FG-DM100', 20, '커넥터 체결',    NULL,  NULL,  NULL,  'EVERY_UNIT',   1, '재체결'),
  ('CP-FG-DM100', 30, '체결 토크',      0.45,  0.40,  0.50,  'EVERY_UNIT',   3, '라인 정지 후 품질 담당 호출'),
  ('CP-FG-DM100', 40, '무부하 전류',    0.80,  NULL,  1.00,  'EVERY_UNIT',   1, 'NG품 격리, 원인 분석'),
  ('CP-FG-DM100', 40, '회전수',         3200,  3000,  3400,  'EVERY_UNIT',   1, 'NG품 격리, 원인 분석'),
  ('CP-FG-DM100', 40, '소음',           NULL,  NULL,  45,    'EVERY_UNIT',   1, 'NG품 격리, 원인 분석'),
  ('CP-FG-DM100', 50, '라벨 내용 일치', NULL,  NULL,  NULL,  'FIRST_OF_LOT', 1, '라벨 재발행'),
  -- DM-200: 같은 라우팅, 더 큰 모터라 규격이 다르다
  ('CP-FG-DM200', 10, '압입력',         400,   300,   500,   'EVERY_UNIT',   1, 'NG품 격리, 설비 점검'),
  ('CP-FG-DM200', 10, '압입 깊이',      14.00, 13.95, 14.05, 'EVERY_UNIT',   1, 'NG품 격리, 설비 점검'),
  ('CP-FG-DM200', 20, '커넥터 체결',    NULL,  NULL,  NULL,  'EVERY_UNIT',   1, '재체결'),
  ('CP-FG-DM200', 30, '체결 토크',      0.55,  0.50,  0.60,  'EVERY_UNIT',   3, '라인 정지 후 품질 담당 호출'),
  ('CP-FG-DM200', 40, '무부하 전류',    1.10,  NULL,  1.30,  'EVERY_UNIT',   1, 'NG품 격리, 원인 분석'),
  ('CP-FG-DM200', 40, '회전수',         4000,  3800,  4200,  'EVERY_UNIT',   1, 'NG품 격리, 원인 분석'),
  ('CP-FG-DM200', 40, '소음',           NULL,  NULL,  48,    'EVERY_UNIT',   1, 'NG품 격리, 원인 분석'),
  ('CP-FG-DM200', 50, '라벨 내용 일치', NULL,  NULL,  NULL,  'FIRST_OF_LOT', 1, '라벨 재발행')
) AS v(plan_code, op_seq, char_name, nominal, lsl, usl, freq, sample_size, reaction)
JOIN control_plan cp ON cp.code = v.plan_code AND cp.revision = 1
JOIN routing_operation ro ON ro.routing_id = cp.routing_id AND ro.seq = v.op_seq
JOIN operation_characteristic oc ON oc.operation_id = ro.operation_id AND oc.name = v.char_name;

-- ---------------------------------------------------------------------
-- CP-FG-DM100 rev.2 (작성 중)
-- 라우팅은 그대로 두고 DM-100의 체결 토크 규격만 바꾼다 → DM-200에는 영향 없음.
-- rev.1을 복사해서 새 리비전을 만드는 흐름을 SQL로 보여주는 예시.
-- ---------------------------------------------------------------------
INSERT INTO control_plan (code, revision, item_id, routing_id, status, is_default, change_reason, created_date, created_by)
SELECT code, 2, item_id, routing_id, 'DRAFT', is_default, '체결 토크 규격 상향 (고객 요청 CR-2026-014)', CURRENT_TIMESTAMP, 'SEED'
FROM control_plan WHERE code = 'CP-FG-DM100' AND revision = 1;

INSERT INTO control_plan_item (control_plan_id, routing_operation_id, characteristic_id, nominal, lsl, usl, frequency, sample_size, reaction_plan, created_date, created_by)
SELECT cp2.id, s.routing_operation_id, s.characteristic_id, s.nominal, s.lsl, s.usl, s.frequency, s.sample_size, s.reaction_plan, CURRENT_TIMESTAMP, 'SEED'
FROM control_plan_item s
JOIN control_plan cp1 ON cp1.id = s.control_plan_id AND cp1.code = 'CP-FG-DM100' AND cp1.revision = 1
JOIN control_plan cp2 ON cp2.code = 'CP-FG-DM100' AND cp2.revision = 2;

UPDATE control_plan_item
SET nominal = 0.50, lsl = 0.45, usl = 0.55
WHERE control_plan_id = (SELECT id FROM control_plan WHERE code = 'CP-FG-DM100' AND revision = 2)
  AND characteristic_id = (
    SELECT oc.id FROM operation_characteristic oc
    JOIN operation o ON o.id = oc.operation_id
    WHERE o.code = 'OP-SCREW' AND oc.name = '체결 토크'
  );
