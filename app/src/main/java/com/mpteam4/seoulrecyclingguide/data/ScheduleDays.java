package com.mpteam4.seoulrecyclingguide.data;

import java.util.Calendar;

public final class ScheduleDays {
    private static final String[] DAYS = {"", "일", "월", "화", "수", "목", "금", "토"};

    private ScheduleDays() {
    }

    /** Checks only the weekday; free-text holiday exceptions are shown separately. */
    public static boolean includes(String weekdays, int calendarDayOfWeek) {
        if (weekdays == null || calendarDayOfWeek < Calendar.SUNDAY
                || calendarDayOfWeek > Calendar.SATURDAY) {
            return false;
        }
        String day = DAYS[calendarDayOfWeek];
        for (String token : weekdays.split("\\+")) {
            if (day.equals(token.trim())) {
                return true;
            }
        }
        return false;
    }
}
