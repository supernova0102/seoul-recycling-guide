package com.mpteam4.seoulrecyclingguide.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 품목 하나의 상세 안내. (ExpandableListView 의 자식 한 행)
 *
 * <p>예를 들어 "비대상 품목" 이라는 제목 아래에 해당 품목 목록({@link #getLines()})과
 * ※ 표시 사항({@link #getNotices()}), 배출 요령({@link #getDisposals()}) 을 담는다.</p>
 */
public final class RecycleDetail {

    private final String heading;
    private final List<String> lines;
    private final List<String> notices;
    private final List<RecycleDisposal> disposals;
    private final String regionWasteType;

    public RecycleDetail(
            String heading,
            List<String> lines,
            List<String> notices,
            List<RecycleDisposal> disposals,
            String regionWasteType) {
        this.heading = heading == null ? "" : heading.trim();
        this.lines = lines == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(lines));
        this.notices = notices == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(notices));
        this.disposals = disposals == null
                ? Collections.<RecycleDisposal>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(disposals));
        this.regionWasteType = regionWasteType;
    }

    /** "비대상 품목", "종이팩(살균팩, 멸균팩)" 같은 소제목. */
    public String getHeading() {
        return heading;
    }

    /** 개조식으로 적힌 품목/배출 요령 목록. */
    public List<String> getLines() {
        return lines;
    }

    /** ※ 로 표시되는 참고 사항(비해당 품목, 예시 품목 등). */
    public List<String> getNotices() {
        return notices;
    }

    /** 이 안내에서 지켜야 할 배출 방법들. */
    public List<RecycleDisposal> getDisposals() {
        return disposals;
    }

    /** 지역 정기 일정에 연결할 배출 유형. none은 별도 수거 또는 조건별 배출이다. */
    public String getRegionWasteType() {
        return regionWasteType;
    }

    public boolean isEmpty() {
        return heading.isEmpty() && lines.isEmpty() && notices.isEmpty() && disposals.isEmpty();
    }
}
