-- Guidance languages (ATC-046): an article can have a Sinhala and an English version, and "a fluent
-- Sinhala speaker reviews the safety wording before it is published".
--
-- safety_checked_by and safety_checked_at say which administrator confirmed that check, and when.
-- The service asks for it before a Sinhala safety article is published or its wording corrected
-- (SafetyWording in the guidance module). Empty for other articles, and for wording that nobody
-- confirmed. safety_checked_by points to the administrator in users (ATC-001).
-- The ER diagram has no such columns on guidance_articles yet. Update the ER diagram with them.

ALTER TABLE guidance_articles
    ADD COLUMN safety_checked_by BIGINT,
    ADD COLUMN safety_checked_at TIMESTAMPTZ,
    ADD CONSTRAINT guidance_articles_safety_checked_by_fk
        FOREIGN KEY (safety_checked_by) REFERENCES users (id),
    ADD CONSTRAINT guidance_articles_safety_check_check
        CHECK ((safety_checked_by IS NULL) = (safety_checked_at IS NULL));

-- One version per language, but an archived version no longer takes the place of its language:
-- archived articles cannot be changed, so a new version must be possible.
ALTER TABLE guidance_articles
    DROP CONSTRAINT guidance_articles_translation_uk;

CREATE UNIQUE INDEX guidance_articles_translation_uk ON guidance_articles (translation_group_id, language)
    WHERE status <> 'ARCHIVED';

-- All versions of an article, also the archived ones
CREATE INDEX guidance_articles_translation_group_idx ON guidance_articles (translation_group_id);
