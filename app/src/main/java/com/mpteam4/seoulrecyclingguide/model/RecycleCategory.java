package com.mpteam4.seoulrecyclingguide.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 재활용 품목 그룹. (ExpandableListView 의 그룹 한 행)
 *
 * <p>예: 🥫 금속캔, 🍾 유리병 처럼 큰 카테고리를 의미한다.</p>
 */
public final class RecycleCategory {

    private final String id;
    private final String icon;
    private final String title;
    private final String badge;
    private final List<RecycleDetail> details;

    public RecycleCategory(
            String id,
            String icon,
            String title,
            String badge,
            List<RecycleDetail> details) {
        this.id = id == null ? "" : id;
        this.icon = icon == null ? "♻️" : icon;
        this.title = title == null ? "" : title.trim();
        this.badge = badge == null ? "" : badge.trim();
        this.details = details == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(details));
    }

    public String getId() {
        return id;
    }

    /** 목록 앞에 붙이는 이모지 아이콘. */
    public String getIcon() {
        return icon;
    }

    /** 품목 그룹 이름. 예: "합성수지 용기·트레이류" */
    public String getTitle() {
        return title;
    }

    /** 그룹 행에 짧게 보여주는 배출처 힌트. 예: "종량제봉투 · 대형폐기물" */
    public String getBadge() {
        return badge;
    }

    /** 펼쳤을 때 보여주는 상세 안내들. */
    public List<RecycleDetail> getDetails() {
        return details;
    }
}
