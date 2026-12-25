-- What a farmer may add to a listing (ATC-055; ER diagram, area 07; owned by the marketplace module).
-- Everything is optional: empty means the farmer did not say. min_order_qty came with ATC-063. The
-- photos follow when files can be uploaded (ATC-101).
ALTER TABLE produce_listings
    -- Rupees for one unit of the listing. It is what the farmer asks, never a reference price.
    ADD COLUMN asking_price_per_unit NUMERIC(12, 2),
    ADD COLUMN delivery_option VARCHAR(20),
    ADD CONSTRAINT produce_listings_asking_price_check CHECK (asking_price_per_unit > 0),
    ADD CONSTRAINT produce_listings_delivery_check CHECK (delivery_option IN ('PICKUP', 'DELIVERY', 'BOTH')),
    ADD CONSTRAINT produce_listings_min_order_fits_check CHECK (min_order_qty <= quantity_total);
