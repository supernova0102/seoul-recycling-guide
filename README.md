# seoul-recycling-guide
모바일프로그래밍 4팀의 프로젝트입니다

## 지역별 배출 안내

`feature/region-category-guide`의 지역 기능은 제공받은 서울 생활쓰레기 CSV를 앱의 UTF-8 JSON 자산으로 변환해 사용합니다. 원본은 CP949로 읽으며, 갱신할 때는 아래 명령을 실행합니다.

```powershell
python tools/prepare_region_data.py 'C:\path\to\생활쓰레기배출정보_서울특별시.csv'
```

앱 첫 실행 시 `RegionDatabaseHelper`가 `region_disposal.json`을 SQLite의 `region_area`(관리구역)와 `disposal_schedule`(일반·음식물·재활용·일시적 다량 폐기물) 테이블로 가져옵니다. 자산을 갱신하면 `RegionDatabaseHelper.DB_VERSION`도 올려야 설치된 앱의 DB가 갱신됩니다.

거주지 선택은 자치구 다음에 관리구역을 고르며, `관리번호`를 `selected_area_id`로 저장합니다. 기존 `address` 설정은 자치구 표시용으로 유지합니다. 홈은 **오늘 시작하는 정기 배출 요일**만 계산합니다. CSV의 `미수거일`은 자유 서술형이라 공휴일·동별 예외를 자동 판정하지 않고 원문을 함께 보여줍니다. `일시적다량폐기물`에는 요일 열이 없어 정기 일정으로 취급하지 않습니다.

현재 자산은 관리구역 85건, 자치구 23곳을 포함합니다. 강동구와 도봉구는 제공 자료에 없어 선택 목록에 표시하지 않습니다. 세부 재활용 품목의 배출 방법은 팀의 `categoryguide` 브랜치가 담당하며, 이 CSV는 지역별 일반·음식물·재활용 일정과 방법을 제공합니다.
