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
        String target = targetArea.isEmpty() || "없음".equals(targetArea)
                ? district + " 전체" : targetArea;
        if (areaName.isEmpty() || "없음".equals(areaName)) {
            return target;
        }
        return areaName + " · " + target;
    }
}
