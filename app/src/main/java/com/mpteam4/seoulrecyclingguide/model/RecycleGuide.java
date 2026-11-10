package com.mpteam4.seoulrecyclingguide.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * assets/data/recycle_category.json 전체에 대응하는 최상위 모델.
 */
public final class RecycleGuide {

    private final String version;
    private final String title;
    private final List<RecycleSection> sections;

    public RecycleGuide(String version, String title, List<RecycleSection> sections) {
        this.version = version == null ? "" : version.trim();
        this.title = title == null ? "" : title.trim();
        this.sections = sections == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(sections));
    }

    /** 데이터 버전. 예: "2026.02" */
    public String getVersion() {
        return version;
    }

    public String getTitle() {
        return title;
    }

    public List<RecycleSection> getSections() {
        return sections;
    }

    /** 전체 품목 그룹 수. */
    public int getCategoryCount() {
        int count = 0;
        for (RecycleSection section : sections) {
            count += section.getCategories().size();
        }
        return count;
    }
}
