package com.mpteam4.seoulrecyclingguide.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class RegionDatabaseHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "region_disposal.db";
    // Increase when the bundled asset or database schema changes.
    private static final int DB_VERSION = 1;
    private static final String[] WASTE_TYPES = {"general", "food", "recycling", "bulk"};

    private final Context appContext;

    RegionDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        appContext = context.getApplicationContext();
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE region_area ("
                + "management_id TEXT PRIMARY KEY, district TEXT NOT NULL, "
                + "area_name TEXT NOT NULL, target_area TEXT NOT NULL, "
                + "place_type TEXT NOT NULL, place TEXT NOT NULL, bulk_place TEXT NOT NULL, "
                + "no_collection TEXT NOT NULL, department TEXT NOT NULL, "
                + "phone TEXT NOT NULL, data_date TEXT NOT NULL)");
        db.execSQL("CREATE INDEX region_area_district ON region_area(district)");
        db.execSQL("CREATE TABLE disposal_schedule ("
                + "management_id TEXT NOT NULL, waste_type TEXT NOT NULL, "
                + "method TEXT NOT NULL, weekdays TEXT NOT NULL, "
                + "start_time TEXT NOT NULL, end_time TEXT NOT NULL, "
                + "PRIMARY KEY (management_id, waste_type), "
                + "FOREIGN KEY (management_id) REFERENCES region_area(management_id) ON DELETE CASCADE)");
        importAsset(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS disposal_schedule");
        db.execSQL("DROP TABLE IF EXISTS region_area");
        onCreate(db);
    }

    private void importAsset(SQLiteDatabase db) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                appContext.getAssets().open("region_disposal.json"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                text.append(buffer, 0, count);
            }
            JSONArray records = new JSONObject(text.toString()).getJSONArray("records");
            for (int index = 0; index < records.length(); index++) {
                JSONObject record = records.getJSONObject(index);
                String id = record.getString("id");
                ContentValues area = new ContentValues();
                area.put("management_id", id);
                area.put("district", record.getString("district"));
                area.put("area_name", record.optString("areaName"));
                area.put("target_area", record.optString("targetArea"));
                area.put("place_type", record.optString("placeType"));
                area.put("place", record.optString("place"));
                area.put("bulk_place", record.optString("bulkPlace"));
                area.put("no_collection", record.optString("noCollection"));
                area.put("department", record.optString("department"));
                area.put("phone", record.optString("phone"));
                area.put("data_date", record.optString("dataDate"));
                db.insertOrThrow("region_area", null, area);

                JSONObject waste = record.getJSONObject("waste");
                for (String type : WASTE_TYPES) {
                    JSONObject detail = waste.getJSONObject(type);
                    ContentValues schedule = new ContentValues();
                    schedule.put("management_id", id);
                    schedule.put("waste_type", type);
                    schedule.put("method", detail.optString("method"));
                    schedule.put("weekdays", detail.optString("weekdays"));
                    schedule.put("start_time", detail.optString("start"));
                    schedule.put("end_time", detail.optString("end"));
                    db.insertOrThrow("disposal_schedule", null, schedule);
                }
            }
        } catch (IOException | JSONException error) {
            throw new SQLiteException("지역 배출 데이터를 불러올 수 없습니다: " + error.getMessage());
        }
    }
}
