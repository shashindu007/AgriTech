-- Agro-dealer and agricultural officer sign-up (ATC-008, ER diagram area 01; owned by the accounts module).
-- These users get their role only when an administrator approves the request (verification_requests).

CREATE TABLE dealer_profiles
(
    user_id             BIGINT       NOT NULL,
    business_name       VARCHAR(100) NOT NULL,
    registration_number VARCHAR(50)  NOT NULL,
    district_id         SMALLINT     NOT NULL,
    contact_phone       VARCHAR(12),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT dealer_profiles_pk PRIMARY KEY (user_id),
    CONSTRAINT dealer_profiles_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT dealer_profiles_district_fk FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT dealer_profiles_phone_check CHECK (contact_phone ~ '^\+94[0-9]{9}$')
);

-- The service area is a district, and optionally a smaller area inside it.
CREATE TABLE officer_profiles
(
    user_id        BIGINT      NOT NULL,
    officer_number VARCHAR(50) NOT NULL,
    district_id    SMALLINT    NOT NULL,
    service_area   VARCHAR(100),
    contact_phone  VARCHAR(12),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT officer_profiles_pk PRIMARY KEY (user_id),
    CONSTRAINT officer_profiles_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT officer_profiles_district_fk FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT officer_profiles_phone_check CHECK (contact_phone ~ '^\+94[0-9]{9}$')
);

-- Photos of documents (ATC-101) that belong to a request. Only their owner and administrators see them.
CREATE TABLE verification_request_files
(
    request_id BIGINT NOT NULL,
    file_id    BIGINT NOT NULL,
    CONSTRAINT verification_request_files_pk PRIMARY KEY (request_id, file_id),
    CONSTRAINT verification_request_files_request_fk FOREIGN KEY (request_id)
        REFERENCES verification_requests (id) ON DELETE CASCADE,
    CONSTRAINT verification_request_files_file_fk FOREIGN KEY (file_id) REFERENCES files (id)
);

-- Deleting an unused file looks for its uses
CREATE INDEX verification_request_files_file_idx ON verification_request_files (file_id);

-- The queue of open requests, oldest first (ATC-090)
CREATE INDEX verification_requests_pending_idx ON verification_requests (id) WHERE status = 'PENDING';
