package com.mpteam4.seoulrecyclingguide;

import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar;
import com.mpteam4.seoulrecyclingguide.model.DisposalHolidayRules;
import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule;
import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule.HolidayStatus;

import org.junit.Test;

import java.util.Calendar;

import static org.junit.Assert.assertEquals;

public class WeeklyReminderRuleTest {
    @Test public void christmasAndNewYearSkipToTheNextMatchingFriday() {
        WeeklyReminderRule friday = new WeeklyReminderRule(1 << 4, 20 * 60);
        assertEquals(at(2027, Calendar.JANUARY, 8, 20),
                friday.nextAfter(at(2026, Calendar.DECEMBER, 24, 12), this::holidayStatus));
    }

    @Test public void theJustDeliveredOccurrenceIsNotScheduledAgain() {
        WeeklyReminderRule mondayAndWednesday = new WeeklyReminderRule((1 << 0) | (1 << 2), 18 * 60);
        assertEquals(at(2026, Calendar.NOVEMBER, 23, 18),
                mondayAndWednesday.nextAfter(at(2026, Calendar.NOVEMBER, 23, 12), this::holidayStatus));
        assertEquals(at(2026, Calendar.NOVEMBER, 25, 18),
                mondayAndWednesday.nextAfter(at(2026, Calendar.NOVEMBER, 23, 18), this::holidayStatus));
    }

    @Test public void regularSundayIsEligibleButBeyondKnownDataWePause() {
        WeeklyReminderRule sunday = new WeeklyReminderRule(1 << 6, 20 * 60);
        assertEquals(at(2026, Calendar.DECEMBER, 27, 20),
                sunday.nextAfter(at(2026, Calendar.DECEMBER, 24, 12), this::holidayStatus));
        assertEquals(0, sunday.nextAfter(at(2027, Calendar.DECEMBER, 31, 12), this::holidayStatus));
    }

    private HolidayStatus holidayStatus(Calendar date) {
        int key = date.get(Calendar.YEAR) * 10000 + (date.get(Calendar.MONTH) + 1) * 100
                + date.get(Calendar.DAY_OF_MONTH);
        if (!DisposalHolidayRules.hasBundledMonth(key / 100)) return HolidayStatus.UNKNOWN;
        return DisposalHolidayRules.isBundledHoliday(key) ? HolidayStatus.HOLIDAY : HolidayStatus.NON_HOLIDAY;
    }

    private static long at(int year, int month, int day, int hour) {
        Calendar date = DisposalCalendar.date(year, month, day);
        date.set(Calendar.HOUR_OF_DAY, hour);
        return date.getTimeInMillis();
    }
}
