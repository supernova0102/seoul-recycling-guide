"""Build the notification reference DB from the project's bundled JSON assets.

No live collection rules are downloaded or inferred from free-text exceptions.
"""

import argparse
from contextlib import closing
import hashlib
import json
from pathlib import Path
import re
import sqlite3

WASTE_TYPES = {
    "general": "일반쓰레기",
    "food": "음식물쓰레기",
    "recycling": "재활용품",
    "bulk": "일시적 다량 폐기물",
}
DAYS = {day: index for index, day in enumerate("월화수목금토일", 1)}
# These are references to the common recycling timetable, NOT verified
# material-specific collection dates. Dedicated/special disposal stays unmapped.
COMMON_RECYCLABLES = {
    "mr_01_cardboard", "mr_02_paper", "mr_03_glass", "mr_04_metal_can",
    "mr_05_pet_bottle", "mr_06_plastic_container", "mr_07_plastic_film",
    "mr_08_styrofoam",
}
COMMON_NOTE = (
    "재활용 공통 배출 일정 참조. 품목 전용 요일·별도 수거함·공동주택 규칙은 "
    "확인되지 않았으며 적용 전 확인이 필요합니다."
)
UNMAPPED_NOTE = (
    "지역 일정과의 연결 미확정. 전용 수거함 또는 품목·조건별 배출 방법을 "
    "확인해야 하므로 자동 알림 일정을 제공하지 않습니다."
)


def parse_time(raw, *, allow_midnight_end=False):
    raw = raw.strip()
    if allow_midnight_end and raw in {"2400", "24:00"}:
        return 1440
    if not re.fullmatch(r"\d{2}:\d{2}", raw):
        raise ValueError(f"Invalid time: {raw!r}")
    hour, minute = map(int, raw.split(":"))
    if hour > 23 or minute > 59:
        raise ValueError(f"Invalid time: {raw!r}")
    return hour * 60 + minute


def normalize_schedule(detail):
    raw_days = detail.get("weekdays", "").strip()
    tokens = [token.strip() for token in raw_days.split("+")]
    if not raw_days:
        days, status = [], "no_weekdays"
    elif any(token not in DAYS for token in tokens):
        days, status = [], "invalid_weekdays"
    else:
        days, status = sorted({DAYS[token] for token in tokens}), "regular"
    start = end = offset = None
    try:
        start = parse_time(detail.get("start", ""))
        raw_end = parse_time(detail.get("end", ""), allow_midnight_end=True)
        end = raw_end % 1440
        if raw_end == start:
            raise ValueError("Equal start/end is ambiguous")
        offset = int(raw_end == 1440 or raw_end < start)
    except ValueError:
        start = end = offset = None
        if status == "regular":
            status = "invalid_time"
    notes = {
        "regular": "공휴일·미수거 예외는 비고만 제공하며 자동 제외하지 않습니다.",
        "no_weekdays": "정기 배출 요일이 없어 예약할 수 없습니다.",
        "invalid_weekdays": "요일을 자동 해석할 수 없어 예약할 수 없습니다.",
        "invalid_time": "시각을 확정할 수 없어 예약할 수 없습니다.",
    }
    return days, start, end, offset, status, notes[status]


def build_database(project_root, destination):
    assets = project_root / "app/src/main/assets"
    region_path = assets / "region_disposal.json"
    guide_path = assets / "data/recycle_guide.json"
    schema_path = project_root / "docs/alarm_database_schema.sql"
    regions = json.loads(region_path.read_text(encoding="utf-8"))["records"]
    guide = json.loads(guide_path.read_text(encoding="utf-8"))
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_suffix(destination.suffix + ".tmp")
    if temporary.exists():
        temporary.unlink()
    try:
        with closing(sqlite3.connect(temporary)) as db, db:
            db.executescript(schema_path.read_text(encoding="utf-8"))
            metadata = {
                "schema_version": "1",
                "timezone": "Asia/Seoul",
                "time_meaning": "배출 가능 시간대이며 수거차 도착 시각이 아님",
                "holiday_policy": "비고 원문 보존, 공휴일 자동 제외 없음",
                "source_verification": "기존 프로젝트 자산 사용. 최신 공식 규칙 재검증 안 함",
                "region_source": "assets/region_disposal.json",
                "guide_source": "assets/data/recycle_guide.json",
                "guide_version": guide.get("version", ""),
                "region_source_sha256": hashlib.sha256(region_path.read_bytes()).hexdigest(),
                "guide_source_sha256": hashlib.sha256(guide_path.read_bytes()).hexdigest(),
            }
            db.executemany("INSERT INTO metadata VALUES (?, ?)", sorted(metadata.items()))
            db.executemany("INSERT INTO waste_type VALUES (?, ?)", WASTE_TYPES.items())
            for kind, label in WASTE_TYPES.items():
                db.execute("INSERT INTO category VALUES (?, ?, ?, ?, ?, ?)", (
                    kind, label, "regional_waste_type", kind, "regional_type",
                    "지역의 대분류별 배출 일정입니다."))
            for section in guide["sections"]:
                for category in section["categories"]:
                    common = category["id"] in COMMON_RECYCLABLES
                    db.execute("INSERT INTO category VALUES (?, ?, ?, ?, ?, ?)", (
                        category["id"], category["title"], section["id"],
                        "recycling" if common else None,
                        "regional_group" if common else "unmapped",
                        COMMON_NOTE if common else UNMAPPED_NOTE))
            for region in regions:
                db.execute("INSERT INTO region VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", (
                    region["id"], region["district"], region.get("areaName", ""),
                    region.get("targetArea", ""), region.get("placeType", ""),
                    region.get("place", ""), region.get("bulkPlace", ""),
                    region.get("noCollection", ""), region.get("department", ""),
                    region.get("phone", ""), region.get("dataDate", "")))
                for kind in WASTE_TYPES:
                    detail = region["waste"][kind]
                    days, start, end, offset, status, notes = normalize_schedule(detail)
                    cursor = db.execute(
                        "INSERT INTO disposal_schedule (region_id, waste_type_id, "
                        "raw_weekdays, raw_start, raw_end, start_minute, end_minute, "
                        "end_day_offset, status, method, remarks) "
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", (
                            region["id"], kind, detail.get("weekdays", ""),
                            detail.get("start", ""), detail.get("end", ""),
                            start, end, offset, status, detail.get("method", ""), notes))
                    db.executemany("INSERT INTO schedule_day VALUES (?, ?)",
                                   [(cursor.lastrowid, day) for day in days])
            if db.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
                raise ValueError("Database integrity check failed")
            if db.execute("PRAGMA foreign_key_check").fetchall():
                raise ValueError("Foreign key check failed")
        temporary.replace(destination)
    finally:
        if temporary.exists():
            temporary.unlink()
    return destination


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    project = Path(__file__).resolve().parents[1]
    destination = args.output or project / "app/src/main/assets/alarm_schedule.db"
    build_database(project, destination)
    with closing(sqlite3.connect(destination)) as db:
        for table in ("region", "category", "disposal_schedule", "schedule_day"):
            print(f"{table}: {db.execute('SELECT COUNT(*) FROM ' + table).fetchone()[0]}")
        print("districts:", db.execute("SELECT COUNT(DISTINCT district) FROM region").fetchone()[0])
        print("statuses:", db.execute(
            "SELECT status, COUNT(*) FROM disposal_schedule GROUP BY status").fetchall())
    print(f"Created {destination}")


if __name__ == "__main__":
    main()
