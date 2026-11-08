-- Sri Lanka's 25 districts (ER diagram, area 01; owned by the shared module).
-- Every environment needs this list, so it is a normal migration, not development sample data.
--
-- IDs are fixed (1-25, in the official order, grouped by province), so a district has the same ID
-- on every database and other tables, tests and sample data can rely on it.
--
-- name_ta stays NULL until the Tamil names are checked. Screens then show the English name with the
-- "Not yet available in Tamil" label (docs/rules/frontend.md). Add the Tamil names in a new migration.

CREATE TABLE districts
(
    id       SMALLINT    NOT NULL,
    name_en  VARCHAR(50) NOT NULL,
    name_si  VARCHAR(50) NOT NULL,
    name_ta  VARCHAR(50),
    province VARCHAR(50) NOT NULL,
    CONSTRAINT districts_pk PRIMARY KEY (id),
    CONSTRAINT districts_name_en_uk UNIQUE (name_en)
);

INSERT INTO districts (id, name_en, name_si, province)
VALUES (1, 'Colombo', 'කොළඹ', 'Western'),
       (2, 'Gampaha', 'ගම්පහ', 'Western'),
       (3, 'Kalutara', 'කළුතර', 'Western'),
       (4, 'Kandy', 'මහනුවර', 'Central'),
       (5, 'Matale', 'මාතලේ', 'Central'),
       (6, 'Nuwara Eliya', 'නුවරඑළිය', 'Central'),
       (7, 'Galle', 'ගාල්ල', 'Southern'),
       (8, 'Matara', 'මාතර', 'Southern'),
       (9, 'Hambantota', 'හම්බන්තොට', 'Southern'),
       (10, 'Jaffna', 'යාපනය', 'Northern'),
       (11, 'Kilinochchi', 'කිලිනොච්චිය', 'Northern'),
       (12, 'Mannar', 'මන්නාරම', 'Northern'),
       (13, 'Vavuniya', 'වව්නියාව', 'Northern'),
       (14, 'Mullaitivu', 'මුලතිව්', 'Northern'),
       (15, 'Batticaloa', 'මඩකලපුව', 'Eastern'),
       (16, 'Ampara', 'අම්පාර', 'Eastern'),
       (17, 'Trincomalee', 'ත්‍රිකුණාමලය', 'Eastern'),
       (18, 'Kurunegala', 'කුරුණෑගල', 'North Western'),
       (19, 'Puttalam', 'පුත්තලම', 'North Western'),
       (20, 'Anuradhapura', 'අනුරාධපුරය', 'North Central'),
       (21, 'Polonnaruwa', 'පොළොන්නරුව', 'North Central'),
       (22, 'Badulla', 'බදුල්ල', 'Uva'),
       (23, 'Monaragala', 'මොණරාගල', 'Uva'),
       (24, 'Ratnapura', 'රත්නපුර', 'Sabaragamuwa'),
       (25, 'Kegalle', 'කෑගල්ල', 'Sabaragamuwa');
