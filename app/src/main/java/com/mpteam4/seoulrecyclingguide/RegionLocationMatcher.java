package com.mpteam4.seoulrecyclingguide;

import com.mpteam4.seoulrecyclingguide.model.RegionArea;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 주소 추정 결과를 배출구역 후보에 연결한다. 경계 데이터가 없어 순서만 조정한다. */
public final class RegionLocationMatcher {
    private RegionLocationMatcher() {
    }

    public static String district(List<String> supported, String adminArea,
                                  String subAdminArea, String locality, String addressLine) {
        if (!isSeoul(adminArea, locality, addressLine)) {
            return null;
        }
        for (String district : supported) {
            if (district.equals(clean(subAdminArea)) || district.equals(clean(locality))) {
                return district;
            }
        }
        for (String district : supported) {
            if (containsToken(subAdminArea, district)
                    || containsToken(locality, district)
                    || containsToken(addressLine, district)) {
                return district;
            }
        }
        return null;
    }

    public static boolean isSeoul(String adminArea, String locality, String addressLine) {
        String admin = clean(adminArea);
        if (!admin.isEmpty()) {
            return mentionsSeoul(admin);
        }
        return mentionsSeoul(locality) || mentionsSeoul(addressLine);
    }

    /** 지오코더가 자치구를 subLocality로 돌려줄 때 동 이름으로 표시하지 않는다. */
    public static String dong(String subLocality) {
        String value = clean(subLocality);
        return value.endsWith("동") || value.endsWith("가") ? value : "";
    }

    /** 동 이름이 정확히 등장하는 후보를 위에 놓되, 같은 구의 후보는 모두 남긴다. */
    public static List<RegionArea> rankedAreas(List<RegionArea> areas, String dong) {
        List<RegionArea> ranked = new ArrayList<>(areas);
        ranked.sort((left, right) -> Boolean.compare(
                matchesDong(right, dong), matchesDong(left, dong)));
        return ranked;
    }

    public static boolean matchesDong(RegionArea area, String dong) {
        String name = clean(dong);
        return !name.isEmpty()
                && (containsToken(area.targetArea, name)
                || containsToken(area.areaName, name));
    }

    private static boolean mentionsSeoul(String value) {
        String text = clean(value).toLowerCase(Locale.ROOT);
        return text.contains("서울") || text.contains("seoul");
    }

    private static boolean containsToken(String text, String token) {
        if (clean(text).isEmpty() || clean(token).isEmpty()) {
            return false;
        }
        return Pattern.compile("(?<![가-힣0-9A-Za-z])" + Pattern.quote(token)
                + "(?![가-힣0-9A-Za-z])").matcher(text).find();
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
