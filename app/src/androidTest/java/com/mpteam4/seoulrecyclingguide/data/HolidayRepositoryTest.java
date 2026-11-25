package com.mpteam4.seoulrecyclingguide.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar;
import com.mpteam4.seoulrecyclingguide.model.DisposalHolidayRules;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class HolidayRepositoryTest {
    @Test public void olderDownloadedDataRemainsUsableWithoutNetwork() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences cache = context.getSharedPreferences("public_holidays", Context.MODE_PRIVATE);
        String previous = cache.getString("month_209912", null);
        try {
            assertTrue(cache.edit().putString("month_209912", "{\"fetchedAt\":100,"
                    + "\"items\":[{\"date\":20991225,\"name\":\"임시공휴일\"}]}").commit());
            HolidayRepository.Month month = new HolidayRepository(context).savedMonth(209912);
            assertEquals(100, month.fetchedAt);
            DisposalHolidayRules rules = new DisposalHolidayRules("명절 및 임시공휴일",
                    Collections.singletonMap(209912, month.dates));
            assertEquals("임시공휴일", rules.exclusionOn(DisposalCalendar.date(2099, 11, 25)).holidayName);
        } finally {
            assertTrue(cache.edit().putString("month_209912", previous).commit());
        }
    }
}
