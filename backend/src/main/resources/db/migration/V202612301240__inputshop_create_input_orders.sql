-- Orders and enquiries of farmers to agro-dealers (ATC-082, ATC-083, ER diagram, area 08; owned by the
-- inputshop module). A farmer places them (ATC-082), and the dealer changes the status (ATC-083).
--
-- buyer_id is the farmer who buys. status NEW is shown as "Received".
-- total_lkr is empty for an enquiry that asks only a question.
CREATE TABLE input_orders
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    buyer_id   BIGINT      NOT NULL,
    dealer_id  BIGINT      NOT NULL,
    kind       VARCHAR(20) NOT NULL,
    status     VARCHAR(20) NOT NULL DEFAULT 'NEW',
    total_lkr  NUMERIC(14, 2),
    message    TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT input_orders_pk PRIMARY KEY (id),
    CONSTRAINT input_orders_buyer_fk FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT input_orders_dealer_fk FOREIGN KEY (dealer_id) REFERENCES users (id),
    CONSTRAINT input_orders_kind_check CHECK (kind IN ('ORDER', 'ENQUIRY')),
    CONSTRAINT input_orders_status_check CHECK (status IN ('NEW', 'CONFIRMED', 'READY', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT input_orders_total_check CHECK (total_lkr > 0),
    CONSTRAINT input_orders_order_total_check CHECK (kind = 'ENQUIRY' OR total_lkr IS NOT NULL)
);

CREATE INDEX input_orders_dealer_idx ON input_orders (dealer_id, status, created_at DESC);
CREATE INDEX input_orders_buyer_idx ON input_orders (buyer_id, created_at DESC);

-- unit_price_lkr is the price of one package at the time of the order. A later price change of the
-- product does not change it.
CREATE TABLE input_order_items
(
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id       BIGINT         NOT NULL,
    product_id     BIGINT         NOT NULL,
    quantity       INTEGER        NOT NULL,
    unit_price_lkr NUMERIC(12, 2) NOT NULL,
    CONSTRAINT input_order_items_pk PRIMARY KEY (id),
    CONSTRAINT input_order_items_order_fk FOREIGN KEY (order_id) REFERENCES input_orders (id),
    CONSTRAINT input_order_items_product_fk FOREIGN KEY (product_id) REFERENCES input_products (id),
    CONSTRAINT input_order_items_product_uk UNIQUE (order_id, product_id),
    CONSTRAINT input_order_items_quantity_check CHECK (quantity > 0),
    CONSTRAINT input_order_items_price_check CHECK (unit_price_lkr > 0)
);

CREATE INDEX input_order_items_product_idx ON input_order_items (product_id);
