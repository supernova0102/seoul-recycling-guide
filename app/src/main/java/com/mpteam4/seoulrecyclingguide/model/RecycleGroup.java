package com.mpteam4.seoulrecyclingguide.model;

/**
 * ExpandableListView 의 그룹 한 행에 바인딩하는 데이터.
 *
 * <p>품목 그룹({@link RecycleCategory}) 과 그것이 속한 대분류({@link RecycleSection}) 를
 * 함께 들고 있어서, 화면을 스크롤할 때 대분류 제목을 그룹 위에 한 번만 보여주는지
 * 판단하는 데 사용한다.</p>
 */
public final class RecycleGroup {

    private final int sectionIndex;
    private final RecycleSection section;
    private final RecycleCategory category;

    public RecycleGroup(int sectionIndex, RecycleSection section, RecycleCategory category) {
        this.sectionIndex = sectionIndex;
        this.section = section;
        this.category = category;
    }

    public int getSectionIndex() {
        return sectionIndex;
    }

    public RecycleSection getSection() {
        return section;
    }

    public RecycleCategory getCategory() {
        return category;
    }

    public String getSectionLabel() {
        return section == null ? "" : section.getLabel();
    }

    public String getSectionTitle() {
        return section == null ? "" : section.getTitle();
    }
}
