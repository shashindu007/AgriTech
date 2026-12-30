-- Which crops a product suits (ATC-080, ER diagram, area 08; owned by the inputshop module).
--
-- A row exists only when an administrator checked it, so farmers never see what a dealer only claims.
-- source_note says where it is written, for example on the label of the product.
CREATE TABLE product_crop_suitability
(
    product_id  BIGINT       NOT NULL,
    crop_id     INTEGER      NOT NULL,
    verified_by BIGINT       NOT NULL,
    source_note VARCHAR(300) NOT NULL,
    CONSTRAINT product_crop_suitability_pk PRIMARY KEY (product_id, crop_id),
    CONSTRAINT product_crop_suitability_product_fk FOREIGN KEY (product_id) REFERENCES input_products (id),
    CONSTRAINT product_crop_suitability_crop_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT product_crop_suitability_verified_by_fk FOREIGN KEY (verified_by) REFERENCES users (id)
);

CREATE INDEX product_crop_suitability_crop_idx ON product_crop_suitability (crop_id);

-- Farmers search only the approved products
CREATE INDEX input_products_active_idx ON input_products (category_id, price_lkr) WHERE status = 'ACTIVE';
