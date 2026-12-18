-- Guidance source and date (ATC-040): "Content without a verified source is not shown as
-- official guidance."
--
-- V202612071000 already asks a published article for a source name and a publish time. This
-- makes the rule stricter, so the database refuses what the screens would show as official:
--   * a source name that is only spaces, as no source at all;
--   * a published article that nobody reviewed. Review is how a source is verified: an
--     authorised officer or administrator checks the article and its source before it is
--     published (ATC-042), so reviewed_by and reviewed_at must be set.
--
-- updated_at is when the row was last saved. Farmers see it as "Updated" only when it is
-- later than published_at, that is, when a published article was corrected (see
-- GuidanceQueries). Publishing sets updated_at and published_at to the same now().

ALTER TABLE guidance_articles
    ADD CONSTRAINT guidance_articles_source_name_check CHECK (source_name IS NULL OR btrim(source_name) <> '');

ALTER TABLE guidance_articles
    DROP CONSTRAINT guidance_articles_published_check;

ALTER TABLE guidance_articles
    ADD CONSTRAINT guidance_articles_published_check
        CHECK (status <> 'PUBLISHED' OR (source_name IS NOT NULL AND published_at IS NOT NULL
                                         AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL));
