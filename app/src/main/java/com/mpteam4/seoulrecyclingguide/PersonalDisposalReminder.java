package com.mpteam4.seoulrecyclingguide;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar;

import java.util.Calendar;
import java.util.Map;

/** A calendar date can hold one pending, one-time reminder. */
public final class PersonalDisposalReminder {
    static final String EXTRA_REMINDER_AT = "personal_disposal_reminder_at";
    private static final String ACTION_REMIND = "com.mpteam4.seoulrecyclingguide.PERSONAL_DISPOSAL_REMINDER";
    private static final String CHANNEL = "personal_disposal_reminders";

    private PersonalDisposalReminder() { }

    static int dayKey(Calendar date) {
        return date.get(Calendar.YEAR) * 10000 + (date.get(Calendar.MONTH) + 1) * 100
                + date.get(Calendar.DAY_OF_MONTH);
    }

    static Calendar dateOf(long time) {
        Calendar date = Calendar.getInstance(DisposalCalendar.SEOUL);
        date.setTimeInMillis(time);
        return date;
    }

    static boolean canSchedule(Context context) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        return alarms != null && (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms());
    }

    static boolean canNotify(Context context) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
            return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
        }
        return true;
    }

    static boolean save(Context context, long when) {
        if (when <= System.currentTimeMillis() || !canSchedule(context) || !canNotify(context)) return false;
        int day = dayKey(dateOf(when));
        NotificationPreferences settings = new NotificationPreferences(context);
        long previous = settings.reminderAt(day);
        if (!schedule(context, day, when)) return false;
        if (!settings.setReminderAt(day, when)) {
            if (when != previous) cancelOperation(context, day, when);
            settings.setReminderAt(day, previous);
            return false;
        }
        if (previous > 0 && when != previous) cancelOperation(context, day, previous);
        return true;
    }

    static boolean cancel(Context context, int day) {
        NotificationPreferences settings = new NotificationPreferences(context);
        long when = settings.reminderAt(day);
        if (when == 0) return true;
        if (!settings.setReminderAt(day, 0)) {
            settings.setReminderAt(day, when);
            return false;
        }
        cancelOperation(context, day, when);
        return true;
    }

    static void restoreFuture(Context context) {
        if (!canSchedule(context)) return;
        NotificationPreferences settings = new NotificationPreferences(context);
        long now = System.currentTimeMillis();
        for (Map.Entry<Integer, Long> reminder : settings.reminders().entrySet()) {
            if (reminder.getValue() > now) schedule(context, reminder.getKey(), reminder.getValue());
        }
        WeeklyDisposalReminder.restore(context);
    }

    private static boolean schedule(Context context, int day, long when) {
        return scheduleOperation(context, when, alarmOperation(context, day, when, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    static boolean scheduleOperation(Context context, long when, PendingIntent operation) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return false;
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, operation);
            return true;
        } catch (SecurityException error) {
            return false;
        }
    }

    private static void cancelOperation(Context context, int day, long when) {
        cancelOperation(context, alarmOperation(context, day, when, PendingIntent.FLAG_NO_CREATE));
    }

    static void cancelOperation(Context context, PendingIntent operation) {
        if (operation == null) return;
        context.getSystemService(AlarmManager.class).cancel(operation);
        operation.cancel();
    }

    private static PendingIntent alarmOperation(Context context, int day, long when, int flags) {
        Intent intent = new Intent(context, Receiver.class)
                .setAction(ACTION_REMIND)
                .setData(Uri.parse("seoul-recycling://reminder/" + when))
                .putExtra(EXTRA_REMINDER_AT, when);
        return PendingIntent.getBroadcast(context, day, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
                restoreFuture(context);
            } else if (ACTION_REMIND.equals(action)) {
                deliver(context, intent.getLongExtra(EXTRA_REMINDER_AT, 0));
            } else if (WeeklyDisposalReminder.ACTION.equals(action)) {
                WeeklyDisposalReminder.deliver(context);
            }
        }
    }

    private static void deliver(Context context, long when) {
        if (when <= 0 || when > System.currentTimeMillis()) return;
        int day = dayKey(dateOf(when));
        NotificationPreferences settings = new NotificationPreferences(context);
        if (settings.reminderAt(day) != when) return;
        settings.setReminderAt(day, 0);
        postNotification(context, when, day, R.string.notification_reminder_body);
    }

    @SuppressLint("MissingPermission")
    static void postNotification(Context context, long when, int notificationId, int message) {
        if (!canNotify(context)) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                    context.getString(R.string.notification_reminder_channel), NotificationManager.IMPORTANCE_HIGH));
        }
        Intent open = new Intent(context, NotificationSettingsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_REMINDER_AT, when);
        PendingIntent content = PendingIntent.getActivity(context, notificationId, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationManagerCompat.from(context).notify(notificationId, new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notifications)
                .setContentTitle(context.getString(R.string.notification_reminder_title))
                .setContentText(context.getString(message))
                .setContentIntent(content)
                .setWhen(when)
                .setShowWhen(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .build());
    }
}
