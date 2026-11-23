package com.mpteam4.seoulrecyclingguide.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.mpteam4.seoulrecyclingguide.model.DisposalHolidayRules;
import com.mpteam4.seoulrecyclingguide.model.DisposalHolidayRules.Holiday;
import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule.HolidayStatus;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads public holiday data already saved on the device, by Seoul calendar month. */
public final class HolidayRepository {
    private final SharedPreferences cache;

    public HolidayRepository(Context context) {
        cache = context.getApplicationContext().getSharedPreferences("public_holidays", Context.MODE_PRIVATE);
    }

    public static int monthKey(Calendar month) {
        return month.get(Calendar.YEAR) * 100 + month.get(Calendar.MONTH) + 1;
    }

    public static int nextMonthKey(Calendar month) {
        Calendar next = (Calendar) month.clone();
        next.add(Calendar.MONTH, 1);
        return monthKey(next);
    }

    private static String cacheKey(int month) {
        return "month_" + month;
    }

    public static final class Month {
        public final long fetchedAt;
        public final Map<Integer, List<Holiday>> dates;

        private Month(long fetchedAt, Map<Integer, List<Holiday>> dates) {
            this.fetchedAt = fetchedAt;
            this.dates = dates;
        }
    }

    public HolidayStatus publicHolidayStatus(Calendar date) {
        int month = monthKey(date);
        int day = month * 100 + date.get(Calendar.DAY_OF_MONTH);
        if (DisposalHolidayRules.isBundledHoliday(day)) return HolidayStatus.HOLIDAY;
        Month saved = savedMonth(month);
        if (saved != null) {
            return saved.dates.containsKey(day) ? HolidayStatus.HOLIDAY : HolidayStatus.NON_HOLIDAY;
        }
        return DisposalHolidayRules.hasBundledMonth(month) ? HolidayStatus.NON_HOLIDAY : HolidayStatus.UNKNOWN;
    }

    public Month savedMonth(int month) {
        String saved = cache.getString(cacheKey(month), null);
        if (saved == null) return null;
        try {
            JSONObject json = new JSONObject(saved);
            Map<Integer, List<Holiday>> dates = new HashMap<>();
            JSONArray items = json.getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                int date = item.getInt("date");
                String name = item.getString("name");
                dates.computeIfAbsent(date, ignored -> new ArrayList<>()).add(Holiday.fromOfficialName(name));
            }
            return new Month(json.getLong("fetchedAt"), dates);
        } catch (JSONException error) {
            return null;
        }
    }
}
