package com.mpteam4.seoulrecyclingguide.model;

import java.util.Calendar;
import java.util.function.Function;

public final class WeeklyReminderRule {
    public enum HolidayStatus { HOLIDAY, NON_HOLIDAY, UNKNOWN }

    public final int weekdays;
    public final int minute;

    public WeeklyReminderRule(int weekdays, int minute) {
        if (weekdays <= 0 || weekdays > 0x7f || minute < 0 || minute >= 24 * 60) {
            throw new IllegalArgumentException("Invalid weekly reminder");
        }
        this.weekdays = weekdays;
        this.minute = minute;
    }

    public boolean matchesDay(Calendar date) {
        // Monday is bit zero and Sunday is bit six.
        int index = (date.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        return (weekdays & (1 << index)) != 0;
    }

    /** Returns zero if the next eligible date is outside the known holiday data. */
    public long nextAfter(long after, Function<Calendar, HolidayStatus> holidayStatus) {
        Calendar date = Calendar.getInstance(DisposalCalendar.SEOUL);
        date.setTimeInMillis(after);
        date.set(Calendar.HOUR_OF_DAY, minute / 60);
        date.set(Calendar.MINUTE, minute % 60);
        date.set(Calendar.SECOND, 0);
        date.set(Calendar.MILLISECOND, 0);
        while (true) {
            long candidate = date.getTimeInMillis();
            if (candidate > after && matchesDay(date)) {
                HolidayStatus status = holidayStatus.apply(date);
                if (status == HolidayStatus.UNKNOWN) return 0;
                if (status == HolidayStatus.NON_HOLIDAY) return candidate;
            }
            date.add(Calendar.DAY_OF_MONTH, 1);
        }
    }
}
