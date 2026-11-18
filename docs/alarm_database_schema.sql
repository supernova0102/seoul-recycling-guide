PRAGMA foreign_keys = ON;
PRAGMA user_version = 1;

CREATE TABLE metadata (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE waste_type (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL
);

CREATE TABLE region (
    id TEXT PRIMARY KEY,
    district TEXT NOT NULL,
    area_name TEXT NOT NULL,
    target_area TEXT NOT NULL,
    place_type TEXT NOT NULL,
    place TEXT NOT NULL,
    bulk_place TEXT NOT NULL,
    remarks TEXT NOT NULL,
    department TEXT NOT NULL,
    phone TEXT NOT NULL,
    source_date TEXT NOT NULL
);
CREATE INDEX region_district ON region(district);

CREATE TABLE category (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    section_id TEXT NOT NULL,
    waste_type_id TEXT REFERENCES waste_type(id),
    schedule_basis TEXT NOT NULL CHECK (
        schedule_basis IN ('regional_type', 'regional_group', 'unmapped')
    ),
    remarks TEXT NOT NULL,
    CHECK ((schedule_basis = 'unmapped' AND waste_type_id IS NULL)
        OR (schedule_basis <> 'unmapped' AND waste_type_id IS NOT NULL))
);

CREATE TABLE disposal_schedule (
    id INTEGER PRIMARY KEY,
    region_id TEXT NOT NULL REFERENCES region(id),
    waste_type_id TEXT NOT NULL REFERENCES waste_type(id),
    raw_weekdays TEXT NOT NULL,
    raw_start TEXT NOT NULL,
    raw_end TEXT NOT NULL,
    start_minute INTEGER CHECK (start_minute BETWEEN 0 AND 1439),
    end_minute INTEGER CHECK (end_minute BETWEEN 0 AND 1439),
    end_day_offset INTEGER CHECK (end_day_offset IN (0, 1)),
    status TEXT NOT NULL CHECK (status IN (
        'regular', 'no_weekdays', 'invalid_weekdays', 'invalid_time'
    )),
    method TEXT NOT NULL,
    remarks TEXT NOT NULL,
    UNIQUE (region_id, waste_type_id),
    CHECK (status <> 'regular' OR (
        start_minute IS NOT NULL AND end_minute IS NOT NULL
        AND end_day_offset IS NOT NULL
    ))
);

CREATE TABLE schedule_day (
    schedule_id INTEGER NOT NULL REFERENCES disposal_schedule(id),
    iso_weekday INTEGER NOT NULL CHECK (iso_weekday BETWEEN 1 AND 7),
    PRIMARY KEY (schedule_id, iso_weekday)
);

CREATE TABLE notification_setting (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    region_id TEXT NOT NULL REFERENCES region(id),
    category_id TEXT NOT NULL REFERENCES category(id),
    enabled INTEGER NOT NULL DEFAULT 0 CHECK (enabled IN (0, 1)),
    minutes_before INTEGER NOT NULL DEFAULT 0 CHECK (
        minutes_before BETWEEN 0 AND 10080
    ),
    timezone TEXT NOT NULL DEFAULT 'Asia/Seoul' CHECK (timezone = 'Asia/Seoul')
);

CREATE VIEW alarm_schedule AS
SELECT r.id AS region_id, r.district, r.area_name, r.target_area,
       r.place_type, r.place, r.source_date,
       c.id AS category_id, c.name AS category_name,
       c.waste_type_id, c.schedule_basis,
       CASE WHEN c.schedule_basis = 'regional_group' THEN 1 ELSE 0 END
           AS requires_category_confirmation,
       s.id AS schedule_id, d.iso_weekday,
       s.start_minute, s.end_minute, s.end_day_offset,
       s.raw_weekdays, s.raw_start, s.raw_end, s.method,
       COALESCE(s.status, 'unmapped') AS schedule_status,
       CASE WHEN s.status = 'regular' AND d.iso_weekday IS NOT NULL
           THEN 1 ELSE 0 END AS can_schedule,
       'Asia/Seoul' AS timezone,
       'disposal_window' AS time_meaning,
       r.remarks AS region_remarks,
       c.remarks AS category_remarks,
       COALESCE(s.remarks, '') AS schedule_remarks,
       TRIM(r.remarks || ' / ' || c.remarks || ' / '
           || COALESCE(s.remarks, ''), ' /') AS remarks
FROM region r CROSS JOIN category c
LEFT JOIN disposal_schedule s
    ON s.region_id = r.id AND s.waste_type_id = c.waste_type_id
LEFT JOIN schedule_day d ON d.schedule_id = s.id;
