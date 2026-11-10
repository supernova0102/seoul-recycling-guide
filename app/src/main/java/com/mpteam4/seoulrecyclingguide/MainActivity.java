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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "seoul_recycling";
    private static final String KEY_ADDRESS = "address";

    private SharedPreferences preferences;
    private TextView textHomeDistrict;
    private TextView textTodayDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        preferences = getSharedPreferences(
                PREFS_NAME,
                MODE_PRIVATE
        );

        textHomeDistrict = findViewById(R.id.textHomeDistrict);
        textTodayDate = findViewById(R.id.textTodayDate);

        View root = findViewById(R.id.mainRoot);
        applySystemBarInsets(root);

        // The selected district is display-only.
        // No district-selection listener is attached.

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
                .setOnClickListener(view ->
                        showPendingGuide(
                                getString(R.string.home_general)
                        )
                );

        findViewById(R.id.buttonFoodGuide)
                .setOnClickListener(view ->
                        showPendingGuide(
                                getString(R.string.home_food)
                        )
                );

        findViewById(R.id.buttonRecyclingGuide)
                .setOnClickListener(view ->
                        showPendingGuide(
                                getString(R.string.home_recycling)
                        )
                );
    }

    @Override
    protected void onResume() {
        super.onResume();

        refreshDistrict();
        refreshDate();
    }

    private void refreshDistrict() {
        String address = java.util.Objects.toString(
                preferences.getString(KEY_ADDRESS, ""),
                ""
        ).trim();

        if (address.isEmpty()) {
            textHomeDistrict.setText(
                    R.string.home_location_placeholder
            );
        } else {
            textHomeDistrict.setText(address);
        }
    }

    private void refreshDate() {
        SimpleDateFormat format = new SimpleDateFormat(
                "M월 d일 (E)",
                Locale.KOREAN
        );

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

    private void showPendingGuide(String category) {
        new AlertDialog.Builder(this)
                .setTitle(category)
                .setMessage(
                        getString(
                                R.string.home_guide_pending,
                                category
                        )
                )
                .setPositiveButton(R.string.dialog_confirm, null)
                .show();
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
