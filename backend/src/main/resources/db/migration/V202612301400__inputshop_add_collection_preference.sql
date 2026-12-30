-- How a farmer would like to get the supplies (ATC-082). The ER diagram has no column for it, but the
-- backlog asks for it. An enquiry has none, and so has an order from before this column.
ALTER TABLE input_orders
    ADD COLUMN collection_preference VARCHAR(20),
    ADD CONSTRAINT input_orders_collection_check CHECK (collection_preference IN ('PICKUP', 'DELIVERY'));
