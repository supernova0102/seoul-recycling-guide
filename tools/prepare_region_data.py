"""Convert the public Seoul waste CSV (CP949) to the app's UTF-8 asset.

Usage: python tools/prepare_region_data.py INPUT.csv
"""

import csv
import json
import sys
from pathlib import Path


TYPES = {
    "general": ("생활쓰레기배출방법", "생활쓰레기배출요일", "생활쓰레기배출시작시각", "생활쓰레기배출종료시각"),
    "food": ("음식물쓰레기배출방법", "음식물쓰레기배출요일", "음식물쓰레기배출시작시각", "음식물쓰레기배출종료시각"),
    "recycling": ("재활용품배출방법", "재활용품배출요일", "재활용품배출시작시각", "재활용품배출종료시각"),
    "bulk": ("일시적다량폐기물배출방법", None, "일시적다량폐기물배출시작시각", "일시적다량폐기물배출종료시각"),
}


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python tools/prepare_region_data.py INPUT.csv")

    source = Path(sys.argv[1])
    destination = Path(__file__).resolve().parents[1] / "app/src/main/assets/region_disposal.json"
    with source.open("r", encoding="cp949", newline="") as stream:
        reader = csv.DictReader(stream)
        expected = {"관리번호", "시도명", "시군구명", "관리구역명", "관리구역대상지역명", "배출장소유형", "배출장소", "미수거일", "관리부서명", "관리부서전화번호", "데이터기준일자"}
        expected.update(field for columns in TYPES.values() for field in columns if field)
        expected.add("일시적다량폐기물배출장소")
        missing = expected - set(reader.fieldnames or ())
        if missing:
            raise ValueError(f"Missing CSV columns: {sorted(missing)}")

        records = []
        seen_ids = set()
        for row in reader:
            record_id = row["관리번호"].strip()
            if not record_id or record_id in seen_ids:
                raise ValueError(f"Missing or duplicate management ID: {record_id}")
            if row["시도명"].strip() != "서울특별시":
                raise ValueError(f"Unexpected city for {record_id}")
            seen_ids.add(record_id)

            waste = {}
            for kind, (method, weekdays, start, end) in TYPES.items():
                waste[kind] = {
                    "method": row[method].strip(),
                    "weekdays": row[weekdays].strip() if weekdays else "",
                    "start": row[start].strip(),
                    "end": row[end].strip(),
                }

            records.append({
                "id": record_id,
                "district": row["시군구명"].strip(),
                "areaName": row["관리구역명"].strip(),
                "targetArea": row["관리구역대상지역명"].strip(),
                "placeType": row["배출장소유형"].strip(),
                "place": row["배출장소"].strip(),
                "bulkPlace": row["일시적다량폐기물배출장소"].strip(),
                "noCollection": row["미수거일"].strip(),
                "department": row["관리부서명"].strip(),
                "phone": row["관리부서전화번호"].strip(),
                "dataDate": row["데이터기준일자"].strip(),
                "waste": waste,
            })

    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(
        json.dumps({"city": "서울특별시", "records": records}, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"Wrote {len(records)} regions to {destination}")


if __name__ == "__main__":
    main()
