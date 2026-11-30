package com.mpteam4.seoulrecyclingguide.model;

public final class RegionArea {
    public final String id;
    public final String district;
    public final String areaName;
    public final String targetArea;
    public final String placeType;
    public final String place;
    public final String bulkPlace;
    public final String noCollection;
    public final String department;
    public final String phone;
    public final String dataDate;

    public RegionArea(String id, String district, String areaName, String targetArea,
                      String placeType, String place, String bulkPlace, String noCollection,
                      String department, String phone, String dataDate) {
        this.id = id;
        this.district = district;
        this.areaName = areaName;
        this.targetArea = targetArea;
        this.placeType = placeType;
        this.place = place;
        this.bulkPlace = bulkPlace;
        this.noCollection = noCollection;
        this.department = department;
        this.phone = phone;
        this.dataDate = dataDate;
    }

    public String selectionLabel() {
        String name = clean(areaName);
        String target = clean(targetArea);
        if (name.isEmpty() && target.isEmpty()) {
            return "관리구역 정보 없음";
        }
        if (target.isEmpty() || name.equals(target)) {
            return name.isEmpty() ? target : name;
        }
        String[] parts = splitTargets(target);
        String detail = parts.length > 1 ? "포함 지역\n" + formatTargets(parts) : target;
        return name.isEmpty() ? detail : name + "\n" + detail;
    }

    public String summaryLabel() {
        String name = clean(areaName);
        String target = clean(targetArea);
        if (name.isEmpty() && target.isEmpty()) {
            return "관리구역 정보 없음";
        }
        if (target.isEmpty() || name.equals(target)) {
            return name.isEmpty() ? target : name;
        }
        String[] parts = splitTargets(target);
        if (parts.length == 1) {
            return name.isEmpty() ? target : name + " · " + target;
        }
        String scope = parts.length + "개 지역";
        return name.isEmpty() ? clean(parts[0]) + " 외 " + (parts.length - 1) + "개 지역"
                : name + " · " + scope;
    }

    private static String[] splitTargets(String target) {
        // Some source rows use commas. A comma inside "이문1,2동" is part of one name.
        return target.split("\\+|(?<=동),\\s*");
    }

    private static String formatTargets(String[] parts) {
        StringBuilder label = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = clean(parts[i]);
            if (part.isEmpty()) {
                continue;
            }
            if (label.length() > 0) {
                label.append(i % 3 == 0 ? "\n" : "  ");
            }
            label.append("• ").append(part);
        }
        return label.toString();
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        return text.isEmpty() || "없음".equals(text) || "null".equalsIgnoreCase(text)
                ? "" : text;
    }
}
