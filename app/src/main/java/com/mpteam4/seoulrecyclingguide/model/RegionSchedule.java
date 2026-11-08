package com.mpteam4.seoulrecyclingguide.model;

public final class RegionSchedule {
    public final String wasteType;
    public final String method;
    public final String weekdays;
    public final String start;
    public final String end;

    public RegionSchedule(String wasteType, String method, String weekdays, String start, String end) {
        this.wasteType = wasteType;
        this.method = method;
        this.weekdays = weekdays;
        this.start = start;
        this.end = end;
    }
}
