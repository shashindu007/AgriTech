-- Crop and variety names are unique without caring about upper or lower case (ATC-098).
-- "Carrot" and "carrot" must never both exist: the price upload (ATC-051) finds crops by their
-- lower-case name. The service checks this first; these indexes also stop two saves at the same
-- moment. The old case-sensitive constraints stay (ER diagram).
CREATE UNIQUE INDEX crops_name_en_lower_uk ON crops (lower(name_en));

CREATE UNIQUE INDEX crop_varieties_crop_id_name_lower_uk ON crop_varieties (crop_id, lower(name));
