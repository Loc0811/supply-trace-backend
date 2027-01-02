ALTER TABLE files
    ALTER COLUMN owner_company_id DROP NOT NULL;

CREATE INDEX files_ix_personal_uploaded_by
    ON files (uploaded_by)
    WHERE owner_company_id IS NULL;

ALTER TABLE users
    ADD COLUMN phone varchar(30),
    ADD COLUMN gender varchar(20) CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'OTHER')),
    ADD COLUMN avatar_file_id uuid REFERENCES files (id) ON DELETE RESTRICT;

CREATE INDEX users_ix_avatar_file_id
    ON users (avatar_file_id)
    WHERE avatar_file_id IS NOT NULL;

ALTER TABLE supplier_products
    ADD COLUMN image_file_id uuid REFERENCES files (id) ON DELETE RESTRICT;

CREATE INDEX supplier_products_ix_image_file_id
    ON supplier_products (image_file_id)
    WHERE image_file_id IS NOT NULL;

ALTER TABLE workspace_products
    ADD COLUMN image_file_id uuid REFERENCES files (id) ON DELETE RESTRICT;

CREATE INDEX workspace_products_ix_image_file_id
    ON workspace_products (image_file_id)
    WHERE image_file_id IS NOT NULL;

ALTER TABLE vehicles
    ADD COLUMN image_file_id uuid REFERENCES files (id) ON DELETE RESTRICT;

CREATE INDEX vehicles_ix_image_file_id
    ON vehicles (image_file_id)
    WHERE image_file_id IS NOT NULL;
