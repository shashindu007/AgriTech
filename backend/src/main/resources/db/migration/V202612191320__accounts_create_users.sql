-- Users, roles and farmer profiles (ER diagram, area 01; owned by the accounts module).
-- First used by farmer registration (ATC-001). Sign-in (ATC-002), the other profiles (ATC-004,
-- ATC-007, ATC-008) and verification requests add their own tables or columns in new migrations.
--
-- guidance_articles.author_id / reviewed_by and price_imports.imported_by do not get their foreign
-- keys here: their owners add them in their own migration, together with test data that has users.

-- The roles a user can have. IDs are fixed (1-5), so a role has the same ID on every database.
CREATE TABLE roles
(
    id   SMALLINT    NOT NULL,
    code VARCHAR(20) NOT NULL,
    CONSTRAINT roles_pk PRIMARY KEY (id),
    CONSTRAINT roles_code_uk UNIQUE (code)
);

INSERT INTO roles (id, code)
VALUES (1, 'FARMER'),
       (2, 'BUYER'),
       (3, 'DEALER'),
       (4, 'OFFICER'),
       (5, 'ADMIN');

-- One person who can sign in. Release 1 signs up by email only; phone is kept for later.
-- Only the BCrypt hash of the password is stored, never the password.
CREATE TABLE users
(
    id                 BIGINT GENERATED ALWAYS AS IDENTITY,
    full_name          VARCHAR(100) NOT NULL,
    email              VARCHAR(254),
    phone              VARCHAR(20),
    password_hash      VARCHAR(100) NOT NULL,
    preferred_language VARCHAR(2)   NOT NULL DEFAULT 'si',
    status             VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT users_pk PRIMARY KEY (id),
    CONSTRAINT users_email_or_phone_check CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT users_preferred_language_check CHECK (preferred_language IN ('si', 'en', 'ta')),
    CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED'))
);

-- One account per email address, whatever the upper or lower case.
CREATE UNIQUE INDEX users_email_uk ON users (lower(email));

CREATE TABLE user_roles
(
    user_id    BIGINT      NOT NULL,
    role_id    SMALLINT    NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT user_roles_pk PRIMARY KEY (user_id, role_id),
    CONSTRAINT user_roles_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT user_roles_role_fk FOREIGN KEY (role_id) REFERENCES roles (id)
);

-- What a farmer gives at sign-up. The farmer profile story (ATC-004) adds the other fields.
CREATE TABLE farmer_profiles
(
    user_id     BIGINT      NOT NULL,
    district_id SMALLINT    NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT farmer_profiles_pk PRIMARY KEY (user_id),
    CONSTRAINT farmer_profiles_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT farmer_profiles_district_fk FOREIGN KEY (district_id) REFERENCES districts (id)
);
