package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class LoginActivity extends Activity {

    private static final String PREFS_NAME = "seoul_recycling";
    private static final String KEY_ADDRESS = "address";

    private static final String[] DISTRICTS = {
            "강남구",
            "강동구",
            "강북구",
            "강서구",
            "관악구",
            "광진구",
            "구로구",
            "금천구",
            "노원구",
            "도봉구",
            "동대문구",
            "동작구",
            "마포구",
            "서대문구",
            "서초구",
            "성동구",
            "성북구",
            "송파구",
            "양천구",
            "영등포구",
            "용산구",
            "은평구",
            "종로구",
            "중구",
            "중랑구"
    };

    private SharedPreferences preferences;
    private TextView textAddress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        preferences = getSharedPreferences(
                PREFS_NAME,
                MODE_PRIVATE
        );

        View root = findViewById(R.id.loginRoot);
        View cardAddress = findViewById(R.id.cardAddress);
        Button buttonStart = findViewById(R.id.buttonStart);
        Button buttonGoogle = findViewById(R.id.buttonGoogle);
        textAddress = findViewById(R.id.textAddress);

        applySystemBarInsets(root);
        refreshAddress();

        cardAddress.setOnClickListener(view -> showAddressDialog());
        buttonStart.setOnClickListener(view -> handleStart());
        buttonGoogle.setOnClickListener(view -> showGoogleMessage());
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

    private String getSavedAddress() {
        return java.util.Objects.toString(
                preferences.getString(KEY_ADDRESS, ""),
                ""
        ).trim();
    }

    private void refreshAddress() {
        String address = getSavedAddress();

        textAddress.setText(
                address.isEmpty()
                        ? "거주지를 선택해 주세요"
                        : address
        );
    }

    private void showAddressDialog() {
        String savedAddress = getSavedAddress();
        int savedIndex = -1;

        for (int i = 0; i < DISTRICTS.length; i++) {
            String fullAddress = "서울특별시 " + DISTRICTS[i];

            if (fullAddress.equals(savedAddress)) {
                savedIndex = i;
                break;
            }
        }

        final int[] selectedIndex = {savedIndex};

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("거주하는 구를 선택해 주세요")
                .setSingleChoiceItems(
                        DISTRICTS,
                        savedIndex,
                        (dialogInterface, which) -> {
                            selectedIndex[0] = which;

                            AlertDialog selectionDialog =
                                    (AlertDialog) dialogInterface;

                            selectionDialog.getButton(
                                    AlertDialog.BUTTON_POSITIVE
                            ).setEnabled(true);
                        }
                )
                .setNegativeButton("취소", null)
                .setPositiveButton("저장", null)
                .create();

        dialog.setOnShowListener(ignored -> {
            Button saveButton = dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            );

            saveButton.setEnabled(selectedIndex[0] >= 0);

            saveButton.setOnClickListener(view -> {
                if (selectedIndex[0] < 0) {
                    return;
                }

                String address =
                        "서울특별시 " + DISTRICTS[selectedIndex[0]];

                preferences.edit()
                        .putString(KEY_ADDRESS, address)
                        .apply();

                refreshAddress();
                dialog.dismiss();
            });
        });

        dialog.show();
    }


    private void handleStart() {
        String address = getSavedAddress();

        if (address.isEmpty()) {
            showAddressDialog();
            return;
        }

        // Replace this message with home-screen navigation later.
        new AlertDialog.Builder(this)
                .setTitle("시작하기")
                .setMessage(
                        "선택한 거주지: " + address
                                + "\n\n홈 화면은 아직 연결되지 않았어요."
                )
                .setPositiveButton("확인", null)
                .show();
    }


    private void showGoogleMessage() {
        new AlertDialog.Builder(this)
                .setTitle("Google 로그인")
                .setMessage("Google 로그인은 아직 연결되지 않았어요.")
                .setPositiveButton("확인", null)
                .show();
    }
}


