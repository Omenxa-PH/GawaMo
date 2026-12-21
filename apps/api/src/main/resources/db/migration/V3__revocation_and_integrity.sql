-- Disablement must permanently invalidate credentials even if the account is later re-enabled.
CREATE FUNCTION identity.revoke_on_disable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status='DISABLED' AND OLD.status IS DISTINCT FROM NEW.status THEN
        UPDATE identity.sessions SET revoked_at=now(),updated_at=now(),version=version+1
          WHERE user_id=NEW.id AND revoked_at IS NULL;
        UPDATE identity.one_time_tokens SET consumed_at=now()
          WHERE user_id=NEW.id AND consumed_at IS NULL;
        DELETE FROM identity.mail_delivery WHERE id IN
          (SELECT id FROM identity.one_time_tokens WHERE user_id=NEW.id);
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER revoke_disabled AFTER UPDATE OF status ON identity.users
    FOR EACH ROW EXECUTE FUNCTION identity.revoke_on_disable();

CREATE FUNCTION providers.only_draft_documents() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT FROM providers.applications WHERE id=NEW.application_id AND status='DRAFT' FOR UPDATE)
        OR NEW.review_status<>'PENDING' THEN
        RAISE EXCEPTION 'expected a draft and unreviewed document';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER evidence_on_draft BEFORE INSERT ON providers.verification_documents
    FOR EACH ROW EXECUTE FUNCTION providers.only_draft_documents();

-- The HTTP process cannot grant staff roles, replace a factor, or rewrite audit history.
REVOKE UPDATE ON identity.users FROM gawamo_runtime;
GRANT UPDATE(display_name,password_hash,status,email_verified_at,updated_at,version) ON identity.users TO gawamo_runtime;
