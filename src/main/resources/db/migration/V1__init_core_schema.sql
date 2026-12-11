-- Sprint 0 core schema: DESIGN_MASTER_PLAN_V2; excludes two Sprint 6 hardening tables.

-- Cross-row business transitions remain transaction-validated by their future application modules.

CREATE TABLE users (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL,
    password_hash varchar(255) NOT NULL,
    full_name varchar(200) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','DISABLED')),
    email_verified_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE auth_sessions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    refresh_token_hash varchar(128) NOT NULL UNIQUE,
    family_id uuid NOT NULL,
    replaced_by_session_id uuid,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    revocation_reason varchar(50)
);

CREATE TABLE companies (
    id uuid PRIMARY KEY,
    name varchar(250) NOT NULL,
    tax_code varchar(30),
    owner_user_id uuid NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','ARCHIVED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE company_memberships (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    user_id uuid NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('ACTIVE','SUSPENDED','LEFT')),
    joined_at timestamptz NOT NULL,
    left_at timestamptz,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE company_join_requests (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    user_id uuid NOT NULL,
    message text,
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by uuid,
    reviewed_at timestamptz
);

CREATE TABLE permissions (
    code varchar(120) PRIMARY KEY,
    scope varchar(20) NOT NULL CHECK (scope IN ('SYSTEM','COMPANY','WORKSPACE')),
    description text NOT NULL,
    is_active boolean NOT NULL DEFAULT true
);

CREATE TABLE permission_bundles (
    id uuid PRIMARY KEY,
    code varchar(50) NOT NULL UNIQUE,
    name varchar(150) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE'))
);

CREATE TABLE permission_bundle_permissions (
    bundle_id uuid NOT NULL,
    permission_code varchar(120) NOT NULL,
    PRIMARY KEY (bundle_id, permission_code)
);

CREATE TABLE company_bundles (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    bundle_id uuid NOT NULL,
    enabled_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    disabled_at timestamptz,
    changed_by uuid NOT NULL
);

CREATE TABLE system_roles (
    id uuid PRIMARY KEY,
    code varchar(80) NOT NULL UNIQUE,
    name varchar(150) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE system_role_permissions (
    role_id uuid NOT NULL,
    permission_code varchar(120) NOT NULL,
    PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE user_system_roles (
    assigned_by uuid,
    assigned_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE company_roles (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    name varchar(150) NOT NULL,
    is_system_default boolean NOT NULL DEFAULT false,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_by uuid NOT NULL
);

CREATE TABLE company_role_permissions (
    role_id uuid NOT NULL,
    permission_code varchar(120) NOT NULL,
    PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE company_member_roles (
    company_id uuid NOT NULL,
    membership_id uuid NOT NULL,
    role_id uuid NOT NULL,
    assigned_by uuid NOT NULL,
    assigned_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (membership_id, role_id)
);

CREATE TABLE workspace_roles (
    id uuid PRIMARY KEY,
    workspace_company_id uuid NOT NULL,
    name varchar(150) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_by uuid NOT NULL
);

CREATE TABLE workspace_role_permissions (
    role_id uuid NOT NULL,
    permission_code varchar(120) NOT NULL,
    PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE workspace_member_roles (
    workspace_company_id uuid NOT NULL,
    workspace_membership_id uuid NOT NULL,
    role_id uuid NOT NULL,
    assigned_by uuid NOT NULL,
    assigned_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (workspace_membership_id, role_id)
);

CREATE TABLE workspaces (
    id uuid PRIMARY KEY,
    owner_company_id uuid NOT NULL,
    name varchar(200) NOT NULL,
    description text,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','CLOSING','ARCHIVED')),
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE workspace_join_requests (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    company_id uuid NOT NULL,
    requested_by uuid NOT NULL,
    message text,
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by uuid,
    reviewed_at timestamptz
);

CREATE TABLE workspace_companies (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    company_id uuid NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('ACTIVE','SUSPENDED','LEFT')),
    joined_at timestamptz NOT NULL,
    left_at timestamptz,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE workspace_company_permissions (
    workspace_company_id uuid NOT NULL,
    permission_code varchar(120) NOT NULL,
    granted_by uuid NOT NULL,
    granted_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (workspace_company_id, permission_code)
);

CREATE TABLE workspace_memberships (
    id uuid PRIMARY KEY,
    workspace_company_id uuid NOT NULL,
    company_id uuid NOT NULL,
    company_membership_id uuid NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('ACTIVE','REVOKED')),
    assigned_by uuid NOT NULL,
    assigned_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE units (
    id uuid PRIMARY KEY,
    code varchar(30) NOT NULL UNIQUE,
    name varchar(100) NOT NULL,
    allows_fraction boolean NOT NULL,
    is_active boolean NOT NULL DEFAULT true
);

CREATE TABLE locations (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    workspace_id uuid,
    name varchar(150) NOT NULL,
    address text NOT NULL,
    latitude numeric(9,6),
    longitude numeric(10,6),
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE'))
);

CREATE TABLE supplier_products (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    code varchar(80) NOT NULL,
    name varchar(200) NOT NULL,
    description text,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE workspace_products (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    code varchar(80) NOT NULL,
    name varchar(200) NOT NULL,
    unit_id uuid NOT NULL,
    specification jsonb NOT NULL DEFAULT '{}',
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE product_mappings (
    id uuid PRIMARY KEY,
    supplier_product_id uuid NOT NULL,
    workspace_product_id uuid NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','DISABLED')),
    requested_by uuid NOT NULL,
    requested_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    approved_by uuid,
    approved_at timestamptz,
    review_note text
);

CREATE TABLE production_cycles (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    supplier_product_id uuid NOT NULL,
    name varchar(200) NOT NULL,
    production_type varchar(30) NOT NULL CHECK (production_type IN ('CROP','LIVESTOCK','AQUACULTURE','PACKAGING_BATCH')),
    location_id uuid,
    started_on date NOT NULL,
    expected_end_on date,
    ended_on date,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','COMPLETED','CANCELLED')),
    created_by uuid NOT NULL,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE activity_types (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    code varchar(80) NOT NULL,
    name varchar(150) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE activity_type_versions (
    id uuid PRIMARY KEY,
    activity_type_id uuid NOT NULL,
    version_number integer NOT NULL CHECK (version_number > 0),
    field_schema jsonb NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE production_journals (
    id uuid PRIMARY KEY,
    production_cycle_id uuid NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE production_journal_revisions (
    id uuid PRIMARY KEY,
    journal_id uuid NOT NULL,
    revision_number integer NOT NULL CHECK (revision_number > 0),
    activity_type_version_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    recorded_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    data jsonb NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED')),
    is_published boolean NOT NULL DEFAULT false,
    submitted_by uuid NOT NULL,
    reviewed_by uuid,
    reviewed_at timestamptz,
    review_note text,
    amendment_reason text
);

CREATE TABLE supply_orders (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    workspace_product_id uuid NOT NULL,
    code varchar(80) NOT NULL,
    selection_method varchar(20) NOT NULL CHECK (selection_method IN ('DIRECT','BIDDING')),
    shipping_responsibility varchar(25) NOT NULL CHECK (shipping_responsibility IN ('SUPPLIER_ARRANGED','BUYER_PICKUP')),
    requested_quantity numeric(18,3) NOT NULL CHECK (requested_quantity > 0),
    unit_id uuid NOT NULL,
    product_snapshot jsonb NOT NULL,
    bid_deadline timestamptz,
    bidding_closed_at timestamptz,
    delivery_deadline timestamptz,
    status varchar(30) NOT NULL CHECK (status IN ('DRAFT','OPEN_DIRECT','OPEN_FOR_BIDDING','BIDDING_CLOSED','AWARDED','COMPLETED','CANCELLED')),
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at timestamptz,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE supply_invitations (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL,
    supplier_company_id uuid NOT NULL,
    supplier_product_id uuid NOT NULL,
    offered_unit_price numeric(18,2) NOT NULL CHECK (offered_unit_price > 0),
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','REJECTED','CANCELLED','EXPIRED')),
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    responded_at timestamptz
);

CREATE TABLE supply_bids (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL,
    supplier_company_id uuid NOT NULL,
    supplier_product_id uuid NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('SUBMITTED','WITHDRAWN','SELECTED','NOT_SELECTED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    withdrawn_at timestamptz
);

CREATE TABLE supply_bid_revisions (
    id uuid PRIMARY KEY,
    bid_id uuid NOT NULL,
    revision_number integer NOT NULL CHECK (revision_number > 0),
    unit_price numeric(18,2) NOT NULL CHECK (unit_price > 0),
    is_current boolean NOT NULL DEFAULT false,
    submitted_by uuid NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE supply_awards (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL,
    supplier_company_id uuid NOT NULL,
    supplier_product_id uuid NOT NULL,
    bid_id uuid,
    bid_revision_id uuid,
    invitation_id uuid,
    unit_price numeric(18,2) NOT NULL CHECK (unit_price > 0),
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','REVOKED')),
    selected_by uuid NOT NULL,
    selected_at timestamptz NOT NULL,
    revoked_by uuid,
    revoked_at timestamptz,
    revocation_reason text
);

CREATE TABLE batches (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL,
    award_id uuid NOT NULL UNIQUE,
    supplier_company_id uuid NOT NULL,
    supplier_product_id uuid NOT NULL,
    production_cycle_id uuid,
    code varchar(80) NOT NULL,
    prepared_quantity numeric(18,3) CHECK (prepared_quantity > 0),
    unit_id uuid NOT NULL,
    status varchar(30) NOT NULL CHECK (status IN ('PREPARING','READY','ALLOCATED','IN_TRANSIT','RECEIVED','REJECTED_ON_DELIVERY','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ready_at timestamptz,
    cancelled_at timestamptz,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE trips (
    id uuid PRIMARY KEY,
    organizer_company_id uuid NOT NULL,
    pickup_supplier_company_id uuid NOT NULL,
    carrier_company_id uuid,
    code varchar(80) NOT NULL,
    pickup_location_id uuid NOT NULL,
    pickup_snapshot jsonb NOT NULL,
    selection_method varchar(20) NOT NULL CHECK (selection_method IN ('INTERNAL','DIRECT','BIDDING')),
    bid_deadline timestamptz,
    bidding_closed_at timestamptz,
    status varchar(30) NOT NULL CHECK (status IN ('DRAFT','MANIFEST_LOCKED','OPEN_DIRECT','OPEN_FOR_BIDDING','BIDDING_CLOSED','CARRIER_ASSIGNED','IN_TRANSIT','COMPLETED','CANCELLED')),
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at timestamptz,
    completed_at timestamptz,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE trip_stops (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    sequence_number integer NOT NULL CHECK (sequence_number > 0),
    workspace_id uuid NOT NULL,
    destination_location_id uuid,
    destination_snapshot jsonb NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ARRIVED','COMPLETED','CANCELLED')),
    arrived_at timestamptz,
    completed_at timestamptz
);

CREATE TABLE trip_batches (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    pickup_supplier_company_id uuid NOT NULL,
    stop_id uuid NOT NULL,
    batch_id uuid NOT NULL,
    transport_weight_kg numeric(18,3) CHECK (transport_weight_kg > 0),
    status varchar(20) NOT NULL CHECK (status IN ('ALLOCATED','LOADED','DELIVERED','RELEASED')),
    allocated_at timestamptz NOT NULL,
    loaded_at timestamptz,
    unloaded_at timestamptz,
    released_at timestamptz
);

CREATE TABLE transport_invitations (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    transporter_company_id uuid NOT NULL,
    offered_price numeric(18,0) NOT NULL CHECK (offered_price > 0),
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','REJECTED','CANCELLED','EXPIRED')),
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    responded_at timestamptz
);

CREATE TABLE transport_bids (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    transporter_company_id uuid NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('SUBMITTED','WITHDRAWN','SELECTED','NOT_SELECTED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    withdrawn_at timestamptz
);

CREATE TABLE transport_bid_revisions (
    id uuid PRIMARY KEY,
    bid_id uuid NOT NULL,
    revision_number integer NOT NULL CHECK (revision_number > 0),
    trip_price numeric(18,0) NOT NULL CHECK (trip_price > 0),
    is_current boolean NOT NULL DEFAULT false,
    submitted_by uuid NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE transport_awards (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    transporter_company_id uuid NOT NULL,
    bid_id uuid,
    bid_revision_id uuid,
    invitation_id uuid,
    trip_price numeric(18,0) NOT NULL CHECK (trip_price > 0),
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','REVOKED')),
    selected_by uuid NOT NULL,
    selected_at timestamptz NOT NULL,
    revoked_by uuid,
    revoked_at timestamptz,
    revocation_reason text
);

CREATE TABLE vehicles (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    plate_number varchar(30) NOT NULL,
    capacity_kg numeric(18,3) CHECK (capacity_kg > 0),
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','MAINTENANCE','INACTIVE'))
);

CREATE TABLE trip_assignments (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    carrier_company_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    driver_membership_id uuid NOT NULL,
    assigned_by uuid NOT NULL,
    assigned_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ended_at timestamptz
);

CREATE TABLE administrative_areas (
    id uuid PRIMARY KEY,
    boundary_version varchar(50) NOT NULL,
    code varchar(50) NOT NULL,
    name varchar(150) NOT NULL,
    is_active boolean NOT NULL DEFAULT true
);

CREATE TABLE trip_events (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL,
    event_type varchar(40) NOT NULL CHECK (event_type IN ('DEPARTED','PROVINCE_ENTERED','STOP_ARRIVED','DRIVER_CHANGED','COMPLETED')),
    area_id uuid,
    area_name_snapshot varchar(150),
    latitude numeric(9,6),
    longitude numeric(10,6),
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    recorded_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    source_event_id uuid,
    actor_user_id uuid,
    description text
);

CREATE TABLE goods_receipts (
    id uuid PRIMARY KEY,
    batch_id uuid NOT NULL UNIQUE,
    trip_batch_id uuid NOT NULL,
    workspace_id uuid NOT NULL,
    expected_quantity numeric(18,3) NOT NULL CHECK (expected_quantity > 0),
    received_quantity numeric(18,3) NOT NULL,
    unit_id uuid NOT NULL,
    received_by uuid NOT NULL,
    received_at timestamptz NOT NULL,
    note text
);

CREATE TABLE goods_receipt_files (
    receipt_id uuid NOT NULL,
    file_id uuid NOT NULL,
    PRIMARY KEY (receipt_id, file_id)
);

CREATE TABLE inventory_entries (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    workspace_product_id uuid NOT NULL,
    batch_id uuid NOT NULL,
    receipt_id uuid NOT NULL UNIQUE,
    quantity numeric(18,3) NOT NULL CHECK (quantity > 0),
    unit_id uuid NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE files (
    id uuid PRIMARY KEY,
    owner_company_id uuid NOT NULL,
    object_key varchar(700) NOT NULL UNIQUE,
    original_name varchar(255) NOT NULL,
    content_type varchar(120) NOT NULL,
    size_bytes bigint NOT NULL CHECK (size_bytes > 0),
    checksum varchar(128),
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','AVAILABLE','REJECTED','DELETED')),
    uploaded_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    verified_at timestamptz
);

CREATE TABLE journal_revision_files (
    journal_revision_id uuid NOT NULL,
    file_id uuid NOT NULL,
    PRIMARY KEY (journal_revision_id, file_id)
);

CREATE TABLE certificates (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','REVOKED','ARCHIVED')),
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at timestamptz,
    revocation_reason text
);

CREATE TABLE certificate_revisions (
    id uuid PRIMARY KEY,
    certificate_id uuid NOT NULL,
    revision_number integer NOT NULL CHECK (revision_number > 0),
    number varchar(150),
    name varchar(250) NOT NULL,
    issuer varchar(250) NOT NULL,
    scope_description text NOT NULL,
    valid_from date NOT NULL,
    valid_until date,
    file_id uuid NOT NULL,
    review_status varchar(20) NOT NULL CHECK (review_status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED')),
    is_published boolean NOT NULL DEFAULT false,
    submitted_by uuid NOT NULL,
    reviewed_by uuid,
    reviewed_at timestamptz,
    review_note text
);

CREATE TABLE document_extraction_jobs (
    id uuid PRIMARY KEY,
    file_id uuid NOT NULL,
    requested_by uuid NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'QUEUED' CHECK (status IN ('QUEUED','PROCESSING','COMPLETED','FAILED')),
    result jsonb,
    error_code varchar(80),
    attempt_count integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at timestamptz,
    completed_at timestamptz
);

CREATE TABLE batch_certificates (
    batch_id uuid NOT NULL,
    certificate_revision_id uuid NOT NULL,
    linked_by uuid NOT NULL,
    linked_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (batch_id, certificate_revision_id)
);

CREATE TABLE trace_publications (
    id uuid PRIMARY KEY,
    batch_id uuid NOT NULL UNIQUE,
    public_token varchar(100) NOT NULL UNIQUE,
    status varchar(20) NOT NULL CHECK (status IN ('PUBLISHED','SUSPENDED')),
    revision_number integer NOT NULL DEFAULT 1,
    published_by uuid NOT NULL,
    published_at timestamptz NOT NULL,
    history_snapshot jsonb NOT NULL DEFAULT '{}',
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE outbox_events (
    seq_id bigserial PRIMARY KEY,
    event_id uuid NOT NULL UNIQUE,
    aggregate_type varchar(80) NOT NULL,
    aggregate_id uuid NOT NULL,
    topic varchar(120) NOT NULL,
    event_type varchar(120) NOT NULL,
    schema_version integer NOT NULL DEFAULT 1,
    payload jsonb NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','PROCESSING','PUBLISHED','FAILED')),
    attempt_count integer NOT NULL DEFAULT 0,
    available_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until timestamptz,
    published_at timestamptz,
    last_error_code varchar(100)
);

CREATE TABLE processed_events (
    consumer_name varchar(120) NOT NULL,
    event_id uuid NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (consumer_name, event_id)
);

CREATE TABLE idempotency_requests (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    operation varchar(120) NOT NULL,
    idempotency_key varchar(150) NOT NULL,
    request_hash varchar(128) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('PROCESSING','COMPLETED')),
    response_status integer,
    response_body jsonb,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL
);

CREATE TABLE audit_logs (
    id uuid PRIMARY KEY,
    actor_user_id uuid,
    company_id uuid,
    workspace_id uuid,
    action varchar(120) NOT NULL,
    entity_type varchar(80) NOT NULL,
    entity_id uuid,
    details jsonb NOT NULL DEFAULT '{}',
    correlation_id varchar(100),
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE notifications (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    source_event_id uuid NOT NULL,
    type varchar(80) NOT NULL,
    title varchar(200) NOT NULL,
    body text,
    target_type varchar(80),
    target_id uuid,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at timestamptz
);

ALTER TABLE auth_sessions ADD CONSTRAINT auth_sessions_fk_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE auth_sessions ADD CONSTRAINT auth_sessions_fk_replaced_by_session_id FOREIGN KEY (replaced_by_session_id) REFERENCES auth_sessions (id) ON DELETE RESTRICT;

ALTER TABLE companies ADD CONSTRAINT companies_fk_owner_user_id FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE company_memberships ADD CONSTRAINT company_memberships_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE company_memberships ADD CONSTRAINT company_memberships_fk_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE company_join_requests ADD CONSTRAINT company_join_requests_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE company_join_requests ADD CONSTRAINT company_join_requests_fk_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE company_join_requests ADD CONSTRAINT company_join_requests_fk_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE permission_bundle_permissions ADD CONSTRAINT permission_bundle_permissions_fk_bundle_id FOREIGN KEY (bundle_id) REFERENCES permission_bundles (id) ON DELETE RESTRICT;

ALTER TABLE permission_bundle_permissions ADD CONSTRAINT permission_bundle_permissions_fk_permission_code FOREIGN KEY (permission_code) REFERENCES permissions (code) ON DELETE RESTRICT;

ALTER TABLE company_bundles ADD CONSTRAINT company_bundles_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE company_bundles ADD CONSTRAINT company_bundles_fk_bundle_id FOREIGN KEY (bundle_id) REFERENCES permission_bundles (id) ON DELETE RESTRICT;

ALTER TABLE company_bundles ADD CONSTRAINT company_bundles_fk_changed_by FOREIGN KEY (changed_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE system_role_permissions ADD CONSTRAINT system_role_permissions_fk_role_id FOREIGN KEY (role_id) REFERENCES system_roles (id) ON DELETE RESTRICT;

ALTER TABLE system_role_permissions ADD CONSTRAINT system_role_permissions_fk_permission_code FOREIGN KEY (permission_code) REFERENCES permissions (code) ON DELETE RESTRICT;

ALTER TABLE user_system_roles ADD CONSTRAINT user_system_roles_fk_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE user_system_roles ADD CONSTRAINT user_system_roles_fk_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE user_system_roles ADD CONSTRAINT user_system_roles_fk_role_id FOREIGN KEY (role_id) REFERENCES system_roles (id) ON DELETE RESTRICT;

ALTER TABLE company_roles ADD CONSTRAINT company_roles_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE company_roles ADD CONSTRAINT company_roles_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE company_role_permissions ADD CONSTRAINT company_role_permissions_fk_role_id FOREIGN KEY (role_id) REFERENCES company_roles (id) ON DELETE RESTRICT;

ALTER TABLE company_role_permissions ADD CONSTRAINT company_role_permissions_fk_permission_code FOREIGN KEY (permission_code) REFERENCES permissions (code) ON DELETE RESTRICT;

ALTER TABLE company_member_roles ADD CONSTRAINT company_member_roles_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE company_member_roles ADD CONSTRAINT company_member_roles_fk_membership_id FOREIGN KEY (membership_id) REFERENCES company_memberships (id) ON DELETE RESTRICT;

ALTER TABLE company_member_roles ADD CONSTRAINT company_member_roles_fk_role_id FOREIGN KEY (role_id) REFERENCES company_roles (id) ON DELETE RESTRICT;

ALTER TABLE company_member_roles ADD CONSTRAINT company_member_roles_fk_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspace_roles ADD CONSTRAINT workspace_roles_fk_workspace_company_id FOREIGN KEY (workspace_company_id) REFERENCES workspace_companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_roles ADD CONSTRAINT workspace_roles_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspace_role_permissions ADD CONSTRAINT workspace_role_permissions_fk_role_id FOREIGN KEY (role_id) REFERENCES workspace_roles (id) ON DELETE RESTRICT;

ALTER TABLE workspace_role_permissions ADD CONSTRAINT workspace_role_permissions_fk_permission_code FOREIGN KEY (permission_code) REFERENCES permissions (code) ON DELETE RESTRICT;

ALTER TABLE workspace_member_roles ADD CONSTRAINT workspace_member_roles_fk_workspace_company_id FOREIGN KEY (workspace_company_id) REFERENCES workspace_companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_member_roles ADD CONSTRAINT workspace_member_roles_fk_workspace_membership_id FOREIGN KEY (workspace_membership_id) REFERENCES workspace_memberships (id) ON DELETE RESTRICT;

ALTER TABLE workspace_member_roles ADD CONSTRAINT workspace_member_roles_fk_role_id FOREIGN KEY (role_id) REFERENCES workspace_roles (id) ON DELETE RESTRICT;

ALTER TABLE workspace_member_roles ADD CONSTRAINT workspace_member_roles_fk_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspaces ADD CONSTRAINT workspaces_fk_owner_company_id FOREIGN KEY (owner_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE workspaces ADD CONSTRAINT workspaces_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspace_join_requests ADD CONSTRAINT workspace_join_requests_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE workspace_join_requests ADD CONSTRAINT workspace_join_requests_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_join_requests ADD CONSTRAINT workspace_join_requests_fk_requested_by FOREIGN KEY (requested_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspace_join_requests ADD CONSTRAINT workspace_join_requests_fk_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspace_companies ADD CONSTRAINT workspace_companies_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE workspace_companies ADD CONSTRAINT workspace_companies_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_company_permissions ADD CONSTRAINT workspace_company_permissions_fk_workspace_company_id FOREIGN KEY (workspace_company_id) REFERENCES workspace_companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_company_permissions ADD CONSTRAINT workspace_company_permissions_fk_permission_code FOREIGN KEY (permission_code) REFERENCES permissions (code) ON DELETE RESTRICT;

ALTER TABLE workspace_company_permissions ADD CONSTRAINT workspace_company_permissions_fk_granted_by FOREIGN KEY (granted_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_fk_workspace_company_id FOREIGN KEY (workspace_company_id) REFERENCES workspace_companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_fk_company_membership_id FOREIGN KEY (company_membership_id) REFERENCES company_memberships (id) ON DELETE RESTRICT;

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_fk_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE locations ADD CONSTRAINT locations_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE locations ADD CONSTRAINT locations_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE supplier_products ADD CONSTRAINT supplier_products_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE workspace_products ADD CONSTRAINT workspace_products_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE workspace_products ADD CONSTRAINT workspace_products_fk_unit_id FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE RESTRICT;

ALTER TABLE product_mappings ADD CONSTRAINT product_mappings_fk_supplier_product_id FOREIGN KEY (supplier_product_id) REFERENCES supplier_products (id) ON DELETE RESTRICT;

ALTER TABLE product_mappings ADD CONSTRAINT product_mappings_fk_workspace_product_id FOREIGN KEY (workspace_product_id) REFERENCES workspace_products (id) ON DELETE RESTRICT;

ALTER TABLE product_mappings ADD CONSTRAINT product_mappings_fk_requested_by FOREIGN KEY (requested_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_fk_supplier_product_id FOREIGN KEY (supplier_product_id) REFERENCES supplier_products (id) ON DELETE RESTRICT;

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_fk_location_id FOREIGN KEY (location_id) REFERENCES locations (id) ON DELETE RESTRICT;

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE activity_types ADD CONSTRAINT activity_types_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE activity_type_versions ADD CONSTRAINT activity_type_versions_fk_activity_type_id FOREIGN KEY (activity_type_id) REFERENCES activity_types (id) ON DELETE RESTRICT;

ALTER TABLE activity_type_versions ADD CONSTRAINT activity_type_versions_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE production_journals ADD CONSTRAINT production_journals_fk_production_cycle_id FOREIGN KEY (production_cycle_id) REFERENCES production_cycles (id) ON DELETE RESTRICT;

ALTER TABLE production_journals ADD CONSTRAINT production_journals_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE production_journal_revisions ADD CONSTRAINT production_journal_revisions_fk_journal_id FOREIGN KEY (journal_id) REFERENCES production_journals (id) ON DELETE RESTRICT;

ALTER TABLE production_journal_revisions ADD CONSTRAINT production_journal_revisions_fk_activity_type_version_id FOREIGN KEY (activity_type_version_id) REFERENCES activity_type_versions (id) ON DELETE RESTRICT;

ALTER TABLE production_journal_revisions ADD CONSTRAINT production_journal_revisions_fk_submitted_by FOREIGN KEY (submitted_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE production_journal_revisions ADD CONSTRAINT production_journal_revisions_fk_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_fk_workspace_product_id FOREIGN KEY (workspace_product_id) REFERENCES workspace_products (id) ON DELETE RESTRICT;

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_fk_unit_id FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE RESTRICT;

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE supply_invitations ADD CONSTRAINT supply_invitations_fk_order_id FOREIGN KEY (order_id) REFERENCES supply_orders (id) ON DELETE RESTRICT;

ALTER TABLE supply_invitations ADD CONSTRAINT supply_invitations_fk_supplier_company_id FOREIGN KEY (supplier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE supply_invitations ADD CONSTRAINT supply_invitations_fk_supplier_product_id FOREIGN KEY (supplier_product_id) REFERENCES supplier_products (id) ON DELETE RESTRICT;

ALTER TABLE supply_invitations ADD CONSTRAINT supply_invitations_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE supply_bids ADD CONSTRAINT supply_bids_fk_order_id FOREIGN KEY (order_id) REFERENCES supply_orders (id) ON DELETE RESTRICT;

ALTER TABLE supply_bids ADD CONSTRAINT supply_bids_fk_supplier_company_id FOREIGN KEY (supplier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE supply_bids ADD CONSTRAINT supply_bids_fk_supplier_product_id FOREIGN KEY (supplier_product_id) REFERENCES supplier_products (id) ON DELETE RESTRICT;

ALTER TABLE supply_bid_revisions ADD CONSTRAINT supply_bid_revisions_fk_bid_id FOREIGN KEY (bid_id) REFERENCES supply_bids (id) ON DELETE RESTRICT;

ALTER TABLE supply_bid_revisions ADD CONSTRAINT supply_bid_revisions_fk_submitted_by FOREIGN KEY (submitted_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_order_id FOREIGN KEY (order_id) REFERENCES supply_orders (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_supplier_company_id FOREIGN KEY (supplier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_supplier_product_id FOREIGN KEY (supplier_product_id) REFERENCES supplier_products (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_bid_id FOREIGN KEY (bid_id) REFERENCES supply_bids (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_bid_revision_id FOREIGN KEY (bid_revision_id) REFERENCES supply_bid_revisions (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_invitation_id FOREIGN KEY (invitation_id) REFERENCES supply_invitations (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_selected_by FOREIGN KEY (selected_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_revoked_by FOREIGN KEY (revoked_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_fk_order_id FOREIGN KEY (order_id) REFERENCES supply_orders (id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_fk_award_id FOREIGN KEY (award_id) REFERENCES supply_awards (id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_fk_supplier_company_id FOREIGN KEY (supplier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_fk_supplier_product_id FOREIGN KEY (supplier_product_id) REFERENCES supplier_products (id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_fk_production_cycle_id FOREIGN KEY (production_cycle_id) REFERENCES production_cycles (id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_fk_unit_id FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE RESTRICT;

ALTER TABLE trips ADD CONSTRAINT trips_fk_organizer_company_id FOREIGN KEY (organizer_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE trips ADD CONSTRAINT trips_fk_pickup_supplier_company_id FOREIGN KEY (pickup_supplier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE trips ADD CONSTRAINT trips_fk_carrier_company_id FOREIGN KEY (carrier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE trips ADD CONSTRAINT trips_fk_pickup_location_id FOREIGN KEY (pickup_location_id) REFERENCES locations (id) ON DELETE RESTRICT;

ALTER TABLE trips ADD CONSTRAINT trips_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE trip_stops ADD CONSTRAINT trip_stops_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE trip_stops ADD CONSTRAINT trip_stops_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE trip_stops ADD CONSTRAINT trip_stops_fk_destination_location_id FOREIGN KEY (destination_location_id) REFERENCES locations (id) ON DELETE RESTRICT;

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_pickup_supplier_company_id FOREIGN KEY (pickup_supplier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_stop_id FOREIGN KEY (stop_id) REFERENCES trip_stops (id) ON DELETE RESTRICT;

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_batch_id FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT;

ALTER TABLE transport_invitations ADD CONSTRAINT transport_invitations_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE transport_invitations ADD CONSTRAINT transport_invitations_fk_transporter_company_id FOREIGN KEY (transporter_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE transport_invitations ADD CONSTRAINT transport_invitations_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE transport_bids ADD CONSTRAINT transport_bids_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE transport_bids ADD CONSTRAINT transport_bids_fk_transporter_company_id FOREIGN KEY (transporter_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE transport_bid_revisions ADD CONSTRAINT transport_bid_revisions_fk_bid_id FOREIGN KEY (bid_id) REFERENCES transport_bids (id) ON DELETE RESTRICT;

ALTER TABLE transport_bid_revisions ADD CONSTRAINT transport_bid_revisions_fk_submitted_by FOREIGN KEY (submitted_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_transporter_company_id FOREIGN KEY (transporter_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_bid_id FOREIGN KEY (bid_id) REFERENCES transport_bids (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_bid_revision_id FOREIGN KEY (bid_revision_id) REFERENCES transport_bid_revisions (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_invitation_id FOREIGN KEY (invitation_id) REFERENCES transport_invitations (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_selected_by FOREIGN KEY (selected_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_revoked_by FOREIGN KEY (revoked_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE vehicles ADD CONSTRAINT vehicles_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_carrier_company_id FOREIGN KEY (carrier_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_vehicle_id FOREIGN KEY (vehicle_id) REFERENCES vehicles (id) ON DELETE RESTRICT;

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_driver_membership_id FOREIGN KEY (driver_membership_id) REFERENCES company_memberships (id) ON DELETE RESTRICT;

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE trip_events ADD CONSTRAINT trip_events_fk_trip_id FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT;

ALTER TABLE trip_events ADD CONSTRAINT trip_events_fk_area_id FOREIGN KEY (area_id) REFERENCES administrative_areas (id) ON DELETE RESTRICT;

ALTER TABLE trip_events ADD CONSTRAINT trip_events_fk_actor_user_id FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_fk_batch_id FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_fk_trip_batch_id FOREIGN KEY (trip_batch_id) REFERENCES trip_batches (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_fk_unit_id FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_fk_received_by FOREIGN KEY (received_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipt_files ADD CONSTRAINT goods_receipt_files_fk_receipt_id FOREIGN KEY (receipt_id) REFERENCES goods_receipts (id) ON DELETE RESTRICT;

ALTER TABLE goods_receipt_files ADD CONSTRAINT goods_receipt_files_fk_file_id FOREIGN KEY (file_id) REFERENCES files (id) ON DELETE RESTRICT;

ALTER TABLE inventory_entries ADD CONSTRAINT inventory_entries_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE inventory_entries ADD CONSTRAINT inventory_entries_fk_workspace_product_id FOREIGN KEY (workspace_product_id) REFERENCES workspace_products (id) ON DELETE RESTRICT;

ALTER TABLE inventory_entries ADD CONSTRAINT inventory_entries_fk_batch_id FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT;

ALTER TABLE inventory_entries ADD CONSTRAINT inventory_entries_fk_receipt_id FOREIGN KEY (receipt_id) REFERENCES goods_receipts (id) ON DELETE RESTRICT;

ALTER TABLE inventory_entries ADD CONSTRAINT inventory_entries_fk_unit_id FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE RESTRICT;

ALTER TABLE files ADD CONSTRAINT files_fk_owner_company_id FOREIGN KEY (owner_company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE files ADD CONSTRAINT files_fk_uploaded_by FOREIGN KEY (uploaded_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE journal_revision_files ADD CONSTRAINT journal_revision_files_fk_journal_revision_id FOREIGN KEY (journal_revision_id) REFERENCES production_journal_revisions (id) ON DELETE RESTRICT;

ALTER TABLE journal_revision_files ADD CONSTRAINT journal_revision_files_fk_file_id FOREIGN KEY (file_id) REFERENCES files (id) ON DELETE RESTRICT;

ALTER TABLE certificates ADD CONSTRAINT certificates_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE certificates ADD CONSTRAINT certificates_fk_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_fk_certificate_id FOREIGN KEY (certificate_id) REFERENCES certificates (id) ON DELETE RESTRICT;

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_fk_file_id FOREIGN KEY (file_id) REFERENCES files (id) ON DELETE RESTRICT;

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_fk_submitted_by FOREIGN KEY (submitted_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_fk_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE document_extraction_jobs ADD CONSTRAINT document_extraction_jobs_fk_file_id FOREIGN KEY (file_id) REFERENCES files (id) ON DELETE RESTRICT;

ALTER TABLE document_extraction_jobs ADD CONSTRAINT document_extraction_jobs_fk_requested_by FOREIGN KEY (requested_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE batch_certificates ADD CONSTRAINT batch_certificates_fk_batch_id FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT;

ALTER TABLE batch_certificates ADD CONSTRAINT batch_certificates_fk_certificate_revision_id FOREIGN KEY (certificate_revision_id) REFERENCES certificate_revisions (id) ON DELETE RESTRICT;

ALTER TABLE batch_certificates ADD CONSTRAINT batch_certificates_fk_linked_by FOREIGN KEY (linked_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE trace_publications ADD CONSTRAINT trace_publications_fk_batch_id FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT;

ALTER TABLE trace_publications ADD CONSTRAINT trace_publications_fk_published_by FOREIGN KEY (published_by) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE idempotency_requests ADD CONSTRAINT idempotency_requests_fk_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE audit_logs ADD CONSTRAINT audit_logs_fk_actor_user_id FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE audit_logs ADD CONSTRAINT audit_logs_fk_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT;

ALTER TABLE audit_logs ADD CONSTRAINT audit_logs_fk_workspace_id FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE RESTRICT;

ALTER TABLE notifications ADD CONSTRAINT notifications_fk_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE permission_bundles ADD CONSTRAINT permission_bundles_uq_code UNIQUE (code);

ALTER TABLE system_roles ADD CONSTRAINT system_roles_uq_code UNIQUE (code);

ALTER TABLE company_roles ADD CONSTRAINT company_roles_uq_company_id_name UNIQUE (company_id, name);

ALTER TABLE workspace_roles ADD CONSTRAINT workspace_roles_uq_workspace_company_id_name UNIQUE (workspace_company_id, name);

ALTER TABLE workspace_companies ADD CONSTRAINT workspace_companies_uq_workspace_id_company_id UNIQUE (workspace_id, company_id);

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_uq_workspace_company_id_co_09fddc01 UNIQUE (workspace_company_id, company_membership_id);

ALTER TABLE units ADD CONSTRAINT units_uq_code UNIQUE (code);

ALTER TABLE supplier_products ADD CONSTRAINT supplier_products_uq_company_id_code UNIQUE (company_id, code);

ALTER TABLE workspace_products ADD CONSTRAINT workspace_products_uq_workspace_id_code UNIQUE (workspace_id, code);

ALTER TABLE product_mappings ADD CONSTRAINT product_mappings_uq_supplier_product_id_workspac_16db74ea UNIQUE (supplier_product_id, workspace_product_id);

ALTER TABLE activity_types ADD CONSTRAINT activity_types_uq_company_id_code UNIQUE (company_id, code);

ALTER TABLE activity_type_versions ADD CONSTRAINT activity_type_versions_uq_activity_type_id_version_number UNIQUE (activity_type_id, version_number);

ALTER TABLE production_journal_revisions ADD CONSTRAINT production_journal_revisions_uq_journal_id_revision_number UNIQUE (journal_id, revision_number);

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_uq_workspace_id_code UNIQUE (workspace_id, code);

ALTER TABLE supply_bids ADD CONSTRAINT supply_bids_uq_order_id_supplier_company_id UNIQUE (order_id, supplier_company_id);

ALTER TABLE supply_bid_revisions ADD CONSTRAINT supply_bid_revisions_uq_bid_id_revision_number UNIQUE (bid_id, revision_number);

ALTER TABLE batches ADD CONSTRAINT batches_uq_supplier_company_id_code UNIQUE (supplier_company_id, code);

ALTER TABLE trips ADD CONSTRAINT trips_uq_organizer_company_id_code UNIQUE (organizer_company_id, code);

ALTER TABLE trip_stops ADD CONSTRAINT trip_stops_uq_trip_id_sequence_number UNIQUE (trip_id, sequence_number);

ALTER TABLE transport_bids ADD CONSTRAINT transport_bids_uq_trip_id_transporter_company_id UNIQUE (trip_id, transporter_company_id);

ALTER TABLE transport_bid_revisions ADD CONSTRAINT transport_bid_revisions_uq_bid_id_revision_number UNIQUE (bid_id, revision_number);

ALTER TABLE vehicles ADD CONSTRAINT vehicles_uq_company_id_plate_number UNIQUE (company_id, plate_number);

ALTER TABLE administrative_areas ADD CONSTRAINT administrative_areas_uq_boundary_version_code UNIQUE (boundary_version, code);

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_uq_batch_id UNIQUE (batch_id);

ALTER TABLE inventory_entries ADD CONSTRAINT inventory_entries_uq_receipt_id UNIQUE (receipt_id);

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_uq_certificate_id_revision_number UNIQUE (certificate_id, revision_number);

ALTER TABLE trace_publications ADD CONSTRAINT trace_publications_uq_batch_id UNIQUE (batch_id);

ALTER TABLE idempotency_requests ADD CONSTRAINT idempotency_requests_uq_user_id_operation_idempotency_key UNIQUE (user_id, operation, idempotency_key);

ALTER TABLE notifications ADD CONSTRAINT notifications_uq_user_id_source_event_id_type UNIQUE (user_id, source_event_id, type);

ALTER TABLE company_memberships ADD CONSTRAINT company_memberships_uq_id_company_id UNIQUE (id, company_id);

ALTER TABLE company_member_roles ADD CONSTRAINT company_member_roles_fk_membership_id_company_id FOREIGN KEY (membership_id, company_id) REFERENCES company_memberships (id, company_id) ON DELETE RESTRICT;

ALTER TABLE company_roles ADD CONSTRAINT company_roles_uq_id_company_id UNIQUE (id, company_id);

ALTER TABLE company_member_roles ADD CONSTRAINT company_member_roles_fk_role_id_company_id FOREIGN KEY (role_id, company_id) REFERENCES company_roles (id, company_id) ON DELETE RESTRICT;

ALTER TABLE workspace_companies ADD CONSTRAINT workspace_companies_uq_id_company_id UNIQUE (id, company_id);

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_fk_workspace_company_id_company_id FOREIGN KEY (workspace_company_id, company_id) REFERENCES workspace_companies (id, company_id) ON DELETE RESTRICT;

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_fk_company_membership_id_company_id FOREIGN KEY (company_membership_id, company_id) REFERENCES company_memberships (id, company_id) ON DELETE RESTRICT;

ALTER TABLE workspace_memberships ADD CONSTRAINT workspace_memberships_uq_id_workspace_company_id UNIQUE (id, workspace_company_id);

ALTER TABLE workspace_member_roles ADD CONSTRAINT workspace_member_roles_fk_workspace_membership_i_e760b200 FOREIGN KEY (workspace_membership_id, workspace_company_id) REFERENCES workspace_memberships (id, workspace_company_id) ON DELETE RESTRICT;

ALTER TABLE workspace_roles ADD CONSTRAINT workspace_roles_uq_id_workspace_company_id UNIQUE (id, workspace_company_id);

ALTER TABLE workspace_member_roles ADD CONSTRAINT workspace_member_roles_fk_role_id_workspace_company_id FOREIGN KEY (role_id, workspace_company_id) REFERENCES workspace_roles (id, workspace_company_id) ON DELETE RESTRICT;

ALTER TABLE supplier_products ADD CONSTRAINT supplier_products_uq_id_company_id UNIQUE (id, company_id);

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_fk_supplier_product_id_company_id FOREIGN KEY (supplier_product_id, company_id) REFERENCES supplier_products (id, company_id) ON DELETE RESTRICT;

ALTER TABLE workspace_products ADD CONSTRAINT workspace_products_uq_id_workspace_id UNIQUE (id, workspace_id);

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_fk_workspace_product_id_workspace_id FOREIGN KEY (workspace_product_id, workspace_id) REFERENCES workspace_products (id, workspace_id) ON DELETE RESTRICT;

ALTER TABLE supply_invitations ADD CONSTRAINT supply_invitations_fk_supplier_product_id_suppli_1bdb2b50 FOREIGN KEY (supplier_product_id, supplier_company_id) REFERENCES supplier_products (id, company_id) ON DELETE RESTRICT;

ALTER TABLE supply_bids ADD CONSTRAINT supply_bids_fk_supplier_product_id_supplier_company_id FOREIGN KEY (supplier_product_id, supplier_company_id) REFERENCES supplier_products (id, company_id) ON DELETE RESTRICT;

ALTER TABLE supply_bids ADD CONSTRAINT supply_bids_uq_id_order_id_supplier_company_id_s_3d260e35 UNIQUE (id, order_id, supplier_company_id, supplier_product_id);

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_bid_id_order_id_supplier_compan_557ebb60 FOREIGN KEY (bid_id, order_id, supplier_company_id, supplier_product_id) REFERENCES supply_bids (id, order_id, supplier_company_id, supplier_product_id) ON DELETE RESTRICT;

ALTER TABLE supply_bid_revisions ADD CONSTRAINT supply_bid_revisions_uq_id_bid_id UNIQUE (id, bid_id);

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_bid_revision_id_bid_id FOREIGN KEY (bid_revision_id, bid_id) REFERENCES supply_bid_revisions (id, bid_id) ON DELETE RESTRICT;

ALTER TABLE supply_invitations ADD CONSTRAINT supply_invitations_uq_id_order_id_supplier_compa_5b6a7a6b UNIQUE (id, order_id, supplier_company_id, supplier_product_id);

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_fk_invitation_id_order_id_supplier_d549c1fa FOREIGN KEY (invitation_id, order_id, supplier_company_id, supplier_product_id) REFERENCES supply_invitations (id, order_id, supplier_company_id, supplier_product_id) ON DELETE RESTRICT;

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_uq_id_order_id_supplier_company_id_f0217ab1 UNIQUE (id, order_id, supplier_company_id, supplier_product_id);

ALTER TABLE batches ADD CONSTRAINT batches_fk_award_id_order_id_supplier_company_id_365a54af FOREIGN KEY (award_id, order_id, supplier_company_id, supplier_product_id) REFERENCES supply_awards (id, order_id, supplier_company_id, supplier_product_id) ON DELETE RESTRICT;

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_uq_id_company_id_supplier_product_id UNIQUE (id, company_id, supplier_product_id);

ALTER TABLE batches ADD CONSTRAINT batches_fk_production_cycle_id_supplier_company__08861fe3 FOREIGN KEY (production_cycle_id, supplier_company_id, supplier_product_id) REFERENCES production_cycles (id, company_id, supplier_product_id) ON DELETE RESTRICT;

ALTER TABLE locations ADD CONSTRAINT locations_uq_id_company_id UNIQUE (id, company_id);

ALTER TABLE trips ADD CONSTRAINT trips_fk_pickup_location_id_pickup_supplier_company_id FOREIGN KEY (pickup_location_id, pickup_supplier_company_id) REFERENCES locations (id, company_id) ON DELETE RESTRICT;

ALTER TABLE trips ADD CONSTRAINT trips_uq_id_pickup_supplier_company_id UNIQUE (id, pickup_supplier_company_id);

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_trip_id_pickup_supplier_company_id FOREIGN KEY (trip_id, pickup_supplier_company_id) REFERENCES trips (id, pickup_supplier_company_id) ON DELETE RESTRICT;

ALTER TABLE batches ADD CONSTRAINT batches_uq_id_supplier_company_id UNIQUE (id, supplier_company_id);

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_batch_id_pickup_supplier_company_id FOREIGN KEY (batch_id, pickup_supplier_company_id) REFERENCES batches (id, supplier_company_id) ON DELETE RESTRICT;

ALTER TABLE trip_stops ADD CONSTRAINT trip_stops_uq_id_trip_id UNIQUE (id, trip_id);

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_fk_stop_id_trip_id FOREIGN KEY (stop_id, trip_id) REFERENCES trip_stops (id, trip_id) ON DELETE RESTRICT;

ALTER TABLE transport_bids ADD CONSTRAINT transport_bids_uq_id_trip_id_transporter_company_id UNIQUE (id, trip_id, transporter_company_id);

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_bid_id_trip_id_transporter_company_id FOREIGN KEY (bid_id, trip_id, transporter_company_id) REFERENCES transport_bids (id, trip_id, transporter_company_id) ON DELETE RESTRICT;

ALTER TABLE transport_bid_revisions ADD CONSTRAINT transport_bid_revisions_uq_id_bid_id UNIQUE (id, bid_id);

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_bid_revision_id_bid_id FOREIGN KEY (bid_revision_id, bid_id) REFERENCES transport_bid_revisions (id, bid_id) ON DELETE RESTRICT;

ALTER TABLE transport_invitations ADD CONSTRAINT transport_invitations_uq_id_trip_id_transporter_company_id UNIQUE (id, trip_id, transporter_company_id);

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_fk_invitation_id_trip_id_transp_0d56b1e9 FOREIGN KEY (invitation_id, trip_id, transporter_company_id) REFERENCES transport_invitations (id, trip_id, transporter_company_id) ON DELETE RESTRICT;

ALTER TABLE vehicles ADD CONSTRAINT vehicles_uq_id_company_id UNIQUE (id, company_id);

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_vehicle_id_carrier_company_id FOREIGN KEY (vehicle_id, carrier_company_id) REFERENCES vehicles (id, company_id) ON DELETE RESTRICT;

ALTER TABLE trip_assignments ADD CONSTRAINT trip_assignments_fk_driver_membership_id_carrier_company_id FOREIGN KEY (driver_membership_id, carrier_company_id) REFERENCES company_memberships (id, company_id) ON DELETE RESTRICT;

ALTER TABLE trip_batches ADD CONSTRAINT trip_batches_uq_id_batch_id UNIQUE (id, batch_id);

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_fk_trip_batch_id_batch_id FOREIGN KEY (trip_batch_id, batch_id) REFERENCES trip_batches (id, batch_id) ON DELETE RESTRICT;

CREATE UNIQUE INDEX users_puq_lower_email_ ON users (lower(email));

CREATE UNIQUE INDEX companies_puq_tax_code ON companies (tax_code) WHERE tax_code IS NOT NULL;

CREATE UNIQUE INDEX company_memberships_puq_user_id ON company_memberships (user_id) WHERE left_at IS NULL;

CREATE UNIQUE INDEX company_join_requests_puq_company_id_user_id ON company_join_requests (company_id, user_id) WHERE status = 'PENDING';

CREATE UNIQUE INDEX workspace_join_requests_puq_workspace_id_company_id ON workspace_join_requests (workspace_id, company_id) WHERE status = 'PENDING';

CREATE UNIQUE INDEX company_bundles_puq_company_id_bundle_id ON company_bundles (company_id, bundle_id) WHERE disabled_at IS NULL;

CREATE UNIQUE INDEX production_journal_revisions_puq_journal_id ON production_journal_revisions (journal_id) WHERE is_published = true;

CREATE UNIQUE INDEX certificate_revisions_puq_certificate_id ON certificate_revisions (certificate_id) WHERE is_published = true;

CREATE UNIQUE INDEX supply_bid_revisions_puq_bid_id ON supply_bid_revisions (bid_id) WHERE is_current = true;

CREATE UNIQUE INDEX transport_bid_revisions_puq_bid_id ON transport_bid_revisions (bid_id) WHERE is_current = true;

CREATE UNIQUE INDEX supply_invitations_puq_order_id ON supply_invitations (order_id) WHERE status = 'PENDING';

CREATE UNIQUE INDEX transport_invitations_puq_trip_id ON transport_invitations (trip_id) WHERE status = 'PENDING';

CREATE UNIQUE INDEX supply_awards_puq_order_id ON supply_awards (order_id) WHERE status = 'ACTIVE';

CREATE UNIQUE INDEX transport_awards_puq_trip_id ON transport_awards (trip_id) WHERE status = 'ACTIVE';

CREATE UNIQUE INDEX batches_puq_order_id ON batches (order_id) WHERE status <> 'CANCELLED';

CREATE UNIQUE INDEX trip_batches_puq_batch_id ON trip_batches (batch_id) WHERE released_at IS NULL;

CREATE UNIQUE INDEX trip_assignments_puq_trip_id ON trip_assignments (trip_id) WHERE ended_at IS NULL;

CREATE UNIQUE INDEX trip_events_puq_trip_id_source_event_id_event_type ON trip_events (trip_id, source_event_id, event_type) WHERE source_event_id IS NOT NULL;

ALTER TABLE company_memberships ADD CONSTRAINT company_memberships_ck_left_state CHECK ((status = 'LEFT' AND left_at IS NOT NULL) OR (status <> 'LEFT' AND left_at IS NULL));

ALTER TABLE locations ADD CONSTRAINT locations_ck_coordinates CHECK ((latitude IS NULL) = (longitude IS NULL) AND (latitude IS NULL OR latitude BETWEEN -90 AND 90) AND (longitude IS NULL OR longitude BETWEEN -180 AND 180));

ALTER TABLE trip_events ADD CONSTRAINT trip_events_ck_coordinates CHECK ((latitude IS NULL) = (longitude IS NULL) AND (latitude IS NULL OR latitude BETWEEN -90 AND 90) AND (longitude IS NULL OR longitude BETWEEN -180 AND 180));

ALTER TABLE auth_sessions ADD CONSTRAINT auth_sessions_ck_expiry CHECK (expires_at > created_at);

ALTER TABLE production_cycles ADD CONSTRAINT production_cycles_ck_end_date CHECK (ended_on IS NULL OR ended_on >= started_on);

ALTER TABLE production_journal_revisions ADD CONSTRAINT production_journal_revisions_ck_published CHECK (NOT is_published OR status = 'APPROVED');

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_ck_published CHECK (NOT is_published OR review_status = 'APPROVED');

ALTER TABLE certificate_revisions ADD CONSTRAINT certificate_revisions_ck_validity CHECK (valid_until IS NULL OR valid_until >= valid_from);

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_ck_one_source CHECK ((bid_id IS NOT NULL AND bid_revision_id IS NOT NULL AND invitation_id IS NULL) OR (bid_id IS NULL AND bid_revision_id IS NULL AND invitation_id IS NOT NULL));

ALTER TABLE supply_awards ADD CONSTRAINT supply_awards_ck_revocation CHECK ((status = 'ACTIVE' AND revoked_at IS NULL) OR (status = 'REVOKED' AND revoked_at IS NOT NULL AND revoked_by IS NOT NULL AND revocation_reason IS NOT NULL));

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_ck_one_source CHECK ((bid_id IS NOT NULL AND bid_revision_id IS NOT NULL AND invitation_id IS NULL) OR (bid_id IS NULL AND bid_revision_id IS NULL AND invitation_id IS NOT NULL));

ALTER TABLE transport_awards ADD CONSTRAINT transport_awards_ck_revocation CHECK ((status = 'ACTIVE' AND revoked_at IS NULL) OR (status = 'REVOKED' AND revoked_at IS NOT NULL AND revoked_by IS NOT NULL AND revocation_reason IS NOT NULL));

ALTER TABLE goods_receipts ADD CONSTRAINT goods_receipts_ck_quantity CHECK (received_quantity >= 0 AND received_quantity <= expected_quantity);

ALTER TABLE batches ADD CONSTRAINT batches_ck_ready_source CHECK (status IN ('PREPARING','CANCELLED') OR (production_cycle_id IS NOT NULL AND prepared_quantity IS NOT NULL AND prepared_quantity > 0));

ALTER TABLE supply_orders ADD CONSTRAINT supply_orders_ck_bid_deadline CHECK (selection_method <> 'BIDDING' OR bid_deadline IS NOT NULL);

ALTER TABLE trips ADD CONSTRAINT trips_ck_bid_deadline CHECK (selection_method <> 'BIDDING' OR bid_deadline IS NOT NULL);

CREATE INDEX auth_sessions_ix_user_id ON auth_sessions (user_id);

CREATE INDEX auth_sessions_ix_replaced_by_session_id ON auth_sessions (replaced_by_session_id);

CREATE INDEX companies_ix_owner_user_id ON companies (owner_user_id);

CREATE INDEX company_memberships_ix_company_id ON company_memberships (company_id);

CREATE INDEX company_memberships_ix_user_id ON company_memberships (user_id);

CREATE INDEX company_join_requests_ix_company_id ON company_join_requests (company_id);

CREATE INDEX company_join_requests_ix_user_id ON company_join_requests (user_id);

CREATE INDEX permission_bundle_permissions_ix_bundle_id ON permission_bundle_permissions (bundle_id);

CREATE INDEX company_bundles_ix_company_id ON company_bundles (company_id);

CREATE INDEX company_bundles_ix_bundle_id ON company_bundles (bundle_id);

CREATE INDEX system_role_permissions_ix_role_id ON system_role_permissions (role_id);

CREATE INDEX user_system_roles_ix_user_id ON user_system_roles (user_id);

CREATE INDEX user_system_roles_ix_role_id ON user_system_roles (role_id);

CREATE INDEX company_roles_ix_company_id ON company_roles (company_id);

CREATE INDEX company_role_permissions_ix_role_id ON company_role_permissions (role_id);

CREATE INDEX company_member_roles_ix_company_id ON company_member_roles (company_id);

CREATE INDEX company_member_roles_ix_membership_id ON company_member_roles (membership_id);

CREATE INDEX company_member_roles_ix_role_id ON company_member_roles (role_id);

CREATE INDEX workspace_roles_ix_workspace_company_id ON workspace_roles (workspace_company_id);

CREATE INDEX workspace_role_permissions_ix_role_id ON workspace_role_permissions (role_id);

CREATE INDEX workspace_member_roles_ix_workspace_company_id ON workspace_member_roles (workspace_company_id);

CREATE INDEX workspace_member_roles_ix_workspace_membership_id ON workspace_member_roles (workspace_membership_id);

CREATE INDEX workspace_member_roles_ix_role_id ON workspace_member_roles (role_id);

CREATE INDEX workspaces_ix_owner_company_id ON workspaces (owner_company_id);

CREATE INDEX workspace_join_requests_ix_workspace_id ON workspace_join_requests (workspace_id);

CREATE INDEX workspace_join_requests_ix_company_id ON workspace_join_requests (company_id);

CREATE INDEX workspace_companies_ix_workspace_id ON workspace_companies (workspace_id);

CREATE INDEX workspace_companies_ix_company_id ON workspace_companies (company_id);

CREATE INDEX workspace_company_permissions_ix_workspace_company_id ON workspace_company_permissions (workspace_company_id);

CREATE INDEX workspace_memberships_ix_workspace_company_id ON workspace_memberships (workspace_company_id);

CREATE INDEX workspace_memberships_ix_company_id ON workspace_memberships (company_id);

CREATE INDEX workspace_memberships_ix_company_membership_id ON workspace_memberships (company_membership_id);

CREATE INDEX locations_ix_company_id ON locations (company_id);

CREATE INDEX locations_ix_workspace_id ON locations (workspace_id);

CREATE INDEX supplier_products_ix_company_id ON supplier_products (company_id);

CREATE INDEX workspace_products_ix_workspace_id ON workspace_products (workspace_id);

CREATE INDEX workspace_products_ix_unit_id ON workspace_products (unit_id);

CREATE INDEX product_mappings_ix_supplier_product_id ON product_mappings (supplier_product_id);

CREATE INDEX product_mappings_ix_workspace_product_id ON product_mappings (workspace_product_id);

CREATE INDEX production_cycles_ix_company_id ON production_cycles (company_id);

CREATE INDEX production_cycles_ix_supplier_product_id ON production_cycles (supplier_product_id);

CREATE INDEX production_cycles_ix_location_id ON production_cycles (location_id);

CREATE INDEX activity_types_ix_company_id ON activity_types (company_id);

CREATE INDEX activity_type_versions_ix_activity_type_id ON activity_type_versions (activity_type_id);

CREATE INDEX production_journals_ix_production_cycle_id ON production_journals (production_cycle_id);

CREATE INDEX production_journal_revisions_ix_journal_id ON production_journal_revisions (journal_id);

CREATE INDEX production_journal_revisions_ix_activity_type_version_id ON production_journal_revisions (activity_type_version_id);

CREATE INDEX supply_orders_ix_workspace_id ON supply_orders (workspace_id);

CREATE INDEX supply_orders_ix_workspace_product_id ON supply_orders (workspace_product_id);

CREATE INDEX supply_orders_ix_unit_id ON supply_orders (unit_id);

CREATE INDEX supply_invitations_ix_order_id ON supply_invitations (order_id);

CREATE INDEX supply_invitations_ix_supplier_company_id ON supply_invitations (supplier_company_id);

CREATE INDEX supply_invitations_ix_supplier_product_id ON supply_invitations (supplier_product_id);

CREATE INDEX supply_bids_ix_order_id ON supply_bids (order_id);

CREATE INDEX supply_bids_ix_supplier_company_id ON supply_bids (supplier_company_id);

CREATE INDEX supply_bids_ix_supplier_product_id ON supply_bids (supplier_product_id);

CREATE INDEX supply_bid_revisions_ix_bid_id ON supply_bid_revisions (bid_id);

CREATE INDEX supply_awards_ix_order_id ON supply_awards (order_id);

CREATE INDEX supply_awards_ix_supplier_company_id ON supply_awards (supplier_company_id);

CREATE INDEX supply_awards_ix_supplier_product_id ON supply_awards (supplier_product_id);

CREATE INDEX supply_awards_ix_bid_id ON supply_awards (bid_id);

CREATE INDEX supply_awards_ix_bid_revision_id ON supply_awards (bid_revision_id);

CREATE INDEX supply_awards_ix_invitation_id ON supply_awards (invitation_id);

CREATE INDEX batches_ix_order_id ON batches (order_id);

CREATE INDEX batches_ix_award_id ON batches (award_id);

CREATE INDEX batches_ix_supplier_company_id ON batches (supplier_company_id);

CREATE INDEX batches_ix_supplier_product_id ON batches (supplier_product_id);

CREATE INDEX batches_ix_production_cycle_id ON batches (production_cycle_id);

CREATE INDEX batches_ix_unit_id ON batches (unit_id);

CREATE INDEX trips_ix_organizer_company_id ON trips (organizer_company_id);

CREATE INDEX trips_ix_pickup_supplier_company_id ON trips (pickup_supplier_company_id);

CREATE INDEX trips_ix_carrier_company_id ON trips (carrier_company_id);

CREATE INDEX trips_ix_pickup_location_id ON trips (pickup_location_id);

CREATE INDEX trip_stops_ix_trip_id ON trip_stops (trip_id);

CREATE INDEX trip_stops_ix_workspace_id ON trip_stops (workspace_id);

CREATE INDEX trip_stops_ix_destination_location_id ON trip_stops (destination_location_id);

CREATE INDEX trip_batches_ix_trip_id ON trip_batches (trip_id);

CREATE INDEX trip_batches_ix_pickup_supplier_company_id ON trip_batches (pickup_supplier_company_id);

CREATE INDEX trip_batches_ix_stop_id ON trip_batches (stop_id);

CREATE INDEX trip_batches_ix_batch_id ON trip_batches (batch_id);

CREATE INDEX transport_invitations_ix_trip_id ON transport_invitations (trip_id);

CREATE INDEX transport_invitations_ix_transporter_company_id ON transport_invitations (transporter_company_id);

CREATE INDEX transport_bids_ix_trip_id ON transport_bids (trip_id);

CREATE INDEX transport_bids_ix_transporter_company_id ON transport_bids (transporter_company_id);

CREATE INDEX transport_bid_revisions_ix_bid_id ON transport_bid_revisions (bid_id);

CREATE INDEX transport_awards_ix_trip_id ON transport_awards (trip_id);

CREATE INDEX transport_awards_ix_transporter_company_id ON transport_awards (transporter_company_id);

CREATE INDEX transport_awards_ix_bid_id ON transport_awards (bid_id);

CREATE INDEX transport_awards_ix_bid_revision_id ON transport_awards (bid_revision_id);

CREATE INDEX transport_awards_ix_invitation_id ON transport_awards (invitation_id);

CREATE INDEX vehicles_ix_company_id ON vehicles (company_id);

CREATE INDEX trip_assignments_ix_trip_id ON trip_assignments (trip_id);

CREATE INDEX trip_assignments_ix_carrier_company_id ON trip_assignments (carrier_company_id);

CREATE INDEX trip_assignments_ix_vehicle_id ON trip_assignments (vehicle_id);

CREATE INDEX trip_assignments_ix_driver_membership_id ON trip_assignments (driver_membership_id);

CREATE INDEX trip_events_ix_trip_id ON trip_events (trip_id);

CREATE INDEX trip_events_ix_area_id ON trip_events (area_id);

CREATE INDEX trip_events_ix_actor_user_id ON trip_events (actor_user_id);

CREATE INDEX goods_receipts_ix_batch_id ON goods_receipts (batch_id);

CREATE INDEX goods_receipts_ix_trip_batch_id ON goods_receipts (trip_batch_id);

CREATE INDEX goods_receipts_ix_workspace_id ON goods_receipts (workspace_id);

CREATE INDEX goods_receipts_ix_unit_id ON goods_receipts (unit_id);

CREATE INDEX goods_receipt_files_ix_receipt_id ON goods_receipt_files (receipt_id);

CREATE INDEX goods_receipt_files_ix_file_id ON goods_receipt_files (file_id);

CREATE INDEX inventory_entries_ix_workspace_id ON inventory_entries (workspace_id);

CREATE INDEX inventory_entries_ix_workspace_product_id ON inventory_entries (workspace_product_id);

CREATE INDEX inventory_entries_ix_batch_id ON inventory_entries (batch_id);

CREATE INDEX inventory_entries_ix_receipt_id ON inventory_entries (receipt_id);

CREATE INDEX inventory_entries_ix_unit_id ON inventory_entries (unit_id);

CREATE INDEX files_ix_owner_company_id ON files (owner_company_id);

CREATE INDEX journal_revision_files_ix_journal_revision_id ON journal_revision_files (journal_revision_id);

CREATE INDEX journal_revision_files_ix_file_id ON journal_revision_files (file_id);

CREATE INDEX certificates_ix_company_id ON certificates (company_id);

CREATE INDEX certificate_revisions_ix_certificate_id ON certificate_revisions (certificate_id);

CREATE INDEX certificate_revisions_ix_file_id ON certificate_revisions (file_id);

CREATE INDEX document_extraction_jobs_ix_file_id ON document_extraction_jobs (file_id);

CREATE INDEX batch_certificates_ix_batch_id ON batch_certificates (batch_id);

CREATE INDEX batch_certificates_ix_certificate_revision_id ON batch_certificates (certificate_revision_id);

CREATE INDEX trace_publications_ix_batch_id ON trace_publications (batch_id);

CREATE INDEX outbox_events_ix_seq_id ON outbox_events (seq_id);

CREATE INDEX idempotency_requests_ix_user_id ON idempotency_requests (user_id);

CREATE INDEX audit_logs_ix_actor_user_id ON audit_logs (actor_user_id);

CREATE INDEX audit_logs_ix_company_id ON audit_logs (company_id);

CREATE INDEX audit_logs_ix_workspace_id ON audit_logs (workspace_id);

CREATE INDEX audit_logs_ix_correlation_id ON audit_logs (correlation_id);

CREATE INDEX notifications_ix_user_id ON notifications (user_id);

CREATE INDEX supply_orders_ix_workspace_id_status_created_at ON supply_orders (workspace_id, status, created_at);

CREATE INDEX batches_ix_supplier_company_id_status ON batches (supplier_company_id, status);

CREATE INDEX trips_ix_organizer_company_id_status_created_at ON trips (organizer_company_id, status, created_at);

CREATE INDEX trips_ix_carrier_company_id_status ON trips (carrier_company_id, status);

CREATE INDEX trip_events_ix_trip_id_occurred_at_id ON trip_events (trip_id, occurred_at, id);

CREATE INDEX inventory_entries_ix_workspace_id_workspace_prod_201d9c36 ON inventory_entries (workspace_id, workspace_product_id, unit_id, recorded_at);

CREATE INDEX company_memberships_ix_company_id_status ON company_memberships (company_id, status);

CREATE INDEX notifications_ix_user_id_created_at ON notifications (user_id, created_at);

CREATE INDEX outbox_events_ix_available_at_seq_id ON outbox_events (available_at, seq_id) WHERE status IN ('PENDING','PROCESSING');

CREATE FUNCTION reject_receipt_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Confirmed receipts cannot be updated or deleted' USING ERRCODE='23514'; END;
$$;
CREATE TRIGGER immutable_goods_receipts BEFORE UPDATE OR DELETE ON goods_receipts FOR EACH ROW EXECUTE FUNCTION reject_receipt_mutation();
CREATE FUNCTION validate_batch_ready() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE expected numeric(18,3); expected_unit uuid;
BEGIN
 SELECT requested_quantity,unit_id INTO expected,expected_unit FROM supply_orders WHERE id=NEW.order_id;
 IF NEW.unit_id IS DISTINCT FROM expected_unit THEN RAISE EXCEPTION 'Batch unit differs from order' USING ERRCODE='23514'; END IF;
 IF NEW.status NOT IN ('PREPARING','CANCELLED') AND NEW.prepared_quantity IS DISTINCT FROM expected THEN
  RAISE EXCEPTION 'Prepared quantity must equal order quantity' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER batch_ready_guard BEFORE INSERT OR UPDATE ON batches FOR EACH ROW EXECUTE FUNCTION validate_batch_ready();
CREATE FUNCTION validate_trip_batch_scope() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target_workspace uuid; order_workspace uuid; stop_trip uuid;
BEGIN
 SELECT workspace_id,trip_id INTO target_workspace,stop_trip FROM trip_stops WHERE id=NEW.stop_id;
 SELECT o.workspace_id INTO order_workspace FROM batches b JOIN supply_orders o ON o.id=b.order_id WHERE b.id=NEW.batch_id;
 IF target_workspace IS DISTINCT FROM order_workspace OR stop_trip IS DISTINCT FROM NEW.trip_id THEN
  RAISE EXCEPTION 'Cargo destination does not belong to order workspace/trip' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER trip_batch_scope_guard BEFORE INSERT OR UPDATE ON trip_batches FOR EACH ROW EXECUTE FUNCTION validate_trip_batch_scope();
CREATE FUNCTION validate_receipt_integrity() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE expected_workspace uuid; expected_unit uuid; expected_qty numeric(18,3);
BEGIN
 SELECT o.workspace_id,b.unit_id,b.prepared_quantity INTO expected_workspace,expected_unit,expected_qty FROM batches b JOIN supply_orders o ON o.id=b.order_id WHERE b.id=NEW.batch_id;
 IF NEW.workspace_id IS DISTINCT FROM expected_workspace OR NEW.unit_id IS DISTINCT FROM expected_unit OR NEW.expected_quantity IS DISTINCT FROM expected_qty THEN
  RAISE EXCEPTION 'Receipt does not match batch workspace/unit/quantity' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER receipt_scope_guard BEFORE INSERT ON goods_receipts FOR EACH ROW EXECUTE FUNCTION validate_receipt_integrity();
CREATE FUNCTION validate_receipt_pod() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM goods_receipt_files rf JOIN files f ON f.id=rf.file_id JOIN workspaces w ON w.id=NEW.workspace_id WHERE rf.receipt_id=NEW.id AND f.status='AVAILABLE' AND f.content_type LIKE 'image/%' AND f.owner_company_id=w.owner_company_id) THEN
  RAISE EXCEPTION 'Receipt requires an available recipient-owned POD image' USING ERRCODE='23514'; END IF;
 RETURN NULL;
END; $$;
CREATE CONSTRAINT TRIGGER receipt_pod_guard AFTER INSERT ON goods_receipts DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION validate_receipt_pod();
CREATE FUNCTION validate_inventory_receipt() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE receipt goods_receipts%ROWTYPE; product uuid;
BEGIN
 SELECT * INTO receipt FROM goods_receipts WHERE id=NEW.receipt_id;
 SELECT o.workspace_product_id INTO product FROM batches b JOIN supply_orders o ON o.id=b.order_id WHERE b.id=receipt.batch_id;
 IF NEW.workspace_id IS DISTINCT FROM receipt.workspace_id OR NEW.batch_id IS DISTINCT FROM receipt.batch_id OR NEW.unit_id IS DISTINCT FROM receipt.unit_id OR NEW.quantity IS DISTINCT FROM receipt.received_quantity OR NEW.workspace_product_id IS DISTINCT FROM product THEN
  RAISE EXCEPTION 'Inventory entry differs from receipt' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER inventory_receipt_guard BEFORE INSERT OR UPDATE ON inventory_entries FOR EACH ROW EXECUTE FUNCTION validate_inventory_receipt();


-- Internal xid8 stamp allows initial POD inserts only in the receipt-creation transaction.
ALTER TABLE goods_receipts ADD COLUMN creation_transaction_id xid8 NOT NULL DEFAULT pg_current_xact_id();
CREATE FUNCTION guard_confirmed_receipt_files() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE original_transaction xid8;
BEGIN
 IF TG_OP <> 'INSERT' THEN
  RAISE EXCEPTION 'Confirmed receipt attachments cannot be changed or removed' USING ERRCODE='23514';
 END IF;
 SELECT creation_transaction_id INTO original_transaction FROM goods_receipts WHERE id=NEW.receipt_id;
 IF original_transaction IS DISTINCT FROM pg_current_xact_id() THEN
  RAISE EXCEPTION 'Attachments must be inserted in the original receipt transaction' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER immutable_receipt_files BEFORE INSERT OR UPDATE OR DELETE ON goods_receipt_files FOR EACH ROW EXECUTE FUNCTION guard_confirmed_receipt_files();
