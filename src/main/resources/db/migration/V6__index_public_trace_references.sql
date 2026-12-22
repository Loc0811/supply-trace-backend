-- Public name/certificate invalidation uses containment on the explicit snapshot reference allowlist.
CREATE INDEX trace_publications_ix_history_references
    ON trace_publications USING gin(history_snapshot jsonb_path_ops);
CREATE INDEX notifications_ix_user_unread_created
    ON notifications(user_id, created_at DESC, id) WHERE read_at IS NULL;
