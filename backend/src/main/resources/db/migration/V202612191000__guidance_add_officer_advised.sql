-- Contact-officer advice (ATC-044): "A clear recommendation to contact an officer is shown for
-- high-risk or uncertain issues. The system never claims a confirmed diagnosis."
--
-- true when the writer or reviewer says farmers should talk to an agricultural officer about
-- this article. Pest, disease and safe handling articles always show the advice, whatever is
-- saved here (OfficerAdvice in the guidance module), so articles already saved need no change.
-- The ER diagram has no such column on guidance_articles yet. Update the ER diagram with it.

ALTER TABLE guidance_articles
    ADD COLUMN officer_advised BOOLEAN NOT NULL DEFAULT FALSE;
