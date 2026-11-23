package com.mpteam4.seoulrecyclingguide.model;

import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Recognizes the explicit holiday exceptions in the bundled regional schedule notes. */
public final class DisposalHolidayRules {
    private static final Pattern PUBLIC_HOLIDAY = noteTerm("법정공휴일|공휴일");
    private static final Pattern EVE = noteTerm("공휴일(?:전날|전일)");
    private static final Pattern WEDNESDAY_THURSDAY_EVE = noteTerm("공휴일\\(수,목인경우\\)전일");
    private static final Pattern SEOLLAL = noteTerm("명절|설|설날|설명절|설연휴|구정연휴");
    private static final Pattern CHUSEOK = noteTerm("명절|추석|추석명절|추석연휴");
    private static final Pattern LABOR_DAY = noteTerm("근로자의날|노동절");
    private static final Pattern TEMPORARY = noteTerm("임시공휴일");
    private static final Map<Integer, Holiday> HOLIDAYS = holidays();

    private final String note;
    private final Map<Integer, Map<Integer, List<Holiday>>> officialMonths;

    public DisposalHolidayRules(String noCollection) {
        this(noCollection, Collections.emptyMap());
    }

    public DisposalHolidayRules(String noCollection, Map<Integer, Map<Integer, List<Holiday>>> officialMonths) {
        note = noCollection == null ? "" : noCollection.replaceAll("\\s+", "");
        this.officialMonths = officialMonths;
    }

    public static boolean hasBundledMonth(int monthKey) {
        return monthKey / 100 == 2026 || monthKey / 100 == 2027;
    }

    public static boolean isBundledHoliday(int dayKey) {
        return hasBundledMonth(dayKey / 100) && HOLIDAYS.containsKey(dayKey);
    }

    public static final class Exclusion {
        public final String holidayName;
        public final boolean previousDay;

        private Exclusion(String holidayName, boolean previousDay) {
            this.holidayName = holidayName;
            this.previousDay = previousDay;
        }
    }

    public Exclusion exclusionOn(Calendar date) {
        if (note.isEmpty()) return null;
        for (Holiday today : holidaysOn(date, false)) {
            if (PUBLIC_HOLIDAY.matcher(note).find()
                    || (today.type == Type.SEOLLAL && SEOLLAL.matcher(note).find())
                    || (today.type == Type.CHUSEOK && CHUSEOK.matcher(note).find())
                    || (today.type == Type.LABOR_DAY && LABOR_DAY.matcher(note).find())
                    || (today.type == Type.TEMPORARY && TEMPORARY.matcher(note).find())) {
                return new Exclusion(today.name, false);
            }
        }

        boolean anyEve = EVE.matcher(note).find();
        boolean restrictedEve = WEDNESDAY_THURSDAY_EVE.matcher(note).find();
        if (!anyEve && !restrictedEve) return null;
        Calendar tomorrow = (Calendar) date.clone();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        int weekday = tomorrow.get(Calendar.DAY_OF_WEEK);
        if (!anyEve && weekday != Calendar.WEDNESDAY && weekday != Calendar.THURSDAY) return null;
        List<Holiday> nextHolidays = holidaysOn(tomorrow, true);
        return nextHolidays.isEmpty() ? null : new Exclusion(nextHolidays.get(0).name, true);
    }

    private static Pattern noteTerm(String terms) {
        // Match full note terms so that e.g. "공휴일 전날" does not also match "공휴일".
        return Pattern.compile("(?:^|[+,]|및)(?:" + terms + ")(?=$|[+,]|및)");
    }

    private enum Type { PUBLIC, SEOLLAL, CHUSEOK, LABOR_DAY, TEMPORARY }

    public static final class Holiday {
        final String name;
        final Type type;

        private Holiday(String name, Type type) {
            this.name = name;
            this.type = type;
        }

        public static Holiday fromOfficialName(String name) {
            String compact = name.replaceAll("\\s+", "");
            Type type = Type.PUBLIC;
            if (compact.contains("임시공휴일")) type = Type.TEMPORARY;
            else if (compact.contains("추석")) type = Type.CHUSEOK;
            else if (compact.contains("설날") || compact.contains("설연휴") || compact.contains("(설)")) {
                type = Type.SEOLLAL;
            } else if ("노동절".equals(compact) || "근로자의날".equals(compact)) {
                type = Type.LABOR_DAY;
            }
            return new Holiday(name, type);
        }
    }

    private List<Holiday> holidaysOn(Calendar date, boolean isNextDay) {
        int key = date.get(Calendar.YEAR) * 10000 + (date.get(Calendar.MONTH) + 1) * 100
                + date.get(Calendar.DAY_OF_MONTH);
        Map<Integer, List<Holiday>> official = officialMonths.get(key / 100);
        if (official != null) return official.getOrDefault(key, Collections.emptyList());
        if (key == 20280101 && !isNextDay) return Collections.emptyList();
        Holiday bundled = HOLIDAYS.get(key);
        return bundled == null ? Collections.emptyList() : Collections.singletonList(bundled);
    }

    private static void add(Map<Integer, Holiday> days, String name, Type type, int... dates) {
        Holiday holiday = new Holiday(name, type);
        for (int date : dates) days.put(date, holiday);
    }

    private static Map<Integer, Holiday> holidays() {
        // KASA 2026/2027 calendar almanacs and MPM's 2026 Labor/Constitution Day update.
        Map<Integer, Holiday> days = new HashMap<>();
        // 2028-01-01 is only used to evaluate the last day of 2027.
        add(days, "신정", Type.PUBLIC, 20260101, 20270101, 20280101);
        add(days, "설 연휴", Type.SEOLLAL, 20260216, 20260217, 20260218, 20270206, 20270207, 20270208);
        add(days, "설 대체공휴일", Type.SEOLLAL, 20270209);
        add(days, "삼일절", Type.PUBLIC, 20260301, 20270301);
        add(days, "삼일절 대체공휴일", Type.PUBLIC, 20260302);
        add(days, "노동절", Type.LABOR_DAY, 20260501, 20270501);
        add(days, "노동절 대체공휴일", Type.PUBLIC, 20270503);
        add(days, "어린이날", Type.PUBLIC, 20260505, 20270505);
        add(days, "부처님오신날", Type.PUBLIC, 20260524, 20270513);
        add(days, "부처님오신날 대체공휴일", Type.PUBLIC, 20260525);
        add(days, "전국동시지방선거", Type.PUBLIC, 20260603);
        add(days, "현충일", Type.PUBLIC, 20260606, 20270606);
        add(days, "제헌절", Type.PUBLIC, 20260717, 20270717);
        add(days, "제헌절 대체공휴일", Type.PUBLIC, 20270719);
        add(days, "광복절", Type.PUBLIC, 20260815, 20270815);
        add(days, "광복절 대체공휴일", Type.PUBLIC, 20260817, 20270816);
        add(days, "추석 연휴", Type.CHUSEOK, 20260924, 20260925, 20260926, 20270914, 20270915, 20270916);
        add(days, "개천절", Type.PUBLIC, 20261003, 20271003);
        add(days, "개천절 대체공휴일", Type.PUBLIC, 20261005, 20271004);
        add(days, "한글날", Type.PUBLIC, 20261009, 20271009);
        add(days, "한글날 대체공휴일", Type.PUBLIC, 20271011);
        add(days, "성탄절", Type.PUBLIC, 20261225, 20271225);
        add(days, "성탄절 대체공휴일", Type.PUBLIC, 20271227);
        return days;
    }
}
