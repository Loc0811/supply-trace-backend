-- Add missing integrity guards without changing applied V1/V2 checksums.
ALTER TABLE product_mappings
    ADD CONSTRAINT product_mappings_fk_approved_by
    FOREIGN KEY (approved_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE system_roles
    ADD CONSTRAINT system_roles_ck_status CHECK (status IN ('ACTIVE', 'INACTIVE'));
ALTER TABLE company_roles
    ADD CONSTRAINT company_roles_ck_status CHECK (status IN ('ACTIVE', 'INACTIVE'));
ALTER TABLE workspace_roles
    ADD CONSTRAINT workspace_roles_ck_status CHECK (status IN ('ACTIVE', 'INACTIVE'));
ALTER TABLE activity_types
    ADD CONSTRAINT activity_types_ck_status CHECK (status IN ('ACTIVE', 'INACTIVE'));
