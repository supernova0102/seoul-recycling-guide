package com.mpteam4.seoulrecyclingguide.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 안내 대분류 (예: "붙임 1 · 서울시", "붙임 2 · 환경부")
 */
public final class RecycleSection {

    private final String id;
    private final String label;
    private final String title;
    private final List<RecycleCategory> categories;

    public RecycleSection(
            String id,
            String label,
            String title,
            List<RecycleCategory> categories) {
        this.id = id == null ? "" : id;
        this.label = label == null ? "" : label.trim();
        this.title = title == null ? "" : title.trim();
        this.categories = categories == null
                ? Collections.<RecycleCategory>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(categories));
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public String getTitle() {
        return title;
    }

    public List<RecycleCategory> getCategories() {
        return categories;
    }
}
