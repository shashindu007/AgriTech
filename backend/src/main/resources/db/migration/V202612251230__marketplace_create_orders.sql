-- The sale agreed when a farmer accepts an offer (ATC-066; ER diagram, area 07; owned by the marketplace
-- module).

-- The terms are copied from the offer, so the order keeps what both sides agreed. One offer becomes one
-- order at most. The quantity is in the unit of the listing. collection_terms are the buyer's notes on the
-- offer; the collection date is agreed later.
CREATE TABLE orders
(
    id               BIGINT GENERATED ALWAYS AS IDENTITY,
    offer_id         BIGINT         NOT NULL,
    listing_id       BIGINT         NOT NULL,
    farmer_id        BIGINT         NOT NULL,
    buyer_id         BIGINT         NOT NULL,
    quantity         NUMERIC(12, 3) NOT NULL,
    unit_id          SMALLINT       NOT NULL,
    unit_price_lkr   NUMERIC(12, 2) NOT NULL,
    total_amount_lkr NUMERIC(12, 2) NOT NULL,
    collection_terms TEXT,
    collection_date  DATE,
    status           VARCHAR(30)    NOT NULL DEFAULT 'OFFER_ACCEPTED',
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    completed_at     TIMESTAMPTZ,
    CONSTRAINT orders_pk PRIMARY KEY (id),
    CONSTRAINT orders_offer_uk UNIQUE (offer_id),
    CONSTRAINT orders_offer_fk FOREIGN KEY (offer_id) REFERENCES offers (id),
    CONSTRAINT orders_listing_fk FOREIGN KEY (listing_id) REFERENCES produce_listings (id),
    CONSTRAINT orders_farmer_fk FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT orders_buyer_fk FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT orders_unit_fk FOREIGN KEY (unit_id) REFERENCES units (id),
    CONSTRAINT orders_quantity_check CHECK (quantity > 0),
    CONSTRAINT orders_price_check CHECK (unit_price_lkr > 0),
    CONSTRAINT orders_total_check CHECK (total_amount_lkr = round(unit_price_lkr * quantity, 2)),
    CONSTRAINT orders_status_check CHECK (status IN
        ('OFFER_ACCEPTED', 'AWAITING_CONFIRMATION', 'READY_FOR_COLLECTION', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT orders_completed_check CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);

CREATE INDEX orders_listing_idx ON orders (listing_id);
CREATE INDEX orders_farmer_idx ON orders (farmer_id, created_at DESC);
CREATE INDEX orders_buyer_idx ON orders (buyer_id, created_at DESC);

-- Every status of an order: who set it and when. The first row has no from_status.
CREATE TABLE order_status_history
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id    BIGINT      NOT NULL,
    from_status VARCHAR(30),
    to_status   VARCHAR(30) NOT NULL,
    changed_by  BIGINT      NOT NULL,
    note        TEXT,
    changed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT order_status_history_pk PRIMARY KEY (id),
    CONSTRAINT order_status_history_order_fk FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT order_status_history_changed_by_fk FOREIGN KEY (changed_by) REFERENCES users (id)
);

CREATE INDEX order_status_history_order_idx ON order_status_history (order_id, id);
