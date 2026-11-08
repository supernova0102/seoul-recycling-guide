package com.mpteam4.seoulrecyclingguide;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.mpteam4.seoulrecyclingguide.data.ScheduleDays;

import org.junit.Test;

import java.util.Calendar;

public class ScheduleDaysTest {
    @Test
    public void matchesWeekdayTokensRegardlessOfOrder() {
        assertTrue(ScheduleDays.includes("목+수+화+월+일", Calendar.SUNDAY));
        assertTrue(ScheduleDays.includes("월+수+금", Calendar.WEDNESDAY));
        assertFalse(ScheduleDays.includes("월+수+금", Calendar.TUESDAY));
    }

    @Test
    public void missingOrUnknownDaysAreNotScheduled() {
        assertFalse(ScheduleDays.includes("", Calendar.MONDAY));
        assertFalse(ScheduleDays.includes(null, Calendar.MONDAY));
        assertFalse(ScheduleDays.includes("월+수+금", 0));
    }
}
