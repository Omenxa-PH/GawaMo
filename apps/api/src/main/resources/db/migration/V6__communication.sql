CREATE TABLE messaging.conversations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id uuid REFERENCES booking.bookings,
    request_id uuid REFERENCES booking.job_requests,
    customer_user_id uuid NOT NULL REFERENCES identity.users,
    provider_id uuid NOT NULL REFERENCES providers.profiles,
    provider_user_id uuid NOT NULL REFERENCES identity.users,
    last_message_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    CHECK ((booking_id IS NULL) <> (request_id IS NULL)),
    CHECK (customer_user_id <> provider_user_id)
);
CREATE UNIQUE INDEX one_booking_thread ON messaging.conversations(booking_id) WHERE booking_id IS NOT NULL;
CREATE UNIQUE INDEX one_quote_thread ON messaging.conversations(request_id,provider_id) WHERE request_id IS NOT NULL;
CREATE INDEX customer_threads ON messaging.conversations(customer_user_id,coalesce(last_message_at,created_at) DESC,id DESC);
CREATE INDEX provider_threads ON messaging.conversations(provider_user_id,coalesce(last_message_at,created_at) DESC,id DESC);

CREATE TABLE messaging.messages (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id uuid NOT NULL REFERENCES messaging.conversations,
    sender_user_id uuid NOT NULL REFERENCES identity.users,
    sender_display_name text NOT NULL,
    body text NOT NULL CHECK (length(btrim(body)) BETWEEN 1 AND 2000),
    client_message_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    UNIQUE(conversation_id,id), UNIQUE(conversation_id,sender_user_id,client_message_id)
);
CREATE INDEX thread_history ON messaging.messages(conversation_id,created_at DESC,id DESC);

CREATE TABLE messaging.conversation_reads (
    conversation_id uuid NOT NULL REFERENCES messaging.conversations,
    user_id uuid NOT NULL REFERENCES identity.users,
    last_read_message_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(conversation_id,user_id),
    FOREIGN KEY(conversation_id,last_read_message_id) REFERENCES messaging.messages(conversation_id,id)
);

CREATE TABLE messaging.contact_pairs (
    first_user_id uuid NOT NULL REFERENCES identity.users,
    second_user_id uuid NOT NULL REFERENCES identity.users,
    first_blocked boolean NOT NULL DEFAULT false,
    second_blocked boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(first_user_id,second_user_id), CHECK(first_user_id < second_user_id)
);

CREATE TABLE messaging.message_reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id uuid NOT NULL REFERENCES messaging.conversations,
    reporter_user_id uuid NOT NULL REFERENCES identity.users,
    message_id uuid NOT NULL,
    reason text NOT NULL CHECK (length(btrim(reason)) BETWEEN 1 AND 500),
    assignee_user_id uuid REFERENCES identity.users,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    UNIQUE(reporter_user_id,message_id),
    FOREIGN KEY(conversation_id,message_id) REFERENCES messaging.messages(conversation_id,id)
);
CREATE INDEX report_page ON messaging.message_reports(created_at DESC,id DESC);

CREATE TABLE messaging.notifications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES identity.users,
    type text NOT NULL,
    resource_type text NOT NULL CHECK (resource_type IN ('BOOKING','PROVIDER_BOOKING','REQUEST','PROVIDER_REQUEST','CONVERSATION','APPLICATION')),
    resource_id uuid NOT NULL,
    event_id uuid NOT NULL REFERENCES messaging.outbox(event_id),
    read_at timestamptz,
    created_at timestamptz NOT NULL,
    UNIQUE(user_id,event_id,type)
);
CREATE INDEX notification_page ON messaging.notifications(user_id,created_at DESC,id DESC);
CREATE INDEX unread_notifications ON messaging.notifications(user_id,created_at DESC,id DESC) WHERE read_at IS NULL;

CREATE TABLE messaging.delivery_receipts (
    event_id uuid NOT NULL REFERENCES messaging.outbox(event_id),
    channel text NOT NULL CHECK (channel IN ('IN_APP','LOCAL_MAIL')),
    recipient_ref uuid NOT NULL REFERENCES identity.users,
    status text NOT NULL CHECK (status IN ('QUEUED','SENT','FAILED')),
    attempts int NOT NULL CHECK (attempts > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(event_id,channel,recipient_ref)
);
ALTER TABLE messaging.outbox ADD CONSTRAINT message_event_ids CHECK (
    event_type <> 'MessageSent' OR payload_json = jsonb_build_object('messageId',aggregate_id)
);

GRANT SELECT,INSERT ON messaging.conversations,messaging.messages,messaging.conversation_reads,
    messaging.contact_pairs,messaging.message_reports,messaging.notifications,messaging.delivery_receipts TO gawamo_runtime;
GRANT UPDATE(last_message_at) ON messaging.conversations TO gawamo_runtime;
GRANT UPDATE(last_read_message_id) ON messaging.conversation_reads TO gawamo_runtime;
GRANT UPDATE(first_blocked,second_blocked) ON messaging.contact_pairs TO gawamo_runtime;
GRANT UPDATE(assignee_user_id) ON messaging.message_reports TO gawamo_runtime;
GRANT UPDATE(read_at) ON messaging.notifications TO gawamo_runtime;
GRANT UPDATE(status,attempts) ON messaging.delivery_receipts TO gawamo_runtime;