package com.mpteam4.seoulrecyclingguide;

import android.content.Context;
import android.content.SharedPreferences;

public class NotificationPreferences {

    private static final String PREFS_NAME = "seoul_recycling";
    private static final String KEY_ENABLED = "notifications_enabled";

    private final SharedPreferences preferences;

    public NotificationPreferences(Context context) {
        preferences = context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );
    }

    public boolean isEnabled() {
        return preferences.getBoolean(KEY_ENABLED, false);
    }

    public void setEnabled(boolean enabled) {
        preferences.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
    }
}