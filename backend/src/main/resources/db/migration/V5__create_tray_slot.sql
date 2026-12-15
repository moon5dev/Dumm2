CREATE TABLE tray_slot (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tray_code VARCHAR(20) NOT NULL,
    slot_no INTEGER NOT NULL CHECK (slot_no BETWEEN 1 AND 24),
    cell_id BIGINT UNIQUE REFERENCES assembled_cell(id),
    loaded_at TIMESTAMPTZ,
    UNIQUE (tray_code, slot_no),
    CHECK ((cell_id IS NULL) = (loaded_at IS NULL))
);
