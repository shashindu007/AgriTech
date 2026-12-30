-- Push messages (ATC-088; owned by the notifications module).

-- On for every type: nothing arrives until the user turns on a browser, and that is the consent.
ALTER TABLE notification_preferences
    ADD COLUMN push_enabled BOOLEAN NOT NULL DEFAULT true;

-- One row for a notification, also when the user has several browsers
ALTER TABLE notification_deliveries
    DROP CONSTRAINT notification_deliveries_channel_check,
    ADD CONSTRAINT notification_deliveries_channel_check CHECK (channel IN ('EMAIL', 'PUSH'));
