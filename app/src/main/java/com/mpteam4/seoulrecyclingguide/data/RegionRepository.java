package com.mpteam4.seoulrecyclingguide.data;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.RegionSchedule;

import java.util.ArrayList;
import java.util.List;

public final class RegionRepository implements AutoCloseable {
    private final RegionDatabaseHelper helper;

    public RegionRepository(Context context) {
        helper = new RegionDatabaseHelper(context);
    }

    public List<String> districts() {
        List<String> districts = new ArrayList<>();
        try (Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT DISTINCT district FROM region_area ORDER BY district", null)) {
            while (cursor.moveToNext()) {
                districts.add(cursor.getString(0));
            }
        }
        return districts;
    }

    public List<RegionArea> areas(String district) {
        List<RegionArea> areas = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor cursor = db.query("region_area", null, "district = ?",
                new String[]{district}, null, null, "target_area, area_name, management_id")) {
            while (cursor.moveToNext()) {
                areas.add(readArea(cursor));
            }
        }
        return areas;
    }

    public RegionArea area(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor cursor = db.query("region_area", null, "management_id = ?",
                new String[]{id}, null, null, null)) {
            return cursor.moveToFirst() ? readArea(cursor) : null;
        }
    }

    public List<RegionSchedule> schedules(String areaId) {
        List<RegionSchedule> schedules = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor cursor = db.query("disposal_schedule", null, "management_id = ?",
                new String[]{areaId}, null, null,
                "CASE waste_type WHEN 'general' THEN 0 WHEN 'food' THEN 1 "
                        + "WHEN 'recycling' THEN 2 ELSE 3 END")) {
            while (cursor.moveToNext()) {
                schedules.add(new RegionSchedule(
                        value(cursor, "waste_type"), value(cursor, "method"),
                        value(cursor, "weekdays"), value(cursor, "start_time"),
                        value(cursor, "end_time")));
            }
        }
        return schedules;
    }

    private RegionArea readArea(Cursor cursor) {
        return new RegionArea(
                value(cursor, "management_id"), value(cursor, "district"),
                value(cursor, "area_name"), value(cursor, "target_area"),
                value(cursor, "place_type"), value(cursor, "place"),
                value(cursor, "bulk_place"), value(cursor, "no_collection"),
                value(cursor, "department"), value(cursor, "phone"),
                value(cursor, "data_date"));
    }

    private String value(Cursor cursor, String column) {
        return cursor.getString(cursor.getColumnIndexOrThrow(column));
    }

    @Override
    public void close() {
        helper.close();
    }
}
