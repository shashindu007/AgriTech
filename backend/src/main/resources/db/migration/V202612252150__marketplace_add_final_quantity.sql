-- The final quantity of a sale (ATC-071). The ER diagram has no place for it: one side enters it, and it
-- counts only after the other side has confirmed.
-- quantity stays what was agreed in the offer. final_quantity is what was really handed over, in the same
-- unit, and never more, because the rest may be sold to somebody else.

ALTER TABLE orders
    ADD COLUMN final_quantity NUMERIC(12, 3),
    ADD COLUMN final_quantity_by BIGINT,
    ADD CONSTRAINT orders_final_quantity_by_fk FOREIGN KEY (final_quantity_by) REFERENCES users (id),
    ADD CONSTRAINT orders_final_quantity_check CHECK (final_quantity > 0 AND final_quantity <= quantity),
    ADD CONSTRAINT orders_final_quantity_by_check CHECK (
        (final_quantity IS NULL) = (final_quantity_by IS NULL)
            AND (final_quantity_by IS NULL OR final_quantity_by IN (farmer_id, buyer_id))),
    ADD CONSTRAINT orders_completed_quantity_check CHECK (status <> 'COMPLETED' OR final_quantity IS NOT NULL);

-- The total of a completed order is the total of the final quantity
ALTER TABLE orders
    DROP CONSTRAINT orders_total_check;

ALTER TABLE orders
    ADD CONSTRAINT orders_total_check CHECK (total_amount_lkr = round(
        unit_price_lkr * CASE WHEN status = 'COMPLETED' THEN final_quantity ELSE quantity END, 2));
