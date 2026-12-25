-- Buyer profiles and verification requests (ATC-007, ER diagram area 01; owned by the accounts module).

-- What a buyer or trader tells about themselves. The name of the person is in users.full_name.
CREATE TABLE buyer_profiles
(
    user_id       BIGINT      NOT NULL,
    business_name VARCHAR(100),
    district_id   SMALLINT    NOT NULL,
    contact_phone VARCHAR(12),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT buyer_profiles_pk PRIMARY KEY (user_id),
    CONSTRAINT buyer_profiles_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT buyer_profiles_district_fk FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT buyer_profiles_phone_check CHECK (contact_phone ~ '^\+94[0-9]{9}$')
);

-- A user asks to be verified in one role, and an administrator decides (ATC-090, ATC-091).
-- PENDING -> APPROVED or REJECTED (with a reason). APPROVED -> REMOVED when an administrator takes
-- it back, or when the user changes the name that was verified. Old rows stay as history; the newest
-- row of a user and role is the state now. No row = never asked.
CREATE TABLE verification_requests
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id      BIGINT      NOT NULL,
    role_id      SMALLINT    NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reason       VARCHAR(500),
    requested_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_at   TIMESTAMPTZ,
    decided_by   BIGINT,
    CONSTRAINT verification_requests_pk PRIMARY KEY (id),
    CONSTRAINT verification_requests_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT verification_requests_role_fk FOREIGN KEY (role_id) REFERENCES roles (id),
    CONSTRAINT verification_requests_decided_by_fk FOREIGN KEY (decided_by) REFERENCES users (id),
    CONSTRAINT verification_requests_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'REMOVED')),
    CONSTRAINT verification_requests_decided_check CHECK ((status = 'PENDING') = (decided_at IS NULL)),
    CONSTRAINT verification_requests_reason_check CHECK (status <> 'REJECTED' OR reason IS NOT NULL)
);

-- One open or approved request per user and role, also when two are sent at the same moment.
CREATE UNIQUE INDEX verification_requests_current_uk ON verification_requests (user_id, role_id)
    WHERE status IN ('PENDING', 'APPROVED');

-- For the newest request of a user and role
CREATE INDEX verification_requests_user_role_idx ON verification_requests (user_id, role_id, id);
