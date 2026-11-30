package com.mpteam4.seoulrecyclingguide;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Toast;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;

import com.mpteam4.seoulrecyclingguide.data.AlarmScheduleRepository;
import com.mpteam4.seoulrecyclingguide.data.HolidayRepository;
import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar;
import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar.Entry;
import com.mpteam4.seoulrecyclingguide.model.DisposalHolidayRules;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.WeeklyReminderRule;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class NotificationSettingsActivity extends Activity {

    private static final int NOTIFICATION_PERMISSION_REQUEST = 200;
    private static final int EXACT_ALARM_SETTINGS_REQUEST = 201;
    private static final int NOTIFICATION_SETTINGS_REQUEST = 202;
    private static final String[] WEEKDAY_LABELS = {"월", "화", "수", "목", "금", "토", "일"};
    private long pendingReminderAt;
    private WeeklyReminderRule pendingWeeklyRule;
    private GridLayout calendarGrid;
    private Calendar selectedCalendarDate;
    private Calendar displayedMonth;
    private String calendarRegionOverride;
    private RegionArea calendarArea;
    private Set<String> selectedCategoryIds;
    private List<AlarmScheduleRepository.Category> calendarCategories = new ArrayList<>();
    private List<Entry> calendarEntries = new ArrayList<>();
    private boolean calendarDataError;
    private HolidayRepository holidays;
    private HolidayRepository.Month downloadedMonth;
    private DisposalHolidayRules calendarHolidayRules;
    private final SharedPreferences.OnSharedPreferenceChangeListener reminderListener = (prefs, key) -> {
        renderWeeklySettings();
        renderCalendar();
        renderCalendarDetails();
    };
    private NotificationPreferences settings;

    @Override
    protected void attachBaseContext(Context newBase) {
        Configuration configuration = new Configuration(
                newBase.getResources().getConfiguration());
        configuration.setLocale(Locale.KOREAN);
        super.attachBaseContext(newBase.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(
                R.layout.activity_notification_settings
        );

        applySystemBarInsets(
                findViewById(R.id.notificationSettingsRoot)
        );

        settings = new NotificationPreferences(this);
        setupCalendar(savedInstanceState);
        findViewById(R.id.buttonSetReminder).setOnClickListener(view -> showReminderTimePicker());
        findViewById(R.id.buttonRemoveReminder).setOnClickListener(view -> {
            if (!PersonalDisposalReminder.cancel(this, PersonalDisposalReminder.dayKey(selectedCalendarDate))) {
                showReminderMessage(R.string.notification_reminder_save_failed);
            }
        });

        findViewById(R.id.buttonEditWeekly).setOnClickListener(view -> showWeeklySettings());
        findViewById(R.id.buttonDisableWeekly).setOnClickListener(view -> {
            if (!WeeklyDisposalReminder.cancel(this)) showReminderMessage(R.string.notification_reminder_save_failed);
        });
        findViewById(R.id.buttonBack)
                .setOnClickListener(view -> finish());
    }

    @Override
    protected void onStart() {
        super.onStart();
        settings.addReminderListener(reminderListener);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCalendarData();
        renderWeeklySettings();
    }

    @Override
    protected void onStop() {
        settings.removeReminderListener(reminderListener);
        super.onStop();
    }

    private void setupCalendar(Bundle savedInstanceState) {
        calendarGrid = findViewById(R.id.notificationCalendarGrid);
        holidays = new HolidayRepository(this);
        Calendar now = Calendar.getInstance(DisposalCalendar.SEOUL);
        long entryDate = getIntent().getLongExtra(PersonalDisposalReminder.EXTRA_REMINDER_AT, now.getTimeInMillis());
        long savedDate = savedInstanceState == null ? entryDate
                : savedInstanceState.getLong("notification_calendar_date", entryDate);
        now.setTimeInMillis(savedDate);
        selectedCalendarDate = DisposalCalendar.date(now.get(Calendar.YEAR),
                now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        displayedMonth = DisposalCalendar.date(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1);
        if (savedInstanceState != null) {
            calendarRegionOverride = savedInstanceState.getString("calendar_region_override");
            pendingReminderAt = savedInstanceState.getLong("pending_reminder_at");
            int savedWeekdays = savedInstanceState.getInt("pending_weekly_days");
            if (savedWeekdays != 0) {
                pendingWeeklyRule = new WeeklyReminderRule(savedWeekdays, savedInstanceState.getInt("pending_weekly_minute"));
            }
        }
        selectedCategoryIds = settings.getCalendarCategoryIds();
        findViewById(R.id.buttonCalendarRegion).setOnClickListener(view ->
                RegionSelection.choose(this, area -> {
                    calendarRegionOverride = area.id;
                    refreshCalendarData();
                }));
        findViewById(R.id.buttonCalendarUseMain).setOnClickListener(view -> {
            calendarRegionOverride = null;
            refreshCalendarData();
        });
        findViewById(R.id.buttonCalendarCategories).setOnClickListener(view -> chooseCalendarCategories());
        findViewById(R.id.buttonCalendarPrevious).setOnClickListener(view -> moveCalendarMonth(-1));
        findViewById(R.id.buttonCalendarNext).setOnClickListener(view -> moveCalendarMonth(1));
        findViewById(R.id.buttonCalendarToday).setOnClickListener(view -> {
            Calendar today = Calendar.getInstance(DisposalCalendar.SEOUL);
            selectedCalendarDate = DisposalCalendar.date(today.get(Calendar.YEAR),
                    today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH));
            displayedMonth = DisposalCalendar.date(today.get(Calendar.YEAR), today.get(Calendar.MONTH), 1);
            renderCalendarWithHolidays();
        });
        LinearLayout weekdays = findViewById(R.id.calendarWeekdays);
        for (String day : new String[]{"일", "월", "화", "수", "목", "금", "토"}) {
            TextView label = calendarText(day, 12, "일".equals(day) ? 0xffb85a4b : 0xff60776a);
            label.setGravity(Gravity.CENTER);
            weekdays.addView(label, new LinearLayout.LayoutParams(0, dp(32), 1));
        }
    }

    private void chooseCalendarCategories() {
        if (calendarCategories.isEmpty()) {
            new AlertDialog.Builder(this).setMessage(R.string.notification_calendar_data_error)
                    .setPositiveButton(R.string.dialog_confirm, null).show();
            return;
        }
        String[] labels = new String[calendarCategories.size()];
        boolean[] checked = new boolean[calendarCategories.size()];
        for (int index = 0; index < labels.length; index++) {
            AlarmScheduleRepository.Category category = calendarCategories.get(index);
            String suffix = "regional_group".equals(category.basis) ? " · 공통 일정"
                    : "unmapped".equals(category.basis) || "bulk".equals(category.id) ? " · 정기 일정 없음" : "";
            labels[index] = category.name + suffix;
            checked[index] = selectedCategoryIds.contains(category.id);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.notification_calendar_choose_categories)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.region_cancel, null)
                .setNeutralButton(R.string.notification_calendar_clear, (dialog, which) -> {
                    selectedCategoryIds.clear();
                    settings.setCalendarCategoryIds(selectedCategoryIds);
                    refreshCalendarData();
                })
                .setPositiveButton(R.string.notification_calendar_apply, (dialog, which) -> {
                    selectedCategoryIds.clear();
                    for (int index = 0; index < checked.length; index++) {
                        if (checked[index]) selectedCategoryIds.add(calendarCategories.get(index).id);
                    }
                    settings.setCalendarCategoryIds(selectedCategoryIds);
                    refreshCalendarData();
                }).show();
    }

    private void refreshCalendarData() {
        calendarEntries = new ArrayList<>();
        calendarDataError = false;
        try {
            if (calendarRegionOverride == null) {
                calendarArea = RegionSelection.selected(this);
            } else {
                try (RegionRepository regions = new RegionRepository(this)) {
                    calendarArea = regions.area(calendarRegionOverride);
                }
            }
            try (AlarmScheduleRepository repository = new AlarmScheduleRepository(this)) {
                calendarCategories = repository.categories();
                Set<String> knownIds = new HashSet<>();
                for (AlarmScheduleRepository.Category category : calendarCategories) knownIds.add(category.id);
                selectedCategoryIds.retainAll(knownIds);
                if (calendarArea != null) {
                    calendarEntries = repository.schedules(calendarArea.id, selectedCategoryIds);
                }
            }
        } catch (IOException | RuntimeException error) {
            Log.e("NotificationCalendar", "Could not read disposal calendar", error);
            calendarDataError = true;
            calendarEntries.clear();
        }
        TextView areaLabel = findViewById(R.id.textCalendarRegion);
        areaLabel.setText(calendarArea == null ? getString(R.string.region_no_area)
                : "서울특별시 " + calendarArea.district + "\n" + calendarArea.selectionLabel());
        ((TextView) findViewById(R.id.textCalendarRegionOrigin)).setText(calendarRegionOverride == null
                ? R.string.notification_calendar_main_region : R.string.notification_calendar_local_region);
        List<String> names = new ArrayList<>();
        for (AlarmScheduleRepository.Category category : calendarCategories) {
            if (selectedCategoryIds.contains(category.id)) names.add(category.name);
        }
        ((TextView) findViewById(R.id.textCalendarCategories)).setText(names.isEmpty()
                ? getString(R.string.notification_calendar_no_categories)
                : getString(R.string.notification_calendar_categories_summary, names.size(), TextUtils.join(", ", names)));
        renderCalendarWithHolidays();
    }

    private void renderCalendarWithHolidays() {
        Map<Integer, Map<Integer, List<DisposalHolidayRules.Holiday>>> official = new HashMap<>();
        int month = HolidayRepository.monthKey(displayedMonth);
        int next = HolidayRepository.nextMonthKey(displayedMonth);
        downloadedMonth = holidays.savedMonth(month);
        HolidayRepository.Month nextMonth = holidays.savedMonth(next);
        if (downloadedMonth != null) official.put(month, downloadedMonth.dates);
        if (nextMonth != null) official.put(next, nextMonth.dates);
        calendarHolidayRules = new DisposalHolidayRules(calendarArea == null ? null : calendarArea.noCollection, official);
        renderCalendar();
        renderCalendarDetails();
        renderCalendarNotes();
    }

    private void moveCalendarMonth(int amount) {
        displayedMonth.add(Calendar.MONTH, amount);
        int day = Math.min(selectedCalendarDate.get(Calendar.DAY_OF_MONTH),
                displayedMonth.getActualMaximum(Calendar.DAY_OF_MONTH));
        selectedCalendarDate = DisposalCalendar.date(displayedMonth.get(Calendar.YEAR),
                displayedMonth.get(Calendar.MONTH), day);
        renderCalendarWithHolidays();
    }

    private void renderCalendar() {
        int year = displayedMonth.get(Calendar.YEAR);
        int month = displayedMonth.get(Calendar.MONTH);
        ((TextView) findViewById(R.id.textCalendarMonth)).setText(
                String.format(Locale.KOREAN, "%d년 %d월", year, month + 1));
        calendarGrid.removeAllViews();
        int offset = DisposalCalendar.firstDayOffset(year, month);
        int days = DisposalCalendar.daysInMonth(year, month);
        int cells = ((offset + days + 6) / 7) * 7;
        calendarGrid.setRowCount(cells / 7);
        Calendar today = Calendar.getInstance(DisposalCalendar.SEOUL);
        long now = today.getTimeInMillis();
        Map<Integer, Long> reminders = settings.reminders();
        WeeklyDisposalReminder.Setting weekly = settings.weeklyReminder();
        long weeklyAt = weekly == null ? 0 : weekly.nextAt;
        int weeklyDay = weeklyAt > now ? PersonalDisposalReminder.dayKey(PersonalDisposalReminder.dateOf(weeklyAt)) : 0;
        for (int index = 0; index < cells; index++) {
            final int day = index - offset + 1;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(1), dp(4), dp(1), dp(4));
            GridLayout.LayoutParams layout = new GridLayout.LayoutParams(
                    GridLayout.spec(index / 7), GridLayout.spec(index % 7, 1f));
            layout.width = 0;
            layout.height = dp(76);
            layout.setMargins(dp(2), dp(2), dp(2), dp(2));
            calendarGrid.addView(cell, layout);
            if (day < 1 || day > days) continue;
            Calendar date = DisposalCalendar.date(year, month, day);
            DisposalCalendar.Day schedule = DisposalCalendar.scheduleOn(calendarEntries, date, calendarHolidayRules);
            List<Entry> events = schedule.entries;
            boolean excluded = schedule.exclusion != null;
            boolean selected = selectedCalendarDate.get(Calendar.YEAR) == year
                    && selectedCalendarDate.get(Calendar.MONTH) == month
                    && selectedCalendarDate.get(Calendar.DAY_OF_MONTH) == day;
            boolean isToday = today.get(Calendar.YEAR) == year && today.get(Calendar.MONTH) == month
                    && today.get(Calendar.DAY_OF_MONTH) == day;
            GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(dp(10));
            background.setColor(selected ? 0xff17653e : events.isEmpty() ? 0xffffffff : 0xffe7f3eb);
            background.setStroke(dp(isToday ? 2 : 1), isToday ? 0xff17653e : 0xffe2eee5);
            cell.setBackground(background);
            int textColor = selected ? Color.WHITE : 0xff183f2c;
            int key = PersonalDisposalReminder.dayKey(date);
            long reminderAt = reminders.getOrDefault(key, 0L);
            boolean reminded = reminderAt > now;
            boolean weeklyOnDate = key == weeklyDay;
            TextView number = calendarText(reminded || weeklyOnDate ? day + " •" : String.valueOf(day), 15, textColor);
            number.setTypeface(null, Typeface.BOLD);
            number.setGravity(Gravity.CENTER);
            cell.addView(number);
            String timeLabel = excluded ? getString(R.string.notification_calendar_holiday_excluded)
                    : events.isEmpty() ? "—" : DisposalCalendar.time(events.get(0).startMinute);
            int timeColor = excluded ? 0xffa04438 : events.isEmpty() ? 0xffa4b1a9 : 0xff17653e;
            TextView time = calendarText(timeLabel, 10, selected ? Color.WHITE : timeColor);
            time.setGravity(Gravity.CENTER);
            cell.addView(time);
            TextView count = calendarText(events.isEmpty() ? " "
                    : getString(R.string.notification_calendar_item_count, events.size()), 10, textColor);
            count.setGravity(Gravity.CENTER);
            cell.addView(count);
            String description = String.format(Locale.KOREAN, "%04d-%02d-%02d", year, month + 1, day);
            if (excluded) description += ", " + holidayExclusionText(schedule.exclusion);
            if (reminded) description += ", " + getString(R.string.notification_reminder_scheduled,
                    reminderTime(reminderAt));
            if (weeklyOnDate) description += ", " + getString(R.string.notification_weekly_on_date, reminderTime(weeklyAt));
            for (Entry event : events) description += ", " + event.categoryName + " " + DisposalCalendar.timeWindow(event);
            cell.setContentDescription(description);
            cell.setFocusable(true);
            cell.setOnClickListener(view -> {
                selectedCalendarDate = date;
                renderCalendar();
                renderCalendarDetails();
                revealReminderControls();
            });
        }
    }

    private void renderCalendarDetails() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy년 M월 d일 (E)", Locale.KOREAN);
        format.setTimeZone(DisposalCalendar.SEOUL);
        ((TextView) findViewById(R.id.textSelectedNotificationDate)).setText(
                getString(R.string.notification_selected_date, format.format(selectedCalendarDate.getTime())));
        renderReminderControls();
        LinearLayout list = findViewById(R.id.calendarDaySchedules);
        list.removeAllViews();
        DisposalCalendar.Day schedule = DisposalCalendar.scheduleOn(calendarEntries, selectedCalendarDate,
                calendarHolidayRules);
        if (schedule.exclusion != null) {
            list.addView(calendarText(holidayExclusionText(schedule.exclusion), 14, 0xffa04438));
            return;
        }
        List<Entry> events = schedule.entries;
        if (calendarDataError || calendarArea == null || selectedCategoryIds.isEmpty() || events.isEmpty()) {
            int message = calendarDataError ? R.string.notification_calendar_data_error
                    : calendarArea == null ? R.string.notification_calendar_select_region
                      : selectedCategoryIds.isEmpty() ? R.string.notification_calendar_no_categories
                        : R.string.notification_calendar_no_events;
            list.addView(calendarText(getString(message), 14, 0xff60776a));
            return;
        }
        for (Entry entry : events) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xfff0f7f2);
            background.setCornerRadius(dp(12));
            card.setBackground(background);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(8);
            list.addView(card, params);
            TextView name = calendarText(entry.categoryName, 15, 0xff183f2c);
            name.setTypeface(null, Typeface.BOLD);
            card.addView(name);
            card.addView(calendarText(DisposalCalendar.timeWindow(entry), 19, 0xff17653e));
            card.addView(calendarText(getString(entry.commonSchedule
                            ? R.string.notification_calendar_common_schedule : R.string.notification_calendar_regional_schedule),
                    12, entry.commonSchedule ? 0xff94621e : 0xff60776a));
            card.addView(calendarText(getString(R.string.category_region_date, entry.sourceDate), 11, 0xff60776a));
        }
    }

    private String holidayExclusionText(DisposalHolidayRules.Exclusion exclusion) {
        return getString(exclusion.previousDay ? R.string.notification_calendar_holiday_eve_reason
                : R.string.notification_calendar_holiday_reason, exclusion.holidayName);
    }

    private void renderCalendarNotes() {
        StringBuilder notes = new StringBuilder(getString(R.string.notification_calendar_rule_note));
        if (downloadedMonth != null) {
            SimpleDateFormat format = new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREAN);
            format.setTimeZone(DisposalCalendar.SEOUL);
            notes.append("\n").append(getString(R.string.notification_calendar_holiday_updated,
                    format.format(new Date(downloadedMonth.fetchedAt))));
        } else {
            notes.append("\n").append(getString(DisposalHolidayRules.hasBundledMonth(HolidayRepository.monthKey(displayedMonth))
                    ? R.string.notification_calendar_holiday_bundled : R.string.notification_calendar_holiday_missing));
        }
        if (calendarArea != null) {
            notes.append("\n").append(getString(R.string.region_no_collection, calendarArea.noCollection));
        }
        Set<String> available = new HashSet<>();
        for (Entry entry : calendarEntries) available.add(entry.categoryId);
        List<String> unavailable = new ArrayList<>();
        boolean common = false;
        for (AlarmScheduleRepository.Category category : calendarCategories) {
            if (!selectedCategoryIds.contains(category.id)) continue;
            if (!available.contains(category.id)) unavailable.add(category.name);
            if ("regional_group".equals(category.basis)) common = true;
        }
        if (common) notes.append("\n").append(getString(R.string.notification_calendar_common_note));
        if (!calendarDataError && calendarArea != null && !unavailable.isEmpty()) {
            notes.append("\n").append(getString(R.string.notification_calendar_unavailable,
                    TextUtils.join(", ", unavailable)));
        }
        ((TextView) findViewById(R.id.textCalendarNotes)).setText(notes);
    }

    private TextView calendarText(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(2), 0, dp(2));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putLong("notification_calendar_date", selectedCalendarDate.getTimeInMillis());
        outState.putString("calendar_region_override", calendarRegionOverride);
        outState.putLong("pending_reminder_at", pendingReminderAt);
        if (pendingWeeklyRule != null) {
            outState.putInt("pending_weekly_days", pendingWeeklyRule.weekdays);
            outState.putInt("pending_weekly_minute", pendingWeeklyRule.minute);
        }
        super.onSaveInstanceState(outState);
    }


    private void renderWeeklySettings() {
        WeeklyDisposalReminder.Setting setting = settings.weeklyReminder();
        TextView summary = findViewById(R.id.textWeeklySummary);
        TextView next = findViewById(R.id.textWeeklyNext);
        ((Button) findViewById(R.id.buttonEditWeekly)).setText(setting == null
                ? R.string.notification_weekly_set : R.string.notification_weekly_edit);
        findViewById(R.id.buttonDisableWeekly).setVisibility(setting == null ? View.GONE : View.VISIBLE);
        next.setVisibility(setting == null ? View.GONE : View.VISIBLE);
        if (setting == null) {
            summary.setText(R.string.notification_weekly_help);
            return;
        }
        List<String> labels = new ArrayList<>();
        for (int index = 0; index < WEEKDAY_LABELS.length; index++) {
            if ((setting.rule.weekdays & 1 << index) != 0) labels.add(WEEKDAY_LABELS[index]);
        }
        summary.setText(getString(R.string.notification_weekly_summary, TextUtils.join("·", labels),
                DisposalCalendar.time(setting.rule.minute)));
        if (!PersonalDisposalReminder.canSchedule(this) || !PersonalDisposalReminder.canNotify(this)) {
            next.setText(R.string.notification_weekly_permissions);
        } else if (setting.nextAt == 0) {
            next.setText(R.string.notification_weekly_paused);
        } else {
            SimpleDateFormat date = new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREAN);
            date.setTimeZone(DisposalCalendar.SEOUL);
            next.setText(getString(R.string.notification_weekly_next, date.format(new Date(setting.nextAt))));
        }
    }

    private void showWeeklySettings() {
        WeeklyDisposalReminder.Setting setting = settings.weeklyReminder();
        int[] minute = {setting == null ? 20 * 60 : setting.rule.minute};
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(8), dp(22), dp(4));
        form.addView(calendarText(getString(R.string.notification_weekly_help), 14, 0xff416353));

        CheckBox[] days = new CheckBox[WEEKDAY_LABELS.length];
        LinearLayout row = null;
        for (int index = 0; index < days.length; index++) {
            if (index == 0 || index == 4) {
                row = new LinearLayout(this);
                form.addView(row);
            }
            CheckBox day = new CheckBox(this);
            day.setText(WEEKDAY_LABELS[index]);
            day.setContentDescription(getString(R.string.notification_weekly_weekday, WEEKDAY_LABELS[index]));
            day.setChecked(setting != null && (setting.rule.weekdays & 1 << index) != 0);
            row.addView(day, new LinearLayout.LayoutParams(0, dp(48), 1f));
            days[index] = day;
        }

        row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(48), 1f));

        Button time = new Button(this);
        time.setText(getString(R.string.notification_weekly_time, DisposalCalendar.time(minute[0])));
        form.addView(time);
        time.setOnClickListener(view -> {
            TimePickerDialog picker = new TimePickerDialog(this, R.style.NotificationCalendarTheme, (clock, hour, min) -> {
                minute[0] = hour * 60 + min;
                time.setText(getString(R.string.notification_weekly_time, DisposalCalendar.time(minute[0])));
            }, minute[0] / 60, minute[0] % 60, true);
            picker.setTitle(R.string.notification_weekly_clock);
            picker.show();
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.notification_weekly_title)
                .setView(form)
                .setNegativeButton(R.string.region_cancel, null)
                .setPositiveButton(R.string.notification_weekly_save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int weekdays = 0;
            for (int index = 0; index < days.length; index++) {
                if (days[index].isChecked()) weekdays |= 1 << index;
            }
            if (weekdays == 0) {
                showReminderMessage(R.string.notification_weekly_pick_days);
                return;
            }
            pendingReminderAt = 0;
            pendingWeeklyRule = new WeeklyReminderRule(weekdays, minute[0]);
            dialog.dismiss();
            savePendingReminder(true);
        }));
        dialog.show();
    }

    private String reminderTime(long when) {
        Calendar time = PersonalDisposalReminder.dateOf(when);
        return DisposalCalendar.time(time.get(Calendar.HOUR_OF_DAY) * 60 + time.get(Calendar.MINUTE));
    }

    private void renderReminderControls() {
        long scheduled = settings.reminderAt(PersonalDisposalReminder.dayKey(selectedCalendarDate));
        long now = System.currentTimeMillis();
        boolean hasReminder = scheduled > now;
        Calendar tomorrow = (Calendar) selectedCalendarDate.clone();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        tomorrow.set(Calendar.HOUR_OF_DAY, 0);
        boolean isPast = tomorrow.getTimeInMillis() <= now;
        TextView status = findViewById(R.id.textReminderStatus);
        if (hasReminder) {
            boolean enabled = PersonalDisposalReminder.canSchedule(this) && PersonalDisposalReminder.canNotify(this);
            status.setText(getString(enabled ? R.string.notification_reminder_scheduled
                    : R.string.notification_reminder_waiting, reminderTime(scheduled)));
        } else {
            status.setText(isPast ? R.string.notification_reminder_past : R.string.notification_reminder_available);
        }
        Button set = findViewById(R.id.buttonSetReminder);
        set.setText(hasReminder ? R.string.notification_reminder_edit : R.string.notification_reminder_set);
        set.setEnabled(!isPast);
        findViewById(R.id.buttonRemoveReminder).setVisibility(hasReminder ? View.VISIBLE : View.GONE);
        WeeklyDisposalReminder.Setting weekly = settings.weeklyReminder();
        boolean weeklyOnDate = weekly != null && weekly.nextAt > now
                && PersonalDisposalReminder.dayKey(PersonalDisposalReminder.dateOf(weekly.nextAt))
                == PersonalDisposalReminder.dayKey(selectedCalendarDate);
        TextView weeklyHint = findViewById(R.id.textWeeklyOnDate);
        weeklyHint.setVisibility(weeklyOnDate ? View.VISIBLE : View.GONE);
        if (weeklyOnDate) weeklyHint.setText(getString(R.string.notification_weekly_on_date, reminderTime(weekly.nextAt)));
    }

    private void revealReminderControls() {
        View controls = findViewById(R.id.reminderActions);
        controls.post(() -> controls.requestRectangleOnScreen(
                new Rect(0, 0, controls.getWidth(), controls.getHeight()), false));
    }

    private void showReminderTimePicker() {
        Calendar date = (Calendar) selectedCalendarDate.clone();
        long scheduled = settings.reminderAt(PersonalDisposalReminder.dayKey(date));
        long now = System.currentTimeMillis();
        Calendar initial = PersonalDisposalReminder.dateOf(scheduled > now ? scheduled : now + 5 * 60_000L);
        if (scheduled <= now && PersonalDisposalReminder.dayKey(date) != PersonalDisposalReminder.dayKey(initial)) {
            initial.set(Calendar.HOUR_OF_DAY, 20);
            initial.set(Calendar.MINUTE, 0);
        }
        TimePickerDialog picker = new TimePickerDialog(this,
                R.style.NotificationCalendarTheme,
                (view, hour, minute) -> {

                    date.set(Calendar.HOUR_OF_DAY, hour);
                    date.set(Calendar.MINUTE, minute);

                    pendingWeeklyRule = null;
                    pendingReminderAt = date.getTimeInMillis();

                    savePendingReminder(true);

                },
                initial.get(Calendar.HOUR_OF_DAY),
                initial.get(Calendar.MINUTE),
                true
        );
        picker.show();
    }

    private void savePendingReminder(boolean requestNotificationPermission) {
        if (pendingReminderAt == 0 && pendingWeeklyRule == null) return;
        if (pendingWeeklyRule == null && pendingReminderAt <= System.currentTimeMillis()) {
            pendingReminderAt = 0;
            showReminderMessage(R.string.notification_reminder_past);
            return;
        }
        if (!PersonalDisposalReminder.canNotify(this)) {
            if (requestNotificationPermission && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_REQUEST);
            } else {
                askForNotificationSettings();
            }
            return;
        }
        if (!PersonalDisposalReminder.canSchedule(this)) {
            askForReminderSettings(R.string.notification_reminder_allow_exact,
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())), EXACT_ALARM_SETTINGS_REQUEST);
            return;
        }
        boolean personal = pendingWeeklyRule == null;
        long selectedDate = pendingReminderAt;
        boolean saved = personal ? PersonalDisposalReminder.save(this, selectedDate)
                : WeeklyDisposalReminder.save(this, pendingWeeklyRule);
        clearReminderDraft();
        if (!saved) {
            showReminderMessage(R.string.notification_reminder_save_failed);
            return;
        }
        if (personal) {
            Intent intent = new Intent(this, NotificationConfirmationActivity.class);
            intent.putExtra("selected_date", selectedDate);
            startActivity(intent);
        }
    }

    private void clearReminderDraft() {
        pendingReminderAt = 0;
        pendingWeeklyRule = null;
    }

    private void askForNotificationSettings() {
        Intent intent = Build.VERSION.SDK_INT >= 26
                ? new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
        askForReminderSettings(R.string.notification_reminder_allow_notifications, intent, NOTIFICATION_SETTINGS_REQUEST);
    }

    private void askForReminderSettings(int message, Intent settingsIntent, int requestCode) {
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setNegativeButton(R.string.region_cancel, (dialog, which) -> clearReminderDraft())
                .setOnCancelListener(dialog -> clearReminderDraft())
                .setPositiveButton(R.string.notification_reminder_settings, (dialog, which) -> {
                    try {
                        startActivityForResult(settingsIntent, requestCode);
                    } catch (ActivityNotFoundException error) {
                        clearReminderDraft();
                        showReminderMessage(message);
                    }
                }).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) savePendingReminder(false);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (pendingReminderAt == 0 && pendingWeeklyRule == null) return;
        if (requestCode == EXACT_ALARM_SETTINGS_REQUEST) {
            if (PersonalDisposalReminder.canSchedule(this)) savePendingReminder(false);
            else {
                clearReminderDraft();
                showReminderMessage(R.string.notification_reminder_allow_exact);
            }
        } else if (requestCode == NOTIFICATION_SETTINGS_REQUEST) {
            if (PersonalDisposalReminder.canNotify(this)) savePendingReminder(false);
            else {
                clearReminderDraft();
                showReminderMessage(R.string.notification_reminder_allow_notifications);
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        long when = intent.getLongExtra(PersonalDisposalReminder.EXTRA_REMINDER_AT, 0);
        if (when == 0) return;
        Calendar date = PersonalDisposalReminder.dateOf(when);
        selectedCalendarDate = DisposalCalendar.date(date.get(Calendar.YEAR),
                date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
        displayedMonth = DisposalCalendar.date(date.get(Calendar.YEAR), date.get(Calendar.MONTH), 1);
        renderCalendarWithHolidays();
        revealReminderControls();
    }

    private void showReminderMessage(int message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void applySystemBarInsets(View root) {
        WindowCompat.getInsetsController(getWindow(), root)
                .setAppearanceLightStatusBars(true);
        WindowCompat.getInsetsController(getWindow(), root)
                .setAppearanceLightNavigationBars(true);
        final int left = root.getPaddingLeft();
        final int top = root.getPaddingTop();
        final int right = root.getPaddingRight();
        final int bottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(
                root,
                (view, insets) -> {
                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.displayCutout()
                    );

                    view.setPadding(
                            left + bars.left,
                            top + bars.top,
                            right + bars.right,
                            bottom + bars.bottom
                    );

                    return insets;
                }
        );

        root.post(() -> ViewCompat.requestApplyInsets(root));
    }

}

