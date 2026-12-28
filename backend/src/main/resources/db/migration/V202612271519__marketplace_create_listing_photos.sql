-- Photos of a produce listing (ATC-055, ER diagram, area 07; owned by the marketplace module). The
-- photo itself is a row in files (ATC-101). One photo belongs to one listing, and sort_order says
-- which one is shown first (0).
CREATE TABLE listing_photos
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    listing_id BIGINT   NOT NULL,
    file_id    BIGINT   NOT NULL,
    sort_order SMALLINT NOT NULL,
    CONSTRAINT listing_photos_pk PRIMARY KEY (id),
    CONSTRAINT listing_photos_listing_fk FOREIGN KEY (listing_id) REFERENCES produce_listings (id),
    CONSTRAINT listing_photos_file_fk FOREIGN KEY (file_id) REFERENCES files (id),
    CONSTRAINT listing_photos_file_uk UNIQUE (file_id)
);

CREATE INDEX listing_photos_listing_idx ON listing_photos (listing_id, sort_order);
