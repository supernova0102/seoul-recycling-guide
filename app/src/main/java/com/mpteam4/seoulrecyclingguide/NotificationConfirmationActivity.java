package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class NotificationConfirmationActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification_confirmation);
        long date = getIntent().getLongExtra("selected_date", System.currentTimeMillis());
        String formatted = new SimpleDateFormat("yyyy년 M월 d일", Locale.KOREAN).format(new Date(date));
        ((TextView) findViewById(R.id.confirmationDate)).setText("선택한 날짜: " + formatted);
        findViewById(R.id.confirmationButton).setOnClickListener(view -> finish());
    }
}

