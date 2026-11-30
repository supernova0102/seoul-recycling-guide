package com.mpteam4.seoulrecyclingguide;

import static org.junit.Assert.assertEquals;

import com.mpteam4.seoulrecyclingguide.model.RegionArea;

import org.junit.Test;

public class RegionAreaLabelTest {
    @Test
    public void plusSeparatedNeighborhoodsAreReadableWithoutChangingTheSource() {
        RegionArea area = area("성동구", "2권역", "사근동+행당1동+행당2동+응봉동");

        assertEquals("2권역 · 4개 지역", area.summaryLabel());
        assertEquals("2권역\n포함 지역\n• 사근동  • 행당1동  • 행당2동\n• 응봉동",
                area.selectionLabel());
        assertEquals("사근동+행당1동+행당2동+응봉동", area.targetArea);
    }

    @Test
    public void missingScopeIsNotPresentedAsTheWholeDistrict() {
        RegionArea area = area("종로구", "없음", "없음");

        assertEquals("관리구역 정보 없음", area.summaryLabel());
        assertEquals("관리구역 정보 없음", area.selectionLabel());
    }

    @Test
    public void commaInsideNeighborhoodNameIsNotSplit() {
        RegionArea area = area("동대문구", "서울특별시 동대문구",
                "제기동,청량리동,이문1,2동");

        assertEquals("서울특별시 동대문구 · 3개 지역", area.summaryLabel());
        assertEquals("서울특별시 동대문구\n포함 지역\n• 제기동  • 청량리동  • 이문1,2동",
                area.selectionLabel());
    }

    private RegionArea area(String district, String name, String target) {
        return new RegionArea("id", district, name, target, "", "", "", "", "", "", "");
    }
}
