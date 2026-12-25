-- Offers of buyers on produce listings (ATC-063; ER diagram, area 07; owned by the marketplace module).

-- The smallest quantity a buyer may offer for. Empty means no minimum. ATC-063 checks it; the farmer
-- enters it on the listing form with ATC-055.
ALTER TABLE produce_listings
    ADD COLUMN min_order_qty NUMERIC(12, 3),
    ADD CONSTRAINT produce_listings_min_order_check CHECK (min_order_qty > 0);

-- A buyer's current offer on a listing. The quantity is in the unit of the listing. An offer keeps
-- nothing for the buyer: quantity_available changes only when the farmer accepts it (ATC-066).
CREATE TABLE offers
(
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    listing_id     BIGINT         NOT NULL,
    buyer_id       BIGINT         NOT NULL,
    price_per_unit NUMERIC(12, 2) NOT NULL,
    quantity       NUMERIC(12, 3) NOT NULL,
    total_value    NUMERIC(12, 2) NOT NULL,
    expires_at     TIMESTAMPTZ    NOT NULL,
    notes          TEXT,
    status         VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    revision_no    SMALLINT       NOT NULL DEFAULT 1,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT offers_pk PRIMARY KEY (id),
    CONSTRAINT offers_listing_fk FOREIGN KEY (listing_id) REFERENCES produce_listings (id),
    CONSTRAINT offers_buyer_fk FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT offers_price_check CHECK (price_per_unit > 0),
    CONSTRAINT offers_quantity_check CHECK (quantity > 0),
    CONSTRAINT offers_total_check CHECK (total_value = round(price_per_unit * quantity, 2)),
    CONSTRAINT offers_status_check CHECK (status IN
        ('PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'WITHDRAWN'))
);

-- One open offer per buyer and listing. The buyer changes it (ATC-064) instead of sending another.
CREATE UNIQUE INDEX offers_one_pending_uk ON offers (listing_id, buyer_id) WHERE status = 'PENDING';
CREATE INDEX offers_buyer_idx ON offers (buyer_id, created_at DESC);

-- Every version of an offer, for the record. The first one is saved together with the offer.
CREATE TABLE offer_revisions
(
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    offer_id       BIGINT         NOT NULL,
    revision_no    SMALLINT       NOT NULL,
    price_per_unit NUMERIC(12, 2) NOT NULL,
    quantity       NUMERIC(12, 3) NOT NULL,
    expires_at     TIMESTAMPTZ    NOT NULL,
    notes          TEXT,
    changed_by     BIGINT         NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT offer_revisions_pk PRIMARY KEY (id),
    CONSTRAINT offer_revisions_offer_fk FOREIGN KEY (offer_id) REFERENCES offers (id),
    CONSTRAINT offer_revisions_changed_by_fk FOREIGN KEY (changed_by) REFERENCES users (id),
    CONSTRAINT offer_revisions_uk UNIQUE (offer_id, revision_no)
);
