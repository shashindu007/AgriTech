-- Guidance articles (ER diagram, area 05; owned by the guidance module): farming advice by
-- crop, crop stage and topic (ATC-039), with its source and date (ATC-040).
--
-- The ER diagram marks this table R2, but guidance is Release 1 (Architecture Design 12.1,
-- row 5): an administrator publishes in Release 1; officer drafting comes in Release 2.
--
-- No rows are added here. Guidance comes only from approved material, reviewed before it is
-- published (ATC-042). Never invent farming advice, amounts or doses (docs/rules/README.md).
-- author_id and reviewed_by get their foreign keys when the users table exists (ATC-001).
-- The districts an article is meant for (guidance_article_districts) come with ATC-043.

CREATE TABLE guidance_articles
(
    id                   BIGINT GENERATED ALWAYS AS IDENTITY,
    article_type         VARCHAR(10)  NOT NULL,
    crop_id              INTEGER,
    crop_stage           VARCHAR(15),
    topic                VARCHAR(15)  NOT NULL,
    -- The same article in Sinhala, Tamil and English shares one group (ATC-046, ATC-116)
    translation_group_id UUID         NOT NULL,
    language             VARCHAR(2)   NOT NULL,
    title                VARCHAR(200) NOT NULL,
    body                 TEXT         NOT NULL,
    source_name          VARCHAR(150),
    source_url           VARCHAR(500),
    source_published_on  DATE,
    author_id            BIGINT,
    status               VARCHAR(15)  NOT NULL DEFAULT 'DRAFT',
    reviewed_by          BIGINT,
    reviewed_at          TIMESTAMPTZ,
    published_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT guidance_articles_pk PRIMARY KEY (id),
    CONSTRAINT guidance_articles_crop_id_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT guidance_articles_article_type_check CHECK (article_type IN ('GUIDE', 'ADVISORY')),
    -- The same stages as crop_cycles.current_stage (ER area 03)
    CONSTRAINT guidance_articles_crop_stage_check
        CHECK (crop_stage IN ('LAND_PREP', 'PLANTING', 'GROWING', 'FLOWERING', 'HARVESTING', 'COMPLETED')),
    CONSTRAINT guidance_articles_topic_check
        CHECK (topic IN ('LAND_PREP', 'PLANTING', 'IRRIGATION', 'FERTILIZER', 'PEST_DISEASE', 'SAFE_HANDLING',
                         'HARVEST')),
    CONSTRAINT guidance_articles_language_check CHECK (language IN ('SI', 'TA', 'EN')),
    CONSTRAINT guidance_articles_status_check CHECK (status IN ('DRAFT', 'IN_REVIEW', 'PUBLISHED', 'ARCHIVED')),
    -- One version of an article per language
    CONSTRAINT guidance_articles_translation_uk UNIQUE (translation_group_id, language),
    -- Content without a verified source is never shown as official guidance (ATC-040)
    CONSTRAINT guidance_articles_published_check
        CHECK (status <> 'PUBLISHED' OR (source_name IS NOT NULL AND published_at IS NOT NULL)),
    CONSTRAINT guidance_articles_source_url_check CHECK (source_url IS NULL OR source_url ~ '^https?://')
);

-- Farmers only ever browse published articles, by topic, crop and stage (ATC-039)
CREATE INDEX guidance_articles_browse_idx ON guidance_articles (topic, crop_id, crop_stage)
    WHERE status = 'PUBLISHED';
