package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.data.ScheduleDays;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.RegionSchedule;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private TextView textHomeDistrict;
    private TextView textTodayDate;
    private TextView textTodaySchedule;
    private TextView textScheduleDescription;
    private TextView textHomeArea;


    private LinearLayout containerTodayCategories;
    private NotificationPreferences homeReminderPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener homeReminderListener =
            (prefs, key) -> refreshHomeReminders();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        homeReminderPreferences = new NotificationPreferences(this);

        textHomeDistrict = findViewById(R.id.textHomeDistrict);
        textHomeArea = findViewById(R.id.textHomeArea);
        textTodayDate = findViewById(R.id.textTodayDate);
        textTodaySchedule = findViewById(R.id.textTodaySchedule);
        textScheduleDescription =
                findViewById(R.id.textScheduleDescription);

        containerTodayCategories =
                findViewById(R.id.containerTodayCategories);

        View root = findViewById(R.id.mainRoot);
        applySystemBarInsets(root, findViewById(R.id.homeBottomBar));

        // Change region using the existing selector.
        findViewById(R.id.buttonChangeRegion)
                .setOnClickListener(view ->
                        RegionSelection.choose(this, area -> {
                            RegionSelection.save(this, area);

                            refreshDistrict();
                            refreshDate();
                            refreshToday();
                        })
                );

        // Already on the main screen.
        findViewById(R.id.navMain)
                .setOnClickListener(view -> {
                    // No navigation needed.
                });

        // Open the category library.
        findViewById(R.id.navGuide)
                .setOnClickListener(view -> {
                    Intent intent = new Intent(
                            MainActivity.this,
                            RecycleCategoryActivity.class
                    );

                    startActivity(intent);
                });

        findViewById(R.id.cardTrashClassifier).setOnClickListener(view ->
                startActivity(new Intent(MainActivity.this, TrashClassifierActivity.class)));

        // Open notification settings.
        findViewById(R.id.navNotifications)
                .setOnClickListener(view ->
                        openNotificationSettings()
                );

        findViewById(R.id.cardHomeNotifications)
                .setOnClickListener(view ->
                        openNotificationSettings()
                );

        // Quick regional guides.
        findViewById(R.id.buttonGeneralGuide)
                .setOnClickListener(view ->
                        openRegionGuide("general")
                );

        findViewById(R.id.buttonFoodGuide)
                .setOnClickListener(view ->
                        openRegionGuide("food")
                );

        findViewById(R.id.buttonRecyclingGuide)
                .setOnClickListener(view ->
                        openRegionGuide("recycling")
                );
    }

    @Override
    protected void onResume() {
        super.onResume();

        refreshDistrict();
        refreshDate();
        refreshToday();
        refreshHomeReminders();
    }

    @Override
    protected void onStart() {
        super.onStart();
        homeReminderPreferences.addReminderListener(homeReminderListener);
    }

    @Override
    protected void onStop() {
        homeReminderPreferences.removeReminderListener(homeReminderListener);
        super.onStop();
    }

    private static final class HomeReminder {
        final long at;
        final boolean weekly;
        HomeReminder(long at, boolean weekly) {
            this.at = at;
            this.weekly = weekly;
        }
    }

    private void refreshHomeReminders() {
        TextView summary = findViewById(R.id.textHomeReminderSummary);
        TextView details = findViewById(R.id.textHomeReminderDetails);
        if (summary == null || details == null) return;
        try {
            long now = System.currentTimeMillis();
            List<HomeReminder> upcoming = new ArrayList<>();
            for (Long at : homeReminderPreferences.reminders().values()) {
                if (at != null && at > now) upcoming.add(new HomeReminder(at, false));
            }
            WeeklyDisposalReminder.Setting weekly = homeReminderPreferences.weeklyReminder();
            if (weekly != null && weekly.nextAt > now) {
                upcoming.add(new HomeReminder(weekly.nextAt, true));
            }
            upcoming.sort(Comparator.comparingLong(item -> item.at));
            SimpleDateFormat format = new SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN);
            format.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
            StringBuilder text = new StringBuilder();
            if (!upcoming.isEmpty()) {
                summary.setText("다가오는 배출 알림");
                for (HomeReminder item : upcoming) {
                    if (text.length() > 0) text.append("\n\n");
                    text.append(item.weekly ? "매주 반복 알림" : "개인 알림")
                            .append("\n").append(format.format(new Date(item.at)));
                }
            } else if (weekly != null) {
                summary.setText("매주 반복 알림");
            } else {
                summary.setText(R.string.home_notifications_empty);
            }
            if (weekly != null && weekly.nextAt <= now) {
                if (text.length() > 0) text.append("\n\n");
                text.append("반복 알림: 다음 일정이 아직 예약되지 않았어요.");
            }
            if ((!upcoming.isEmpty() || weekly != null)
                    && (!PersonalDisposalReminder.canSchedule(this) || !PersonalDisposalReminder.canNotify(this))) {
                if (text.length() > 0) text.append("\n\n");
                text.append("알림 권한을 확인해 주세요.");
            }
            if (text.length() > 0) {
                text.append("\n\n알림 설정 및 변경 ›");
                details.setText(text.toString());
            } else {
                details.setText(R.string.home_notifications_description);
            }
        } catch (RuntimeException error) {
            Log.e("HomeReminders", "Could not read reminders", error);
            summary.setText("알림을 불러올 수 없어요.");
            details.setText(R.string.home_notifications_description);
        }
    }

    /**
     * Show only the district name.
     * The detailed selected area remains stored for schedule lookup.
     */
    private void refreshDistrict() {
        RegionArea area = RegionSelection.selected(this);

        if (area == null) {
            textHomeDistrict.setText(
                    R.string.home_location_placeholder
            );

            textHomeArea.setText("동·배출구역을 선택해 주세요");

        } else {
            textHomeDistrict.setText(area.district);

            textHomeArea.setText(
                    RegionSelection.displayLabel(area)
            );
        }

        findViewById(R.id.buttonChangeRegion)
                .setContentDescription(
                        textHomeDistrict.getText()
                                + ", "
                                + textHomeArea.getText()
                                + ", 지역 변경"
                );
    }


    /**
     * Display schedules whose starting weekday is today in Seoul.
     * This preserves the existing weekday-based schedule logic.
     */
    private void refreshToday() {
        containerTodayCategories.removeAllViews();
        containerTodayCategories.setVisibility(View.GONE);

        textTodaySchedule.setVisibility(View.VISIBLE);

        RegionArea area = RegionSelection.selected(this);

        if (area == null) {
            textTodaySchedule.setText(
                    R.string.region_no_area
            );

            textScheduleDescription.setText(
                    R.string.region_select_prompt
            );
            return;
        }

        int seoulWeekday =
                Calendar.getInstance(
                        TimeZone.getTimeZone("Asia/Seoul")
                ).get(Calendar.DAY_OF_WEEK);

        int displayedCount = 0;

        try (RegionRepository repository =
                     new RegionRepository(this)) {

            for (RegionSchedule schedule :
                    repository.schedules(area.id)) {

                if (!ScheduleDays.includes(
                        schedule.weekdays,
                        seoulWeekday
                )) {
                    continue;
                }

                addTodayCard(schedule);
                displayedCount++;
            }
        }

        if (displayedCount == 0) {
            textTodaySchedule.setText(
                    R.string.region_today_none
            );
        } else {
            textTodaySchedule.setVisibility(View.GONE);

            containerTodayCategories.setVisibility(
                    View.VISIBLE
            );
        }

        textScheduleDescription.setText(
                getString(
                        R.string.region_today_note,
                        area.noCollection
                )
        );
    }

    /**
     * Create one clickable card for an actual schedule entry.
     */
    private void addTodayCard(RegionSchedule schedule) {
        final String wasteType = schedule.wasteType;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(84));

        card.setPadding(
                dp(14),
                dp(14),
                dp(14),
                dp(14)
        );

        GradientDrawable background =
                new GradientDrawable();

        background.setColor(0xFFF0F7F1);
        background.setCornerRadius(dp(18));

        card.setBackground(background);

        // Add touch feedback while keeping the rounded background.
        android.util.TypedValue selectable =
                new android.util.TypedValue();

        if (getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground,
                selectable,
                true
        ) && selectable.resourceId != 0) {
            card.setForeground(
                    getDrawable(selectable.resourceId)
            );
        }

        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        if (containerTodayCategories.getChildCount() > 0) {
            cardParams.topMargin = dp(10);
        }

        card.setLayoutParams(cardParams);

        // Existing drawable icon.
        AppCompatImageView icon =
                new AppCompatImageView(this);

        icon.setImageResource(
                todayIconResource(wasteType)
        );

        icon.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );

        icon.setPadding(
                dp(7),
                dp(7),
                dp(7),
                dp(7)
        );

        icon.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO
        );

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(
                        dp(52),
                        dp(52)
                );

        iconParams.setMarginEnd(dp(12));

        card.addView(icon, iconParams);

        // Category name and disposal time.
        LinearLayout textColumn =
                new LinearLayout(this);

        textColumn.setOrientation(
                LinearLayout.VERTICAL
        );

        LinearLayout.LayoutParams columnParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                );

        card.addView(textColumn, columnParams);

        TextView title = new TextView(this);
        title.setText(typeName(wasteType));
        title.setTextSize(16);
        title.setTextColor(0xFF203F2F);
        title.setTypeface(null, Typeface.BOLD);

        textColumn.addView(title);

        boolean hasStart =
                schedule.start != null
                        && !schedule.start.isEmpty();

        boolean hasEnd =
                schedule.end != null
                        && !schedule.end.isEmpty();

        if (hasStart && hasEnd) {
            String end = "2400".equals(schedule.end)
                    ? "24:00"
                    : schedule.end;

            TextView time = new TextView(this);

            time.setText(
                    schedule.start + " ~ " + end
            );

            time.setTextSize(14);
            time.setTextColor(0xFF60776A);

            LinearLayout.LayoutParams timeParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                    );

            timeParams.topMargin = dp(5);

            textColumn.addView(time, timeParams);
        }

        // Decorative navigation arrow.
        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(26);
        arrow.setTextColor(0xFF60776A);

        arrow.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO
        );

        LinearLayout.LayoutParams arrowParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        arrowParams.setMarginStart(dp(8));

        card.addView(arrow, arrowParams);

        card.setOnClickListener(view ->
                openRegionGuide(wasteType)
        );

        containerTodayCategories.addView(card);
    }

    /**
     * Map regional schedule types to existing drawable resources.
     */
    private int todayIconResource(String wasteType) {
        if ("general".equals(wasteType)) {
            return R.drawable.ic_general;
        }

        if ("food".equals(wasteType)) {
            return R.drawable.ic_food;
        }

        // Temporary illustration for the general recycling type.
        return R.drawable.ic_plastic;
    }

    private int typeName(String type) {
        if ("general".equals(type)) {
            return R.string.home_general;
        }

        if ("food".equals(type)) {
            return R.string.home_food;
        }

        return R.string.home_recycling;
    }

    private void refreshDate() {
        SimpleDateFormat format =
                new SimpleDateFormat(
                        "M월 d일 (E)",
                        Locale.KOREAN
                );

        format.setTimeZone(
                TimeZone.getTimeZone("Asia/Seoul")
        );

        textTodayDate.setText(
                format.format(new Date())
        );
    }

    private void openNotificationSettings() {
        Intent intent = new Intent(
                this,
                NotificationSettingsActivity.class
        );

        startActivity(intent);
    }

    private void openRegionGuide(String wasteType) {
        startActivity(
                RegionGuideActivity.createIntent(
                        this,
                        wasteType
                )
        );
    }

    private int dp(int value) {
        return Math.round(
                value
                        * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    /**
     * 상태바와 노치 inset은 루트에 적용하고, 내비게이션 바 inset은 하단 메뉴 바에 적용한다.
     * 하단 바가 자기 배경으로 inset 영역까지 덮어야 화면 아래 끝까지 바가 이어진다.
     */
    private void applySystemBarInsets(View root, View bottomBar) {
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();
        final int initialBarBottom = bottomBar.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(
                root,
                (view, insets) -> {
                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type
                                    .displayCutout()
                    );

                    view.setPadding(
                            initialLeft + bars.left,
                            initialTop + bars.top,
                            initialRight + bars.right,
                            initialBottom
                    );

                    bottomBar.setPadding(
                            bottomBar.getPaddingLeft(),
                            bottomBar.getPaddingTop(),
                            bottomBar.getPaddingRight(),
                            initialBarBottom + bars.bottom
                    );

                    return insets;
                }
        );

        root.post(() ->
                ViewCompat.requestApplyInsets(root)
        );
    }
}


