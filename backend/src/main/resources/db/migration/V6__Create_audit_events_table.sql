CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    actor_id UUID REFERENCES users(id) ON DELETE SET NULL,
    action VARCHAR(64) NOT NULL,
    resource_type VARCHAR(64) NOT NULL,
    resource_id UUID,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_audit_events_actor_occurred_at
    ON audit_events (actor_id, occurred_at DESC);
CREATE INDEX idx_audit_events_action_occurred_at
    ON audit_events (action, occurred_at DESC);
CREATE INDEX idx_audit_events_resource
    ON audit_events (resource_type, resource_id, occurred_at DESC);
