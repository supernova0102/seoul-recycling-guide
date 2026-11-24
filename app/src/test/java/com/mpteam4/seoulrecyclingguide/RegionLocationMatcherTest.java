package com.mpteam4.seoulrecyclingguide;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.mpteam4.seoulrecyclingguide.model.RegionArea;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class RegionLocationMatcherTest {
    private final List<String> districts = Arrays.asList("강남구", "중구", "광진구");

    @Test
    public void findsDistrictOnlyWhenSeoulIsVerified() {
        assertEquals("강남구", RegionLocationMatcher.district(districts,
                "서울특별시", "강남구", "", ""));
        assertNull(RegionLocationMatcher.district(districts,
                "부산광역시", "중구", "", "부산광역시 중구"));
    }

    @Test
    public void findsDistrictInAddressLineWhenComponentsAreMissing() {
        assertEquals("광진구", RegionLocationMatcher.district(districts,
                null, null, null, "서울특별시 광진구 중곡1동"));
    }

    @Test
    public void ranksExactDongMatchWithoutDiscardingOtherAreas() {
        RegionArea other = area("1", "중곡10동");
        RegionArea matching = area("2", "중곡1동+구의2동");
        List<RegionArea> ranked = RegionLocationMatcher.rankedAreas(
                Arrays.asList(other, matching), "중곡1동");

        assertEquals(Arrays.asList(matching, other), ranked);
        assertTrue(RegionLocationMatcher.matchesDong(matching, "중곡1동"));
        assertFalse(RegionLocationMatcher.matchesDong(other, "중곡1동"));
    }

    @Test
    public void unknownDongPreservesOriginalOrder() {
        RegionArea first = area("1", "능동");
        RegionArea second = area("2", "군자동");
        assertEquals(Arrays.asList(first, second), RegionLocationMatcher.rankedAreas(
                Arrays.asList(first, second), null));
    }

    @Test
    public void districtReturnedAsSubLocalityIsNotShownAsDong() {
        assertEquals("", RegionLocationMatcher.dong("중구"));
        assertEquals("명동", RegionLocationMatcher.dong("명동"));
        assertEquals("남대문로5가", RegionLocationMatcher.dong("남대문로5가"));
        assertEquals("", RegionLocationMatcher.dong(null));
    }

    private static RegionArea area(String id, String targetArea) {
        return new RegionArea(id, "광진구", "", targetArea, "", "", "", "",
                "", "", "");
    }
}
