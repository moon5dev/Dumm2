ALTER TABLE assembled_cell
    ADD COLUMN electrolyte_lot VARCHAR(60) CHECK (trim(electrolyte_lot) <> ''),
    ADD COLUMN sealed_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_cell_sealing CHECK ((electrolyte_lot IS NULL) = (sealed_at IS NULL)),
    ADD CONSTRAINT ck_packaging_before_sealing CHECK (sealed_at IS NULL OR packaged_at IS NOT NULL);
