INSERT INTO tray (code) VALUES ('TRAY-01'), ('TRAY-02')
ON CONFLICT (code) DO NOTHING;

INSERT INTO tray_slot (tray_code, slot_no)
SELECT tray.code, slot.number
FROM tray CROSS JOIN generate_series(1, 24) AS slot(number)
ON CONFLICT (tray_code, slot_no) DO NOTHING;
