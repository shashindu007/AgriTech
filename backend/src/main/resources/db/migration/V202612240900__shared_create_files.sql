-- Uploaded files (ATC-101, ER diagram, files table; owned by the shared module).
--
-- Only the description is stored here. The content is in the file storage (Cloudflare R2, or a folder
-- on a laptop) under storage_key, a random name that says nothing about the owner or the content.
-- Tables of other modules point here, for example verification_request_files. A file that is used
-- cannot be removed, because their foreign keys stop it.
--
-- scan_status: a file is hidden until it is CLEAN. Photos are made new from their pixels when they
-- are uploaded, so nothing else in the file survives and they are CLEAN at once. Other kinds of
-- files, such as PDF, would start as PENDING until a virus scanner has checked them.
CREATE TABLE files
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    owner_id     BIGINT      NOT NULL,
    purpose      VARCHAR(30) NOT NULL,
    content_type VARCHAR(50) NOT NULL,
    size_bytes   INTEGER     NOT NULL,
    storage_key  VARCHAR(60) NOT NULL,
    scan_status  VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT files_pk PRIMARY KEY (id),
    CONSTRAINT files_owner_fk FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT files_storage_key_uk UNIQUE (storage_key),
    CONSTRAINT files_purpose_check CHECK (purpose IN
        ('PROFILE_PHOTO', 'CROP_PHOTO', 'LISTING_PHOTO', 'VERIFICATION_DOCUMENT')),
    CONSTRAINT files_scan_status_check CHECK (scan_status IN ('PENDING', 'CLEAN', 'REJECTED')),
    CONSTRAINT files_size_check CHECK (size_bytes > 0)
);

-- For the number of uploads of one user in the last day
CREATE INDEX files_owner_created_idx ON files (owner_id, created_at);
