package com.mpteam4.seoulrecyclingguide;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.CalendarView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class NotificationSettingsActivity extends Activity {

    private long delayMillis = 10_000L;
    private CalendarView notificationCalendar;

    private static final String CHANNEL_ID = "recycling_test";
    private static final int ALARM_REQUEST_CODE = 100;
    private static final int PERMISSION_REQUEST_CODE = 200;
    private static final int NOTIFICATION_ID = 1;

    private NotificationPreferences settings;
    private TextView statusText;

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

        setupCalendar(savedInstanceState);

        settings = new NotificationPreferences(this);

        statusText = findViewById(
                R.id.textNotificationStatus
        );

        Switch notificationSwitch = findViewById(
                R.id.switchNotifications
        );

        notificationSwitch.setChecked(
                settings.isEnabled()
        );

        notificationSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    settings.setEnabled(isChecked);

                    if (isChecked) {
                        statusText.setText(
                                "테스트 버튼을 누르면 알림을 예약해요."
                        );
                    } else {
                        cancelTest();

                        statusText.setText(
                                "알림을 끄고 대기 중인 예약을 취소했어요."
                        );
                    }
                }
        );

        findViewById(R.id.buttonTestNotification)
                .setOnClickListener(view -> scheduleTest());

        findViewById(R.id.buttonBack)
                .setOnClickListener(view -> finish());
    }

    private void setupCalendar(Bundle savedInstanceState) {
        notificationCalendar = findViewById(R.id.notificationCalendar);
        if (savedInstanceState != null) {
            notificationCalendar.setDate(savedInstanceState.getLong(
                    "notification_calendar_date", notificationCalendar.getDate()));
        }
        updateSelectedDate(notificationCalendar.getDate());
        notificationCalendar.setOnDateChangeListener((view, year, month, day) -> {
            Calendar selected = Calendar.getInstance();
            selected.set(year, month, day);
            updateSelectedDate(selected.getTimeInMillis());
        });
    }

    private void updateSelectedDate(long dateMillis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy년 M월 d일 (E)", Locale.KOREAN);
        TextView selectedDate = findViewById(R.id.textSelectedNotificationDate);
        selectedDate.setText(getString(R.string.notification_selected_date,
                format.format(new Date(dateMillis))));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putLong("notification_calendar_date", notificationCalendar.getDate());
        super.onSaveInstanceState(outState);
    }

    private void scheduleTest() {
        if (!settings.isEnabled()) {
            statusText.setText(
                    "먼저 알림 스위치를 켜주세요."
            );
            return;
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            statusText.setText(
                    "알림을 허용한 뒤 테스트 버튼을 다시 눌러주세요."
            );

            requestPermissions(
                    new String[]{
                            Manifest.permission.POST_NOTIFICATIONS
                    },
                    PERMISSION_REQUEST_CODE
            );

            return;
        }

        if (!NotificationManagerCompat.from(this)
                .areNotificationsEnabled()) {

            statusText.setText(
                    "휴대폰 설정에서 앱 알림을 허용해주세요."
            );
            return;
        }

        AlarmManager alarmManager =
                getSystemService(AlarmManager.class);

        if (Build.VERSION.SDK_INT >= 31
                && !alarmManager.canScheduleExactAlarms()) {

            statusText.setText(
                    "알람 및 리마인더를 허용한 뒤 "
                            + "돌아와서 테스트 버튼을 다시 눌러주세요."
            );

            Intent intent = new Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName())
            );

            startActivity(intent);
            return;
        }

        PendingIntent operation = createAlarmOperation(
                PendingIntent.FLAG_UPDATE_CURRENT
        );

        long triggerTime =
                SystemClock.elapsedRealtime() + delayMillis;

        try {
            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerTime,
                    operation
            );

            Intent confirmation = new Intent(this, NotificationConfirmationActivity.class);
            confirmation.putExtra("selected_date", notificationCalendar.getDate());
            startActivity(confirmation);

            statusText.setText(
                    (delayMillis / 1000.0)
                            + "초 후로 예약했어요. 홈으로 나가도 됩니다."
            );

        } catch (SecurityException exception) {
            statusText.setText(
                    "예약하지 못했어요. 알람 접근 권한을 확인해주세요."
            );
        }
    }

    private PendingIntent createAlarmOperation(int flags) {
        Intent intent = new Intent(
                this,
                AlarmReceiver.class
        );

        return PendingIntent.getBroadcast(
                this,
                ALARM_REQUEST_CODE,
                intent,
                flags | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private void cancelTest() {
        AlarmManager alarmManager =
                getSystemService(AlarmManager.class);

        PendingIntent operation = createAlarmOperation(
                PendingIntent.FLAG_NO_CREATE
        );

        if (operation != null) {
            alarmManager.cancel(operation);
            operation.cancel();
        }

        NotificationManagerCompat.from(this)
                .cancel(NOTIFICATION_ID);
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

    public static class AlarmReceiver extends BroadcastReceiver {

        @Override
        public void onReceive(Context context, Intent intent) {
            NotificationPreferences settings =
                    new NotificationPreferences(context);

            if (!settings.isEnabled()) {
                return;
            }

            if (Build.VERSION.SDK_INT >= 33
                    && ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) {
                return;
            }

            NotificationManagerCompat manager =
                    NotificationManagerCompat.from(context);

            if (!manager.areNotificationsEnabled()) {
                return;
            }

            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel =
                        new NotificationChannel(
                                CHANNEL_ID,
                                "배출 알림 테스트",
                                NotificationManager.IMPORTANCE_HIGH
                        );

                NotificationManager systemManager =
                        context.getSystemService(
                                NotificationManager.class
                        );

                systemManager.createNotificationChannel(channel);
            }

            // Match launcher behavior so an existing app task can be resumed.
            Intent openAppIntent = new Intent(context, LoginActivity.class);
            openAppIntent.setAction(Intent.ACTION_MAIN);
            openAppIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            openAppIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            );

            PendingIntent openAppOperation = PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ID,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE
            );

            NotificationCompat.Builder builder =
                    new NotificationCompat.Builder(
                            context,
                            CHANNEL_ID
                    )
                            .setContentIntent(openAppOperation)
                            .setSmallIcon(R.drawable.ic_notifications)
                            .setContentTitle("분리배출 알림 테스트")
                            .setContentText("설정한 대기 시간이 지났어요.")
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setDefaults(NotificationCompat.DEFAULT_ALL)
                            .setAutoCancel(true);

            manager.notify(
                    NOTIFICATION_ID,
                    builder.build()
            );
        }
    }
}