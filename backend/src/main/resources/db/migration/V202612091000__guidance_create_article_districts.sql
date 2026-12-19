-- Guidance tags and filter (ATC-043): "Tags are shown and can be used to filter guidance. The
-- system does not claim advice applies to a crop or area unless it is tagged that way."
--
-- The districts an article is meant for (ER diagram, area 05; owned by the guidance module).
-- The ER marks this table R2, but ATC-043 is Release 1 and guidance moved to Release 1
-- (Architecture Design 12.1, row 5). Update the ER label.
--
-- An article with no rows here is not for one area: a district filter never shows it, the
-- same as an article with no crop is never shown by a crop filter.

CREATE TABLE guidance_article_districts
(
    article_id  BIGINT   NOT NULL,
    district_id SMALLINT NOT NULL,
    CONSTRAINT guidance_article_districts_pk PRIMARY KEY (article_id, district_id),
    -- The tags belong to the article version, so they go with it
    CONSTRAINT guidance_article_districts_article_fk
        FOREIGN KEY (article_id) REFERENCES guidance_articles (id) ON DELETE CASCADE,
    CONSTRAINT guidance_article_districts_district_fk FOREIGN KEY (district_id) REFERENCES districts (id)
);

-- The district filter looks up articles by district
CREATE INDEX guidance_article_districts_district_idx ON guidance_article_districts (district_id);
