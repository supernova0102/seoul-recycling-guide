package com.mpteam4.seoulrecyclingguide.model;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Weekly rules describe the day a disposal window starts, including overnight windows. */
public final class DisposalCalendar {
    public static final TimeZone SEOUL = TimeZone.getTimeZone("Asia/Seoul");

    private DisposalCalendar() { }

    public static final class Entry {
        public final String categoryId;
        public final String categoryName;
        public final int isoWeekday;
        public final int startMinute;
        public final int endMinute;
        public final int endDayOffset;
        public final boolean commonSchedule;
        public final String sourceDate;

        public Entry(String categoryId, String categoryName, int isoWeekday,
                     int startMinute, int endMinute, int endDayOffset,
                     boolean commonSchedule, String sourceDate) {
            this.categoryId = categoryId;
            this.categoryName = categoryName;
            this.isoWeekday = isoWeekday;
            this.startMinute = startMinute;
            this.endMinute = endMinute;
            this.endDayOffset = endDayOffset;
            this.commonSchedule = commonSchedule;
            this.sourceDate = sourceDate;
        }
    }

    public static Calendar date(int year, int month, int day) {
        Calendar date = new GregorianCalendar(SEOUL, Locale.KOREAN);
        date.clear();
        date.set(year, month, day, 12, 0, 0);
        return date;
    }

    public static int firstDayOffset(int year, int month) {
        return date(year, month, 1).get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;
    }

    public static int daysInMonth(int year, int month) {
        return date(year, month, 1).getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    public static List<Entry> entriesOn(List<Entry> entries, Calendar date) {
        int isoDay = ((date.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1;
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.isoWeekday == isoDay) result.add(entry);
        }
        result.sort(Comparator.comparingInt((Entry entry) -> entry.startMinute)
                .thenComparing(entry -> entry.categoryId));
        return result;
    }

    public static final class Day {
        public final List<Entry> entries;
        public final DisposalHolidayRules.Exclusion exclusion;

        private Day(List<Entry> entries, DisposalHolidayRules.Exclusion exclusion) {
            this.entries = entries;
            this.exclusion = exclusion;
        }
    }

    public static Day scheduleOn(List<Entry> entries, Calendar date, DisposalHolidayRules rules) {
        List<Entry> scheduled = entriesOn(entries, date);
        DisposalHolidayRules.Exclusion exclusion = scheduled.isEmpty() ? null : rules.exclusionOn(date);
        if (exclusion != null) scheduled.clear();
        return new Day(scheduled, exclusion);
    }

    public static String time(int minute) {
        return String.format(Locale.KOREAN, "%02d:%02d", minute / 60, minute % 60);
    }

    public static String timeWindow(Entry entry) {
        return time(entry.startMinute) + " ~ "
                + (entry.endDayOffset == 1 ? "다음 날 " : "") + time(entry.endMinute);
    }
}
