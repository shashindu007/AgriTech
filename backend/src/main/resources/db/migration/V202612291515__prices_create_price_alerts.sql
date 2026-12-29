-- Price alerts (ATC-052, ER diagram area 06; owned by the prices module).
--
-- A farmer waits for a reference price: "Beans, wholesale, any market, Rs 350 or more per kg".
-- When a new report reaches it, the farmer gets one notification and the alert switches off
-- (is_active = false, last_triggered_at = when). The farmer can switch it on again.
--
-- unit_id is not in the ER diagram. Without it, Rs 350 per kilogram could be compared with a
-- price per piece. The ER diagram needs an update (docs/rules/README.md, open decisions).

CREATE TABLE price_alerts
(
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id           BIGINT         NOT NULL,
    crop_id           INTEGER        NOT NULL,
    -- Empty means any market
    market_id         INTEGER,
    price_type        VARCHAR(15)    NOT NULL,
    unit_id           SMALLINT       NOT NULL,
    direction         VARCHAR(15)    NOT NULL,
    target_price_lkr  NUMERIC(12, 2) NOT NULL,
    is_active         BOOLEAN        NOT NULL DEFAULT true,
    last_triggered_at TIMESTAMPTZ,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT price_alerts_pk PRIMARY KEY (id),
    CONSTRAINT price_alerts_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT price_alerts_crop_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT price_alerts_market_fk FOREIGN KEY (market_id) REFERENCES markets (id),
    CONSTRAINT price_alerts_unit_fk FOREIGN KEY (unit_id) REFERENCES units (id),
    CONSTRAINT price_alerts_price_type_check CHECK (price_type IN ('WHOLESALE', 'RETAIL', 'PRODUCER')),
    CONSTRAINT price_alerts_direction_check CHECK (direction IN ('AT_OR_ABOVE', 'AT_OR_BELOW')),
    CONSTRAINT price_alerts_target_check CHECK (target_price_lkr > 0)
);

-- The same alert twice would send the same message twice. NULLS NOT DISTINCT: "any market"
-- counts as the same value. An alert that was reached may have a newer one beside it.
CREATE UNIQUE INDEX price_alerts_active_uk
    ON price_alerts (user_id, crop_id, market_id, price_type, unit_id, direction) NULLS NOT DISTINCT
    WHERE is_active;

-- The page with my alerts, and the check after new prices were saved
CREATE INDEX price_alerts_user_idx ON price_alerts (user_id);
CREATE INDEX price_alerts_active_crop_idx ON price_alerts (crop_id) WHERE is_active;
