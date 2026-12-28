-- Photos of crop records (ATC-023, ER diagram, area 03; owned by the crops module). The photo itself
-- is a row in files (ATC-101). A photo is of the crop itself, or of one piece of work or one harvest
-- of that crop. The service allows at most 3 for each of them.
CREATE TABLE record_photos
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    crop_cycle_id BIGINT      NOT NULL,
    activity_id   BIGINT,
    harvest_id    BIGINT,
    file_id       BIGINT      NOT NULL,
    caption       VARCHAR(200),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT record_photos_pk PRIMARY KEY (id),
    CONSTRAINT record_photos_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT record_photos_activity_fk FOREIGN KEY (activity_id) REFERENCES farm_activities (id),
    CONSTRAINT record_photos_harvest_fk FOREIGN KEY (harvest_id) REFERENCES harvests (id),
    CONSTRAINT record_photos_file_fk FOREIGN KEY (file_id) REFERENCES files (id),
    CONSTRAINT record_photos_file_uk UNIQUE (file_id),
    CONSTRAINT record_photos_one_record_check CHECK (activity_id IS NULL OR harvest_id IS NULL)
);

CREATE INDEX record_photos_cycle_idx ON record_photos (crop_cycle_id);
CREATE INDEX record_photos_activity_idx ON record_photos (activity_id);
CREATE INDEX record_photos_harvest_idx ON record_photos (harvest_id);
