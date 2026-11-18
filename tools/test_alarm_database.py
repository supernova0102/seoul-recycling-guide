from contextlib import closing
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

from build_alarm_database import build_database, normalize_schedule


class AlarmDatabaseTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.project = Path(__file__).resolve().parents[1]
        cls.directory = tempfile.TemporaryDirectory()
        cls.database = Path(cls.directory.name) / "alarm.db"
        build_database(cls.project, cls.database)

    @classmethod
    def tearDownClass(cls):
        cls.directory.cleanup()

    def connect(self):
        db = sqlite3.connect(self.database)
        db.execute("PRAGMA foreign_keys = ON")
        return closing(db)

    def test_integrity_and_all_source_regions(self):
        source = json.loads((self.project / "app/src/main/assets/region_disposal.json")
                            .read_text(encoding="utf-8"))["records"]
        with self.connect() as db:
            self.assertEqual("ok", db.execute("PRAGMA integrity_check").fetchone()[0])
            self.assertEqual([], db.execute("PRAGMA foreign_key_check").fetchall())
            self.assertEqual(len(source), db.execute("SELECT COUNT(*) FROM region").fetchone()[0])
            for item in source:
                row = db.execute("SELECT remarks, source_date FROM region WHERE id = ?",
                                 (item["id"],)).fetchone()
                self.assertEqual((item["noCollection"], item["dataDate"]), row)

    def test_seongbuk_plastic_uses_area_specific_common_schedule(self):
        with self.connect() as db:
            rows = db.execute(
                "SELECT iso_weekday, start_minute, end_minute, end_day_offset, "
                "requires_category_confirmation, can_schedule, remarks "
                "FROM alarm_schedule WHERE district = '성북구' AND target_area = '장위2동' "
                "AND category_id = 'mr_06_plastic_container' ORDER BY iso_weekday"
            ).fetchall()
            self.assertEqual([1, 3, 5], [row[0] for row in rows])
            for row in rows:
                self.assertEqual((1080, 1200, 0, 1, 1), row[1:6])
                self.assertIn("공휴일 전날", row[6])
            days = db.execute(
                "SELECT iso_weekday FROM alarm_schedule WHERE district = '성북구' "
                "AND target_area = '석관동' AND category_id = 'mr_06_plastic_container' "
                "ORDER BY iso_weekday").fetchall()
            self.assertEqual([(2,), (4,), (7,)], days)

    def test_special_and_ambiguous_categories_are_not_scheduled(self):
        with self.connect() as db:
            for category in ("mr_09_textile", "mr_10_battery", "mr_11_lamp",
                             "sr_05_plastic_container", "bulk"):
                maximum = db.execute(
                    "SELECT MAX(can_schedule) FROM alarm_schedule WHERE category_id = ?",
                    (category,)).fetchone()[0]
                self.assertEqual(0, maximum, category)

    def test_midnight_and_overnight_are_not_same_day(self):
        for raw_end, expected_end in (("2400", 0), ("24:00", 0), ("00:00", 0), ("01:00", 60)):
            normalized = normalize_schedule({"weekdays": "월+수", "start": "18:00", "end": raw_end})
            self.assertEqual(([1, 3], 1080, expected_end, 1, "regular"), normalized[:5])

    def test_invalid_data_cannot_create_regular_alarm(self):
        for detail, status in (
            ({"weekdays": "공휴일 제외", "start": "18:00", "end": "20:00"}, "invalid_weekdays"),
            ({"weekdays": "월", "start": "", "end": "20:00"}, "invalid_time"),
            ({"weekdays": "월", "start": "18:00", "end": "18:00"}, "invalid_time"),
            ({"weekdays": "", "start": "18:00", "end": "20:00"}, "no_weekdays"),
        ):
            self.assertEqual(status, normalize_schedule(detail)[4])

    def test_only_one_notification_setting_and_valid_references(self):
        with self.connect() as db:
            area_id = db.execute("SELECT id FROM region LIMIT 1").fetchone()[0]
            db.execute("INSERT INTO notification_setting (id, region_id, category_id) VALUES (1, ?, 'recycling')",
                       (area_id,))
            with self.assertRaises(sqlite3.IntegrityError):
                db.execute("INSERT INTO notification_setting (id, region_id, category_id) VALUES (2, ?, 'food')",
                           (area_id,))
            with self.assertRaises(sqlite3.IntegrityError):
                db.execute("UPDATE notification_setting SET region_id = 'missing' WHERE id = 1")


if __name__ == "__main__":
    unittest.main()
