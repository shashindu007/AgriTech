-- Products of agro-dealers (ATC-078, ER diagram, area 08; owned by the inputshop module).
--
-- The categories are the kinds of supplies the team permits. A product must be in one of them, so
-- anything else is blocked. IDs are fixed, so a category has the same ID on every database.
-- name_ta stays NULL until the Tamil names are checked, the same as districts and units.
CREATE TABLE product_categories
(
    id        INTEGER      NOT NULL,
    parent_id INTEGER,
    name_en   VARCHAR(100) NOT NULL,
    name_si   VARCHAR(100),
    name_ta   VARCHAR(100),
    CONSTRAINT product_categories_pk PRIMARY KEY (id),
    CONSTRAINT product_categories_parent_fk FOREIGN KEY (parent_id) REFERENCES product_categories (id)
);

INSERT INTO product_categories (id, name_en, name_si)
VALUES (1, 'Seeds', 'බීජ'),
       (2, 'Fertilizer', 'පොහොර'),
       (3, 'Growing media', 'වගා මාධ්‍ය'),
       (4, 'Tools', 'මෙවලම්'),
       (5, 'Irrigation items', 'වාරි උපකරණ');

-- status: a new product is PENDING_REVIEW until an administrator approves it (ATC-084). Farmers see
-- only ACTIVE products.
-- stock_status is chosen by the dealer, but OUT always means 0 in stock.
CREATE TABLE input_products
(
    id              BIGINT GENERATED ALWAYS AS IDENTITY,
    dealer_id       BIGINT         NOT NULL,
    category_id     INTEGER        NOT NULL,
    name            VARCHAR(120)   NOT NULL,
    brand           VARCHAR(80),
    description     TEXT           NOT NULL,
    package_size    NUMERIC(12, 3) NOT NULL,
    package_unit_id SMALLINT       NOT NULL,
    price_lkr       NUMERIC(12, 2) NOT NULL,
    stock_qty       INTEGER        NOT NULL,
    stock_status    VARCHAR(20)    NOT NULL,
    status          VARCHAR(20)    NOT NULL DEFAULT 'PENDING_REVIEW',
    reviewed_by     BIGINT,
    reviewed_at     TIMESTAMPTZ,
    version         INTEGER        NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT input_products_pk PRIMARY KEY (id),
    CONSTRAINT input_products_dealer_fk FOREIGN KEY (dealer_id) REFERENCES users (id),
    CONSTRAINT input_products_category_fk FOREIGN KEY (category_id) REFERENCES product_categories (id),
    CONSTRAINT input_products_package_unit_fk FOREIGN KEY (package_unit_id) REFERENCES units (id),
    CONSTRAINT input_products_reviewed_by_fk FOREIGN KEY (reviewed_by) REFERENCES users (id),
    CONSTRAINT input_products_package_size_check CHECK (package_size > 0),
    CONSTRAINT input_products_price_check CHECK (price_lkr > 0),
    CONSTRAINT input_products_stock_qty_check CHECK (stock_qty >= 0),
    CONSTRAINT input_products_stock_status_check CHECK (stock_status IN ('IN_STOCK', 'LOW', 'OUT')),
    CONSTRAINT input_products_out_of_stock_check CHECK ((stock_status = 'OUT') = (stock_qty = 0)),
    CONSTRAINT input_products_status_check CHECK (status IN ('PENDING_REVIEW', 'ACTIVE', 'REJECTED', 'HIDDEN'))
);

CREATE INDEX input_products_dealer_idx ON input_products (dealer_id, created_at DESC);

-- One photo belongs to one product, and sort_order says which one is shown first (0).
CREATE TABLE product_photos
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    product_id BIGINT   NOT NULL,
    file_id    BIGINT   NOT NULL,
    sort_order SMALLINT NOT NULL,
    CONSTRAINT product_photos_pk PRIMARY KEY (id),
    CONSTRAINT product_photos_product_fk FOREIGN KEY (product_id) REFERENCES input_products (id),
    CONSTRAINT product_photos_file_fk FOREIGN KEY (file_id) REFERENCES files (id),
    CONSTRAINT product_photos_file_uk UNIQUE (file_id)
);

CREATE INDEX product_photos_product_idx ON product_photos (product_id, sort_order);

-- A new purpose, so only photos uploaded for a product can be put on one
ALTER TABLE files DROP CONSTRAINT files_purpose_check;
ALTER TABLE files ADD CONSTRAINT files_purpose_check CHECK (purpose IN
    ('PROFILE_PHOTO', 'CROP_PHOTO', 'LISTING_PHOTO', 'PRODUCT_PHOTO', 'VERIFICATION_DOCUMENT'));
