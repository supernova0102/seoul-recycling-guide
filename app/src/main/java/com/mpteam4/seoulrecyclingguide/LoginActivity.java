package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.content.Intent;

import com.mpteam4.seoulrecyclingguide.model.RegionArea;


public class LoginActivity extends Activity {

    private TextView textAddress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        PersonalDisposalReminder.restoreFuture(this);

        View root = findViewById(R.id.loginRoot);
        View cardAddress = findViewById(R.id.cardAddress);
        Button buttonStart = findViewById(R.id.buttonStart);
        Button buttonGoogle = findViewById(R.id.buttonGoogle);
        textAddress = findViewById(R.id.textAddress);

        applySystemBarInsets(root);

        cardAddress.setOnClickListener(view -> showAddressDialog());
        buttonStart.setOnClickListener(view -> handleStart());
        buttonGoogle.setOnClickListener(view -> showGoogleMessage());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAddress();
    }

    private void applySystemBarInsets(View root) {
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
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
        });

        root.post(() -> ViewCompat.requestApplyInsets(root));
    }

    private void refreshAddress() {
        RegionArea area = RegionSelection.selected(this);
        textAddress.setText(area == null
                ? getString(R.string.region_select_prompt)
                : "서울특별시 " + area.district + "\n" + RegionSelection.displayLabel(area));
    }

    private void showAddressDialog() {
        RegionSelection.choose(this, area -> {
            RegionSelection.save(this, area);
            refreshAddress();
        });
    }


    private void handleStart() {
        if (RegionSelection.selected(this) == null) {
            showAddressDialog();
            return;
        }

        Intent intent = new Intent(
                LoginActivity.this,
                MainActivity.class
        );

        startActivity(intent);
    }



    private void showGoogleMessage() {
        new AlertDialog.Builder(this)
                .setTitle("Google 로그인")
                .setMessage("Google 로그인은 아직 연결되지 않았어요.")
                .setPositiveButton("확인", null)
                .show();
    }
}


