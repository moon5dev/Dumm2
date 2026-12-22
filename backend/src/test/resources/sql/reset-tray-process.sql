-- 트레이 공정 테스트가 서로의 트레이 상태를 물려받지 않도록 앞뒤로 비운다.
DELETE FROM tray_aging;
DELETE FROM tray_formation;
DELETE FROM tray_pre_aging;
UPDATE tray_slot SET cell_id = NULL, loaded_at = NULL;
DELETE FROM cell;
UPDATE stacker SET revision = 0, cathode_lot = NULL, anode_lot = NULL, separator_lot = NULL;
