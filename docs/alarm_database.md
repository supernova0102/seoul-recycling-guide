# 알림용 배출 일정 데이터베이스

## 파일과 범위

- 앱에 포함되는 DB: `app/src/main/assets/alarm_schedule.db`
- 스키마: `docs/alarm_database_schema.sql`
- 재생성: 프로젝트 루트에서 `python tools/build_alarm_database.py`
- 검증: `python -m unittest discover -s tools -p test_alarm_database.py -v`

기존 `region_disposal.json`과 `data/recycle_guide.json`을 읽어 생성한 SQLite DB다.
새로운 서버나 외부 의존성은 필요하지 않다. 원본 JSON과 기존 `region_disposal.db`는 변경하지 않는다.
현재 알림 화면의 `AlarmScheduleRepository`가 이 DB를 읽어 달력과 선택일 시간대에 표시한다.
자산의 SHA-256을 파일명에 넣은 캐시 복사본을 읽기 전용으로 열어, 자산 갱신 시 이전 복사본과 구분한다.
달력에서 선택한 날짜의 1회 알림은 AlarmManager로 예약하고, 날짜별 시각은 앱 설정에 저장한다. 이 사용자 지정 알림은 지역별 배출 일정과 독립적으로 동작한다.
달력의 기본 지역은 `RegionSelection.selected()`에서 가져온다. 화면 안의 지역 변경은 메인 설정을 덮어쓰지 않는다.
선택 품목은 `NotificationPreferences`의 `calendar_category_ids` 문자열 집합으로 여러 개 저장한다.
`notification_setting` 테이블은 향후 단일 예약 설정용 구조이며 현재 달력 선택에는 사용하지 않는다.

## 시간과 데이터 해석

- 지역은 구 이름 대신 기존 `selected_area_id`와 동일한 관리구역 ID로 식별한다.
- 요일은 ISO 기준 월=1, 화=2, 수=3, 목=4, 금=5, 토=6, 일=7이다.
  Android Calendar의 일=1 체계와 다르므로 `((calendarDay + 5) % 7) + 1`로 변환한다.
- 시각은 자정부터의 분이다. 18:00은 1080, 20:00은 1200이다.
- `end_day_offset=1`이면 종료는 시작 요일의 다음 날이다. 2400·24:00은 다음 날 00:00으로 보존한다.
- 시각은 **배출 가능 시간대**이며 실제 수거차 도착 시각이 아니다. 기본 알림 시점은 배출 시작 시각으로 사용할 수 있다.
- 타임존은 Asia/Seoul이다. DB는 주간 규칙을 보관하며 다음 실제 날짜·딜레이 계산은 추후 예약 코드에서 한다.
- 공휴일·미수거일은 원문을 `region.remarks`에 저장한다. 알림 화면은 주간 일정에 날짜를 배정할 때 지역 비고의 공휴일 당일·전날, 설·추석(설 대체공휴일 포함), 노동절 예외를 적용한다. 수·목 조건은 공휴일의 요일에 적용한다.
- 이미 저장된 월별 공휴일 자료와 2026~2027년 내장 자료를 사용한다. 지역 비고에 임시공휴일 예외가 명시된 경우 저장된 자료에서 임시공휴일로 표시된 날짜에 적용한다. 다음 달 1일에 따라 이번 달 마지막 날이 제외될 수 있으므로 다음 달 자료도 읽는다.
- 내장 자료는 [2026년 월력요항](https://www.kasa.go.kr/prog/plcyBrf/brief/kor/sub01_01_04/view.do?plcyBrfNo=202), [2027년 월력요항](https://www.kasa.go.kr/prog/plcyBrf/brief/kor/sub01_01_04/view.do?plcyBrfNo=431)과 [노동절·제헌절 공휴일 지정 발표](https://openminister.mpm.go.kr/mpm/comm/newsPress/newsPressRelease/?boardId=bbs_0000000000000029&category=&cntId=4250&mode=view&pageIdx=12)를 사용한다. 내려받은 자료가 없는 달의 초기 표시와 오프라인 표시를 위한 자료다.
- 원본 자료 기준일은 `source_date`에 남긴다. 생성 시 최신 공식 규칙을 재검증하지 않았으며 오래된 자료도 존재한다.
- `metadata`에는 입력 자산의 SHA-256과 데이터 해석 정책을 기록한다.

## 테이블

| 테이블 | 역할 |
|---|---|
| region | 관리구역, 구·동/권역, 장소, 미수거 비고, 자료 기준일 |
| waste_type / category | 지역 일정 대분류 4종과 기존 안내 카테고리, 일정 연결의 근거 |
| disposal_schedule / schedule_day | 원문 일정, 정규화된 시작·종료 분, 배출 시작 요일 |
| notification_setting | 지역·카테고리 한 쌍의 사용자 설정 1개. 초기 데이터는 비어 있음 |

`alarm_schedule` 뷰는 지역·품목·요일·시간·비고를 한 번에 조회하는 창구다.
요일이 없거나 해석할 수 없는 항목도 삭제하지 않고 상태와 원문을 보존한다.

## 세부 품목 일정의 한계

`schedule_basis`는 다음을 구분한다.

- `regional_type`: 일반·음식물·재활용·일시적 다량 폐기물이라는 원본 대분류.
- `regional_group`: 종이·유리·금속캔·PET·플라스틱 용기·비닐·스티로폼 등 8개 안내 품목이 재활용 공통 일정을 참조.
  **해당 품목 전용 일정이 검증됐다는 뜻이 아니다.** `requires_category_confirmation=1`과 경고 비고를 함께 제공한다.
- `unmapped`: 의류·전지·형광등 및 조건별 재활용 불가 품목. 별도 배출처나 복수 배출 방식이 있어 자동 연결하지 않음.

`can_schedule=1`은 해석 가능한 주간 일정이 존재한다는 뜻이다. 자료의 최신성이나 품목 전용 규칙의 검증을 보장하지 않는다.
화면에는 공통 일정 참조 사실과 `remarks`를 함께 표시해야 한다.
미지원 품목, 지역 미선택, 요일·시간 부족 상태에서는 예약하지 않아야 한다.
일시적 다량 폐기물에는 정기 요일이 없으므로 자동 예약 대상이 아니다.

## 조회 예시

지역 ID와 카테고리 ID를 바인딩해 사용한다. 구 이름 하나로 임의의 동을 고르면 안 된다.

```sql
SELECT region_id, district, target_area, category_id, category_name,
       iso_weekday, start_minute, end_minute, end_day_offset,
       schedule_basis, requires_category_confirmation, source_date, remarks
FROM alarm_schedule
WHERE region_id = ? AND category_id = ? AND can_schedule = 1
ORDER BY iso_weekday;
```

예: 장위2동 관리구역 `202530700000400020` + 플라스틱 용기 `mr_06_plastic_container`.
현재 자산에서는 월·수·금 18:00~20:00이며, 재활용 공통 일정 참조 상태다.
SQL 조회는 주간 규칙과 공휴일 비고 원문을 반환한다. 날짜별 제외는 알림 화면의 달력 계산에서 적용한다.

```sql
INSERT OR REPLACE INTO notification_setting
    (id, region_id, category_id, enabled, minutes_before)
VALUES (1, ?, ?, 1, 0);
```

설정은 항상 id=1을 사용해 한 개만 보관한다. minutes_before=0이면 배출 시작 시각 기준이다.
위 SQL 설정은 향후 배출 일정 기반 리마인드용이다. 달력에서 정한 1회 알림은 앱 설정에 날짜별로 저장한다.
