-- What happened when a reminder was due (ATC-089), so the farmer sees it and the job sends it once.
-- notified_due_at is the time that was announced. When the farmer moves the work to another time, it
-- is not the same as due_at any more, and the job tells the farmer again. Older rows stay empty: we do
-- not know what happened to them.
ALTER TABLE farm_reminders
    ADD COLUMN notified_due_at TIMESTAMPTZ,
    ADD COLUMN notified_at     TIMESTAMPTZ,
    ADD COLUMN notify_result   VARCHAR(20),
    ADD CONSTRAINT farm_reminders_notify_result_check CHECK (notify_result IN ('SENT', 'SWITCHED_OFF')),
    ADD CONSTRAINT farm_reminders_notified_check CHECK (
        (notified_due_at IS NULL) = (notified_at IS NULL) AND (notified_at IS NULL) = (notify_result IS NULL));
