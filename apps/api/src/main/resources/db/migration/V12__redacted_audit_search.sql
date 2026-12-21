CREATE VIEW operations.audit_search AS
    SELECT id, occurred_at, action, target_type, target_id FROM operations.audit_log;
GRANT SELECT ON operations.audit_search TO gawamo_runtime;

CREATE INDEX audit_chronology ON operations.audit_log(occurred_at DESC, id DESC);
CREATE INDEX audit_by_target ON operations.audit_log(target_id, occurred_at DESC, id DESC);
CREATE INDEX audit_by_action ON operations.audit_log(action, occurred_at DESC, id DESC);