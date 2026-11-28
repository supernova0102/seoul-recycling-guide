package com.mpteam4.seoulrecyclingguide;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.ml.ImageBitmaps;
import com.mpteam4.seoulrecyclingguide.ml.TrashClassifier;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * LiteRT 로 사진을 분류해 가장 비슷한 품목 3개를 보여주는 화면.
 */
public class TrashClassifierActivity extends AppCompatActivity {

    private static final String TAG = "TrashClassifierActivity";

    private final ExecutorService inferenceExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TrashClassifier classifier;

    private ImageView imagePreview;
    private TextView textPreviewPlaceholder;
    private TextView textResultTitle;
    private LinearLayout containerResults;

    private Bitmap previewBitmap;
    private Uri pendingCameraUri;

    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), saved -> {
                Uri uri = pendingCameraUri;
                pendingCameraUri = null;
                if (Boolean.TRUE.equals(saved) && uri != null) {
                    handleImage(uri);
                } else {
                    Log.d(TAG, "촬영 취소");
                }
            });

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    handleImage(uri);
                } else {
                    Log.d(TAG, "파일 선택 취소");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 시스템이 다크 모드여도 이 앱의 배경은 항상 밝은 색이므로
        // 상태바/내비바 아이콘은 항상 검정으로 둔다 (다른 액티비티와 동일).
        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.argb(0x40, 0, 0, 0))
        );
        setContentView(R.layout.activity_trash_classifier);

        applySystemBarInsets(findViewById(R.id.classifierRoot));

        classifier = new TrashClassifier(this);

        imagePreview = findViewById(R.id.imagePreview);
        textPreviewPlaceholder = findViewById(R.id.textPreviewPlaceholder);
        textResultTitle = findViewById(R.id.textResultTitle);
        containerResults = findViewById(R.id.containerResults);

        findViewById(R.id.buttonBack).setOnClickListener(view -> finish());
        findViewById(R.id.buttonTakePhoto).setOnClickListener(view -> takePhoto());
        findViewById(R.id.buttonPickPhoto).setOnClickListener(view ->
                pickImageLauncher.launch("image/*"));

        warmUpModel();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        inferenceExecutor.shutdown();
        releasePreview();
        if (classifier != null) {
            classifier.close();
        }
    }

    // ---------------------------------------------------------------------------
    // 모델 준비
    // ---------------------------------------------------------------------------

    private void warmUpModel() {
        Log.d(TAG, "모델 준비 중");
        inferenceExecutor.execute(() -> {
            classifier.load();
            if (classifier.isReady()) {
                Log.d(TAG, "모델 준비 완료 (라벨 " + classifier.labels().size() + ")");
            } else {
                Log.e(TAG, "모델 로드 실패: " + classifier.errorMessage());
                toast("모델 로드 실패: " + classifier.errorMessage());
            }
        });
    }

    // ---------------------------------------------------------------------------
    // 입력 수집
    // ---------------------------------------------------------------------------

    private void takePhoto() {
        try {
            File directory = new File(getCacheDir(), "camera");
            if (!directory.exists() && !directory.mkdirs()) {
                throw new IllegalStateException("촬영 임시 폴더 생성 실패");
            }
            File target = new File(directory, "capture_" + System.currentTimeMillis() + ".jpg");
            pendingCameraUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    target
            );
            Log.d(TAG, "카메라 실행: " + target.getName());
            takePictureLauncher.launch(pendingCameraUri);
        } catch (Exception error) {
            Log.e(TAG, "카메라 실행 실패", error);
            toast("카메라 실행 실패: " + messageOf(error));
        }
    }

    private void handleImage(Uri uri) {
        Log.d(TAG, "분류 시작: " + uri);
        inferenceExecutor.execute(() -> {
            Bitmap bitmap = null;
            TrashClassifier.Result result = null;
            String error = null;
            try {
                bitmap = ImageBitmaps.decode(getContentResolver(), uri);
                classifier.load();
                if (!classifier.isReady()) {
                    throw new IllegalStateException(
                            "모델 준비 실패: " + classifier.errorMessage()
                    );
                }
                result = classifier.classify(bitmap);
            } catch (Exception failure) {
                Log.e(TAG, "분류 실패", failure);
                error = messageOf(failure);
            }
            Bitmap decoded = bitmap;
            TrashClassifier.Result classified = result;
            String failureMessage = error;
            mainHandler.post(() -> render(decoded, classified, failureMessage));
        });
    }

    // ---------------------------------------------------------------------------
    // 화면 갱신
    // ---------------------------------------------------------------------------

    private void render(Bitmap bitmap, TrashClassifier.Result result, String error) {
        if (isFinishing() || isDestroyed()) {
            if (bitmap != null) {
                bitmap.recycle();
            }
            return;
        }

        if (bitmap != null) {
            Log.d(TAG, "미리보기 " + bitmap.getWidth() + "x" + bitmap.getHeight());
            releasePreview();
            previewBitmap = bitmap;
            imagePreview.setImageBitmap(bitmap);
            imagePreview.setVisibility(View.VISIBLE);
            textPreviewPlaceholder.setVisibility(View.GONE);
        }

        containerResults.removeAllViews();

        if (error != null) {
            textResultTitle.setVisibility(View.GONE);
            toast("분류 실패: " + error);
            return;
        }
        if (result == null) {
            textResultTitle.setVisibility(View.GONE);
            return;
        }

        textResultTitle.setVisibility(View.VISIBLE);
        List<TrashClassifier.Prediction> predictions = result.predictions;
        for (int index = 0; index < predictions.size(); index++) {
            TrashClassifier.Prediction prediction = predictions.get(index);
            Log.d(TAG, String.format(
                    Locale.KOREA,
                    "Top%d %s %.2f%%",
                    index + 1,
                    prediction.label,
                    prediction.score * 100f
            ));
            containerResults.addView(createResultRow(index + 1, prediction));
        }

        Log.d(TAG, String.format(
                Locale.KOREA,
                "추론 %dms (%d/%d)",
                result.inferenceTimeMs,
                result.usedCount,
                result.outputCount
        ));
    }

    private View createResultRow(int rank, TrashClassifier.Prediction prediction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(72));
        row.setPadding(dp(14), dp(14), dp(14), dp(14));

        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFFF0F7F1);
        background.setCornerRadius(dp(18));
        row.setBackground(background);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        if (containerResults.getChildCount() > 0) {
            rowParams.topMargin = dp(10);
        }
        row.setLayoutParams(rowParams);

        TextView rankView = new TextView(this);
        rankView.setText(String.valueOf(rank));
        rankView.setTextSize(13);
        rankView.setTextColor(0xFFFFFFFF);
        rankView.setGravity(Gravity.CENTER);

        GradientDrawable rankBackground = new GradientDrawable();
        rankBackground.setShape(GradientDrawable.OVAL);
        rankBackground.setColor(0xFF27834E);
        rankView.setBackground(rankBackground);

        LinearLayout.LayoutParams rankParams = new LinearLayout.LayoutParams(dp(24), dp(24));
        rankParams.setMarginEnd(dp(12));
        row.addView(rankView, rankParams);

        TextView labelView = new TextView(this);
        labelView.setText(prediction.label);
        labelView.setTextSize(16);
        labelView.setTextColor(0xFF203F2F);
        labelView.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        );
        row.addView(labelView, labelParams);

        TextView scoreView = new TextView(this);
        scoreView.setText(String.format(
                Locale.KOREA,
                "%d%%",
                Math.round(prediction.score * 100f)
        ));
        scoreView.setTextSize(14);
        scoreView.setTextColor(0xFF60776A);
        scoreView.setPadding(dp(8), 0, 0, 0);

        row.addView(scoreView);

        return row;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void releasePreview() {
        if (previewBitmap != null) {
            imagePreview.setImageDrawable(null);
            previewBitmap.recycle();
            previewBitmap = null;
        }
    }

    private static String messageOf(Exception error) {
        return error.getMessage() != null ? error.getMessage() : error.toString();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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
}
