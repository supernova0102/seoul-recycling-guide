package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.data.ScheduleDays;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.RegionSchedule;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private TextView textHomeDistrict;
    private TextView textHomeArea;
    private TextView textTodayDate;
    private TextView textTodaySchedule;
    private TextView textScheduleDescription;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        textHomeDistrict = findViewById(R.id.textHomeDistrict);
        textHomeArea = findViewById(R.id.textHomeArea);
        textTodayDate = findViewById(R.id.textTodayDate);
        textTodaySchedule = findViewById(R.id.textTodaySchedule);
        textScheduleDescription = findViewById(R.id.textScheduleDescription);

        View root = findViewById(R.id.mainRoot);
        applySystemBarInsets(root);

        findViewById(R.id.buttonChangeRegion).setOnClickListener(view ->
                RegionSelection.choose(this, area -> {
                    RegionSelection.save(this, area);
                    refreshDistrict();
                    refreshToday();
                }));

        findViewById(R.id.navMain).setOnClickListener(view -> {
            // Already on the main screen.
        });

        findViewById(R.id.navGuide).setOnClickListener(view -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    RecycleCategoryActivity.class
            );

            startActivity(intent);
        });


        findViewById(R.id.navNotifications)
                .setOnClickListener(view -> openNotificationSettings());

        findViewById(R.id.cardHomeNotifications)
                .setOnClickListener(view -> openNotificationSettings());

        findViewById(R.id.buttonGeneralGuide)
                .setOnClickListener(view -> openRegionGuide("general"));

        findViewById(R.id.buttonFoodGuide)
                .setOnClickListener(view -> openRegionGuide("food"));

        findViewById(R.id.buttonRecyclingGuide)
                .setOnClickListener(view -> openRegionGuide("recycling"));
    }

    @Override
    protected void onResume() {
        super.onResume();

        refreshDistrict();
        refreshDate();
        refreshToday();
    }

    private void refreshDistrict() {
        RegionArea area = RegionSelection.selected(this);
        if (area == null) {
            textHomeDistrict.setText(R.string.home_location_placeholder);
            textHomeArea.setText(R.string.region_no_area);
        } else {
            textHomeDistrict.setText("서울특별시 " + area.district);
            textHomeArea.setText(area.selectionLabel());
        }
    }

    private void refreshToday() {
        RegionArea area = RegionSelection.selected(this);
        if (area == null) {
            textTodaySchedule.setText(R.string.region_no_area);
            textScheduleDescription.setText(R.string.region_select_prompt);
            return;
        }

        StringBuilder today = new StringBuilder();
        int seoulWeekday = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"))
                .get(Calendar.DAY_OF_WEEK);
        try (RegionRepository repository = new RegionRepository(this)) {
            for (RegionSchedule schedule : repository.schedules(area.id)) {
                if (!ScheduleDays.includes(schedule.weekdays, seoulWeekday)) {
                    continue;
                }
                if (today.length() > 0) {
                    today.append('\n');
                }
                today.append(getString(typeName(schedule.wasteType)));
                if (!schedule.start.isEmpty() && !schedule.end.isEmpty()) {
                    today.append("  ").append(schedule.start).append("~")
                            .append("2400".equals(schedule.end) ? "24:00" : schedule.end);
                }
            }
        }
        textTodaySchedule.setText(today.length() == 0
                ? getString(R.string.region_today_none) : today.toString());
        textScheduleDescription.setText(getString(R.string.region_today_note, area.noCollection));
    }

    private int typeName(String type) {
        switch (type) {
            case "general": return R.string.home_general;
            case "food": return R.string.home_food;
            default: return R.string.home_recycling;
        }
    }

    private void refreshDate() {
        SimpleDateFormat format = new SimpleDateFormat(
                "M월 d일 (E)",
                Locale.KOREAN
        );
        format.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));

        textTodayDate.setText(format.format(new Date()));
    }

    private void openNotificationSettings() {
        Intent intent = new Intent(
                this,
                NotificationSettingsActivity.class
        );
        startActivity(intent);
    }

    private void showPendingFeature(String title) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(R.string.home_feature_pending)
                .setPositiveButton(R.string.dialog_confirm, null)
                .show();
    }

    private void openRegionGuide(String wasteType) {
        startActivity(RegionGuideActivity.createIntent(this, wasteType));
    }

    private void applySystemBarInsets(View root) {
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(
                root,
                (view, insets) -> {
                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.displayCutout()
                    );

                    view.setPadding(
                            initialLeft + bars.left,
                            initialTop + bars.top,
                            initialRight + bars.right,
                            initialBottom + bars.bottom
                    );

                    return insets;
                }
        );

        root.post(() -> ViewCompat.requestApplyInsets(root));
    }
}
