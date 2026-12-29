-- The shop of an agro-dealer, as farmers see it (ATC-077, owned by the inputshop module).
--
-- The business name, the district and the approval stay in dealer_profiles and
-- verification_requests (accounts): an administrator checked them, so they are never copied.
-- Everything here is public once the dealer is approved. That is why the phone number is a new
-- one: the number of the application is only for administrators.
CREATE TABLE dealer_shops
(
    dealer_id     BIGINT       NOT NULL,
    description   VARCHAR(1000),
    address       VARCHAR(200) NOT NULL,
    contact_phone VARCHAR(12)  NOT NULL,
    opening_hours VARCHAR(200),
    location      geography(Point, 4326),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT dealer_shops_pk PRIMARY KEY (dealer_id),
    CONSTRAINT dealer_shops_dealer_fk FOREIGN KEY (dealer_id) REFERENCES users (id),
    CONSTRAINT dealer_shops_phone_check CHECK (contact_phone ~ '^\+94[0-9]{9}$')
);
