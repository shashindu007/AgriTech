-- Review and publish guidance (ATC-042): "Only authorised roles can publish. Content can be
-- reviewed or corrected before publishing. Source and publication date are kept."
--
-- An administrator writes a draft, sends it for review, and a reviewer publishes it or sends
-- it back to draft. review_note says why it was sent back, so the writer knows what to fix.
-- The ER diagram has no such column on guidance_articles yet; the name and type are the same
-- as verification_requests.review_note (ER area 01). Update the ER diagram with it.
--
-- The note is cleared when the draft is sent for review again, and when it is published.

ALTER TABLE guidance_articles
    ADD COLUMN review_note TEXT;

ALTER TABLE guidance_articles
    ADD CONSTRAINT guidance_articles_review_note_check
        CHECK (review_note IS NULL OR (btrim(review_note) <> '' AND char_length(review_note) <= 500));

-- The admin review queue lists articles by status, newest change first
CREATE INDEX guidance_articles_status_idx ON guidance_articles (status, updated_at DESC);
