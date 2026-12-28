-- An administrator can hide a listing after a report (ATC-092). The farmer cannot publish a hidden
-- listing again; only an administrator can end this.
ALTER TABLE produce_listings
    DROP CONSTRAINT produce_listings_status_check,
    ADD CONSTRAINT produce_listings_status_check CHECK (status IN
        ('DRAFT', 'ACTIVE', 'PAUSED', 'SOLD_OUT', 'CLOSED', 'HIDDEN', 'REMOVED'));
