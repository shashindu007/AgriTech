-- The job that tells farmers about due work (ATC-085) looks for open reminders by time, of all farmers.
CREATE INDEX farm_reminders_due_idx ON farm_reminders (due_at) WHERE status = 'OPEN';
