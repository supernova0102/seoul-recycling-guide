package com.mpteam4.seoulrecyclingguide;

import android.content.Context;
import android.content.SharedPreferences;

import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class NotificationPreferences {

    private static final String PREFS_NAME = "seoul_recycling";
    private static final String REMINDERS_NAME = "personal_disposal_reminders";

    private final SharedPreferences preferences;
    private final SharedPreferences reminders;
    private final SharedPreferences weekly;

    public NotificationPreferences(Context context) {
        preferences = context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );
        reminders = context.getSharedPreferences(REMINDERS_NAME, Context.MODE_PRIVATE);
        weekly = context.getSharedPreferences("weekly_disposal_reminder", Context.MODE_PRIVATE);
    }

    long reminderAt(int day) {
        return reminders.getLong(String.valueOf(day), 0);
    }

    boolean setReminderAt(int day, long when) {
        String key = String.valueOf(day);
        SharedPreferences.Editor edit = reminders.edit();
        return (when == 0 ? edit.remove(key) : edit.putLong(key, when)).commit();
    }

    Map<Integer, Long> reminders() {
        Map<Integer, Long> result = new HashMap<>();
        for (Map.Entry<String, ?> entry : reminders.getAll().entrySet()) {
            result.put(Integer.parseInt(entry.getKey()), (Long) entry.getValue());
        }
        return result;
    }

    WeeklyDisposalReminder.Setting weeklyReminder() {
        String value = weekly.getString("rule", null);
        if (value == null) return null;
        String[] fields = value.split(":");
        if (fields.length != 3) return null;
        try {
            WeeklyReminderRule rule = new WeeklyReminderRule(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]));
            return new WeeklyDisposalReminder.Setting(rule, Long.parseLong(fields[2]));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    boolean setWeeklyReminder(WeeklyDisposalReminder.Setting setting) {
        SharedPreferences.Editor edit = weekly.edit();
        if (setting == null) return edit.remove("rule").commit();
        return edit.putString("rule", setting.rule.weekdays + ":" + setting.rule.minute + ":" + setting.nextAt).commit();
    }

    void addReminderListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        reminders.registerOnSharedPreferenceChangeListener(listener);
        weekly.registerOnSharedPreferenceChangeListener(listener);
    }

    void removeReminderListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        reminders.unregisterOnSharedPreferenceChangeListener(listener);
        weekly.unregisterOnSharedPreferenceChangeListener(listener);
    }

    public Set<String> getCalendarCategoryIds() {
        Set<String> saved = preferences.getStringSet(
                "calendar_category_ids", Collections.singleton("recycling"));
        return saved == null ? new HashSet<>() : new HashSet<>(saved);
    }

    public void setCalendarCategoryIds(Set<String> ids) {
        preferences.edit().putStringSet("calendar_category_ids", new HashSet<>(ids)).apply();
    }
}