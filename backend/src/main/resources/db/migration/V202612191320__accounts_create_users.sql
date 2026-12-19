-- Users, roles and farmer profiles (ER diagram, area 01; owned by the accounts module).
-- First used by farmer registration (ATC-001). Sign-in (ATC-002), the other profiles (ATC-004,
-- ATC-007, ATC-008) and verification requests add their own tables or columns in new migrations.
--
-- guidance_articles.author_id / reviewed_by and price_imports.imported_by do not get their foreign
-- keys here: their owners add them in their own migration, together with test data that has users.
--
-- Columns that later stories need (email_verified, last_login_at, profile_photo_id) come in their
-- own migrations.

-- The roles a user can have. IDs are fixed (1-5), so a role has the same ID on every database.
-- "name" is the human-readable label from the ER diagram; "code" is the machine name the access
-- token carries (AccessTokenIssuer) and that @PreAuthorize("hasRole('FARMER')") matches.
CREATE TABLE roles
(
    id   SMALLINT    NOT NULL,
    code VARCHAR(20) NOT NULL,
    name VARCHAR(50) NOT NULL,
    CONSTRAINT roles_pk PRIMARY KEY (id),
    CONSTRAINT roles_code_uk UNIQUE (code)
);

INSERT INTO roles (id, code, name)
VALUES (1, 'FARMER', 'Farmer'),
       (2, 'BUYER', 'Buyer or Trader'),
       (3, 'DEALER', 'Agro-dealer'),
       (4, 'OFFICER', 'Agriculture officer'),
       (5, 'ADMIN', 'Administrator');

-- One person who can sign in. Release 1 signs up by email only; phone is kept for later stories.
-- Only the BCrypt hash of the password is stored, never the password.
-- Language codes are SI, TA, EN (ER diagram), the same as the guidance module.
-- status: ACTIVE while the account is used, SUSPENDED when an admin blocks it (ATC-092),
-- DELETED when the farmer asks to remove the account (R2; the row stays for referenced records).
CREATE TABLE users
(
    id                 BIGINT GENERATED ALWAYS AS IDENTITY,
    full_name          VARCHAR(100) NOT NULL,
    email              VARCHAR(254),
    phone              VARCHAR(20),
    password_hash      VARCHAR(100) NOT NULL,
    preferred_language VARCHAR(2)   NOT NULL DEFAULT 'SI',
    status             VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT users_pk PRIMARY KEY (id),
    CONSTRAINT users_email_or_phone_check CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT users_preferred_language_check CHECK (preferred_language IN ('SI', 'TA', 'EN')),
    CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DELETED'))
);

-- One account per email address, whatever the upper or lower case.
CREATE UNIQUE INDEX users_email_uk ON users (lower(email));

-- One account per phone number, when one is given. R1 does not use phone sign-up, but later
-- stories (farmer verification) will.
CREATE UNIQUE INDEX users_phone_uk ON users (phone) WHERE phone IS NOT NULL;

-- Which roles each user has. granted_at and granted_by are from the ER diagram: granted_by stays
-- NULL for the FARMER role a user gives themselves at sign-up, and will be the admin's ID when an
-- admin gives a role (ATC-009, ATC-090).
CREATE TABLE user_roles
(
    user_id    BIGINT      NOT NULL,
    role_id    SMALLINT    NOT NULL,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    granted_by BIGINT,
    CONSTRAINT user_roles_pk PRIMARY KEY (user_id, role_id),
    CONSTRAINT user_roles_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT user_roles_role_fk FOREIGN KEY (role_id) REFERENCES roles (id),
    CONSTRAINT user_roles_granted_by_fk FOREIGN KEY (granted_by) REFERENCES users (id)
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
