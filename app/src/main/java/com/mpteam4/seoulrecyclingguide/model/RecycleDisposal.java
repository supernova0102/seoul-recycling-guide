package com.mpteam4.seoulrecyclingguide.model;

/**
 * 하나의 배출 방법.
 *
 * <p>"소량 / 다량" 처럼 조건에 따라 배출 방법이 갈리는 경우 {@link #getCondition()} 에 조건을,
 * 일반적인 배출 요령은 {@link #DEFAULT_CONDITION} 을 사용한다.</p>
 */
public final class RecycleDisposal {

    /** 조건이 없는 배출 요령에 사용하는 기본 라벨. */
    public static final String DEFAULT_CONDITION = "배출 요령";

    private final String condition;
    private final String method;

    public RecycleDisposal(String condition, String method) {
        this.condition = condition == null ? "" : condition.trim();
        this.method = method == null ? "" : method.trim();
    }

    /** "소량", "다량" 같은 배출 조건. 없으면 "배출 요령". */
    public String getCondition() {
        return condition.isEmpty() ? DEFAULT_CONDITION : condition;
    }

    /** "종량제봉투", "특수규격마대" 같은 실제 배출 방법. */
    public String getMethod() {
        return method;
    }

    public boolean isEmpty() {
        return method.isEmpty();
    }
}
