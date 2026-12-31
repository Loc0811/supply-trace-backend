ALTER TABLE trips
    ALTER COLUMN selection_method DROP NOT NULL;

ALTER TABLE trips
    ADD CONSTRAINT trips_ck_selection_method_required
    CHECK (status IN ('DRAFT', 'MANIFEST_LOCKED', 'CANCELLED') OR selection_method IS NOT NULL);
