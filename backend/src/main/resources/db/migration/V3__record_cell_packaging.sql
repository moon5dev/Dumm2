ALTER TABLE assembled_cell
    ADD COLUMN pouch_film_lot VARCHAR(60) CHECK (trim(pouch_film_lot) <> ''),
    ADD COLUMN packaged_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_cell_packaging CHECK ((pouch_film_lot IS NULL) = (packaged_at IS NULL));
