ALTER TABLE product_mappings ADD COLUMN workspace_id uuid;

UPDATE product_mappings m
SET workspace_id = p.workspace_id
FROM workspace_products p
WHERE p.id = m.workspace_product_id;

ALTER TABLE product_mappings
    ALTER COLUMN workspace_id SET NOT NULL,
    ALTER COLUMN workspace_product_id DROP NOT NULL,
    ADD CONSTRAINT product_mappings_fk_workspace_id
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT,
    ADD CONSTRAINT product_mappings_fk_workspace_product_id_workspace_id
        FOREIGN KEY (workspace_product_id, workspace_id)
        REFERENCES workspace_products (id, workspace_id) ON DELETE RESTRICT,
    ADD CONSTRAINT product_mappings_ck_approved_target
        CHECK (status <> 'APPROVED' OR workspace_product_id IS NOT NULL),
    DROP CONSTRAINT product_mappings_uq_supplier_product_id_workspac_16db74ea;

CREATE INDEX product_mappings_ix_workspace_id_status ON product_mappings (workspace_id, status);

CREATE UNIQUE INDEX product_mappings_uq_active_pair
    ON product_mappings (supplier_product_id, workspace_product_id)
    WHERE workspace_product_id IS NOT NULL AND status IN ('PENDING', 'APPROVED');

CREATE UNIQUE INDEX product_mappings_uq_pending_unassigned
    ON product_mappings (workspace_id, supplier_product_id)
    WHERE workspace_product_id IS NULL AND status = 'PENDING';
