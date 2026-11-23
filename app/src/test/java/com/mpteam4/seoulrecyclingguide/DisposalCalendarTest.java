package com.mpteam4.seoulrecyclingguide;

import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar;
import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar.Entry;
import com.mpteam4.seoulrecyclingguide.model.DisposalHolidayRules;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class DisposalCalendarTest {
    private Entry entry(String id, int isoDay, int start, int end, int offset) {
        return new Entry(id, id, isoDay, start, end, offset, false, "2026-05-21");
    }

    @Test public void sundayMapsToIsoSeven() {
        List<Entry> result = DisposalCalendar.entriesOn(Arrays.asList(
                entry("sunday", 7, 1080, 1200, 0), entry("monday", 1, 1080, 1200, 0)),
                DisposalCalendar.date(2026, 10, 22));
        assertEquals(1, result.size());
        assertEquals("sunday", result.get(0).categoryId);
    }

    @Test public void overlappingCategoriesAreKeptAndSortedByTime() {
        List<Entry> result = DisposalCalendar.entriesOn(Arrays.asList(
                entry("plastic", 3, 1140, 1320, 0), entry("food", 3, 1080, 1200, 0),
                entry("paper", 3, 1080, 1200, 0), entry("other", 4, 1080, 1200, 0)),
                DisposalCalendar.date(2026, 10, 18));
        assertEquals(3, result.size());
        assertEquals("food", result.get(0).categoryId);
        assertEquals("plastic", result.get(2).categoryId);
    }

    @Test public void leapYearAndMonthOffsetsAreCorrect() {
        assertEquals(29, DisposalCalendar.daysInMonth(2028, 1));
        assertEquals(28, DisposalCalendar.daysInMonth(2027, 1));
        assertEquals(0, DisposalCalendar.firstDayOffset(2026, 10));
        assertEquals(5, DisposalCalendar.firstDayOffset(2027, 0));
    }

    @Test public void overnightWindowIsExplicitAndBelongsToStartDay() {
        Entry night = entry("night", 5, 1200, 300, 1);
        assertEquals("20:00 ~ 다음 날 05:00", DisposalCalendar.timeWindow(night));
        assertEquals(0, DisposalCalendar.entriesOn(Collections.singletonList(night),
                DisposalCalendar.date(2026, 10, 21)).size());
    }

    @Test public void christmasIsExcludedOnlyForRegionsWithMatchingRules() {
        List<Entry> friday = Arrays.asList(entry("food", 5, 1080, 1200, 0),
                entry("plastic", 5, 1080, 1200, 0));
        java.util.Calendar christmas = DisposalCalendar.date(2026, 11, 25);
        DisposalCalendar.Day closed = DisposalCalendar.scheduleOn(friday, christmas,
                new DisposalHolidayRules("공휴일, 일요일"));
        assertTrue(closed.entries.isEmpty());
        assertEquals("성탄절", closed.exclusion.holidayName);
        assertFalse(closed.exclusion.previousDay);
        assertEquals(2, DisposalCalendar.scheduleOn(friday, christmas,
                new DisposalHolidayRules("별도안내")).entries.size());
    }

    @Test public void eveAndHolidayAreDifferentDates() {
        DisposalHolidayRules rules = new DisposalHolidayRules("설 명절+추석 명절+공휴일 전날");
        List<Entry> entries = Arrays.asList(entry("plastic", 4, 1080, 1200, 0),
                entry("plastic", 5, 1080, 1200, 0));
        DisposalCalendar.Day eve = DisposalCalendar.scheduleOn(entries, DisposalCalendar.date(2026, 11, 24), rules);
        assertTrue(eve.entries.isEmpty());
        assertTrue(eve.exclusion.previousDay);
        DisposalCalendar.Day holiday = DisposalCalendar.scheduleOn(entries, DisposalCalendar.date(2026, 11, 25), rules);
        assertEquals(1, holiday.entries.size());
        assertNull(holiday.exclusion);
    }

    @Test public void weekdayConditionUsesTheHolidayWeekday() {
        DisposalHolidayRules rules = new DisposalHolidayRules("매주 토요일, 공휴일(수, 목인 경우) 전일, 설 및 추석 명절");
        assertEquals("어린이날", rules.exclusionOn(DisposalCalendar.date(2027, 4, 4)).holidayName);
        assertNull(rules.exclusionOn(DisposalCalendar.date(2026, 11, 24)));
        assertEquals("추석 연휴", rules.exclusionOn(DisposalCalendar.date(2027, 8, 15)).holidayName);
    }

    @Test public void substituteHolidayAndNewYearBoundaryUsePublishedDates() {
        DisposalHolidayRules allHolidays = new DisposalHolidayRules("법정공휴일");
        assertEquals("제헌절 대체공휴일", allHolidays.exclusionOn(DisposalCalendar.date(2027, 6, 19)).holidayName);
        assertNull(allHolidays.exclusionOn(DisposalCalendar.date(2027, 6, 18)));
        assertNull(allHolidays.exclusionOn(DisposalCalendar.date(2028, 0, 1)));
        DisposalHolidayRules eves = new DisposalHolidayRules("공휴일 전일");
        assertEquals("신정", eves.exclusionOn(DisposalCalendar.date(2027, 11, 31)).holidayName);
    }

    @Test public void noSelectionProducesNoEvents() {
        assertTrue(DisposalCalendar.entriesOn(Collections.emptyList(),
                DisposalCalendar.date(2026, 10, 20)).isEmpty());
    }
}
