package com.mpteam4.seoulrecyclingguide;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.mpteam4.seoulrecyclingguide.data.HolidayRepository;
import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule;
import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule.HolidayStatus;

import java.util.Calendar;

/** Holds one rule and arms only the next eligible occurrence. */
final class WeeklyDisposalReminder {
    static final String ACTION = "com.mpteam4.seoulrecyclingguide.WEEKLY_DISPOSAL_REMINDER";
    private static final int REQUEST_CODE = 901;

    private WeeklyDisposalReminder() { }

    static final class Setting {
        final WeeklyReminderRule rule;
        final long nextAt;

        Setting(WeeklyReminderRule rule, long nextAt) {
            this.rule = rule;
            this.nextAt = nextAt;
        }
    }

    static boolean save(Context context, WeeklyReminderRule rule) {
        if (!PersonalDisposalReminder.canSchedule(context) || !PersonalDisposalReminder.canNotify(context)) {
            return false;
        }
        HolidayRepository holidays = new HolidayRepository(context);
        long nextAt = rule.nextAfter(System.currentTimeMillis(), holidays::publicHolidayStatus);
        return replace(context, new Setting(rule, nextAt));
    }

    static boolean cancel(Context context) {
        return replace(context, null);
    }

    static void restore(Context context) {
        if (!PersonalDisposalReminder.canSchedule(context)) return;
        Setting setting = new NotificationPreferences(context).weeklyReminder();
        if (setting == null) return;
        HolidayRepository holidays = new HolidayRepository(context);
        long nextAt = setting.rule.nextAfter(System.currentTimeMillis(), holidays::publicHolidayStatus);
        replace(context, new Setting(setting.rule, nextAt));
    }

    static void deliver(Context context) {
        Setting setting = new NotificationPreferences(context).weeklyReminder();
        long now = System.currentTimeMillis();
        if (setting == null || setting.nextAt == 0 || setting.nextAt > now) return;
        HolidayRepository holidays = new HolidayRepository(context);
        Calendar plannedDate = PersonalDisposalReminder.dateOf(setting.nextAt);
        boolean currentDay = PersonalDisposalReminder.dayKey(plannedDate)
                == PersonalDisposalReminder.dayKey(PersonalDisposalReminder.dateOf(now));
        long following = setting.rule.nextAfter(now, holidays::publicHolidayStatus);
        replace(context, new Setting(setting.rule, following));
        // A clock jump, or a change to the local holiday data, must not send a stale reminder.
        if (currentDay && setting.rule.matchesDay(plannedDate)
                && holidays.publicHolidayStatus(plannedDate) == HolidayStatus.NON_HOLIDAY) {
            PersonalDisposalReminder.postNotification(context, setting.nextAt, REQUEST_CODE,
                    R.string.notification_weekly_notice);
        }
    }

    private static boolean replace(Context context, Setting setting) {
        NotificationPreferences preferences = new NotificationPreferences(context);
        Setting old = preferences.weeklyReminder();
        long nextAt = setting == null ? 0 : setting.nextAt;
        if (nextAt > 0 && !schedule(context, nextAt)) return false;
        if (!preferences.setWeeklyReminder(setting)) {
            preferences.setWeeklyReminder(old);
            if (old != null && old.nextAt > System.currentTimeMillis()) schedule(context, old.nextAt);
            else cancelOperation(context);
            return false;
        }
        if (nextAt == 0) cancelOperation(context);
        return true;
    }

    private static boolean schedule(Context context, long when) {
        // The same PendingIntent replaces the previous occurrence in AlarmManager.
        return PersonalDisposalReminder.scheduleOperation(context, when,
                operation(context, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    private static void cancelOperation(Context context) {
        PersonalDisposalReminder.cancelOperation(context, operation(context, PendingIntent.FLAG_NO_CREATE));
    }

    private static PendingIntent operation(Context context, int flags) {
        Intent intent = new Intent(context, PersonalDisposalReminder.Receiver.class).setAction(ACTION);
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }
}
