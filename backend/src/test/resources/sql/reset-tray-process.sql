-- 트레이 공정·등급 판정 테스트가 서로의 기록을 물려받지 않도록 앞뒤로 비운다. 판정 기준은 v1(마이그레이션)만 남긴다.
DELETE FROM cell_grading;
DELETE FROM grading_rule WHERE version > 1;
DELETE FROM tray_aging;
DELETE FROM tray_formation;
DELETE FROM tray_pre_aging;
UPDATE tray_slot SET cell_id = NULL, loaded_at = NULL;
DELETE FROM cell;
UPDATE stacker SET revision = 0, cathode_lot = NULL, anode_lot = NULL, separator_lot = NULL;
