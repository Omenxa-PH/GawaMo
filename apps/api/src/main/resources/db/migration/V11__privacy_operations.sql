ALTER TABLE identity.user_roles DROP CONSTRAINT user_roles_role_check;
ALTER TABLE identity.user_roles ADD CONSTRAINT user_roles_role_check
    CHECK (role IN ('CUSTOMER','PROVIDER','ADMIN_VERIFIER','ADMIN_OPS','ADMIN_SUPPORT','ADMIN_AUDITOR','ADMIN_PRIVACY'));

ALTER TABLE identity.privacy_requests
    ADD COLUMN assignee_user_id uuid REFERENCES identity.users CHECK (assignee_user_id<>user_id),
    ADD COLUMN outcome text,
    ADD COLUMN resolution_reason text CHECK (length(btrim(resolution_reason)) BETWEEN 1 AND 500),
    ADD CONSTRAINT privacy_assignment CHECK ((status='OPEN')=(assignee_user_id IS NULL)),
    ADD CONSTRAINT privacy_resolution CHECK (
        (status='RESOLVED')=(resolved_at IS NOT NULL) AND
        (status='RESOLVED')=(outcome IS NOT NULL) AND
        (status='RESOLVED')=(resolution_reason IS NOT NULL)),
    ADD CONSTRAINT privacy_disposition CHECK (outcome='REFUSED' OR
        (kind IN ('ACCESS','CORRECTION') AND outcome='HANDOFF') OR
        (kind='DELETION' AND outcome='PRESERVED') OR
        (kind='DEACTIVATION' AND outcome='DEACTIVATED'));
CREATE INDEX privacy_assigned ON identity.privacy_requests(assignee_user_id,created_at,id) WHERE status='IN_REVIEW';
GRANT UPDATE(status,assignee_user_id,outcome,resolution_reason,resolved_at,updated_at,version)
    ON identity.privacy_requests TO gawamo_runtime;

CREATE VIEW providers.work_owners AS SELECT id AS provider_id,user_id FROM providers.profiles;
CREATE VIEW payments.cash_clearance AS SELECT booking_id,status FROM payments.cash_records;
CREATE VIEW booking.deactivation_blocks AS
    SELECT customer_user_id AS user_id FROM booking.job_requests WHERE status='OPEN'
    UNION ALL
    SELECT owner.user_id FROM booking.quotes quote JOIN providers.work_owners owner USING(provider_id)
        WHERE quote.status='SUBMITTED'
    UNION ALL
    SELECT party.user_id FROM booking.bookings job JOIN providers.work_owners owner USING(provider_id)
        LEFT JOIN payments.cash_clearance cash ON cash.booking_id=job.id
        CROSS JOIN LATERAL (VALUES (job.customer_user_id),(owner.user_id)) party(user_id)
        WHERE job.hold_flag OR job.status IN ('PENDING','CONFIRMED','IN_PROGRESS','COMPLETION_REQUESTED')
            OR cash.status IN ('CASH_DUE','CASH_REPORTED','CASH_DISPUTED')
            OR (job.status='COMPLETED' AND cash.status IS DISTINCT FROM 'CASH_CONFIRMED');
GRANT SELECT ON booking.deactivation_blocks TO gawamo_runtime;