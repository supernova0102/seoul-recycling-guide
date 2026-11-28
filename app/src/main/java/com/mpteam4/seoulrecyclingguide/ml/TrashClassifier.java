package com.mpteam4.seoulrecyclingguide.ml;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.util.Log;

import com.google.ai.edge.litert.Accelerator;
import com.google.ai.edge.litert.CompiledModel;
import com.google.ai.edge.litert.LiteRtException;
import com.google.ai.edge.litert.support.metadata.MetadataExtractor;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LiteRT 로 사진 한 장을 분류하는 헬퍼.
 *
 * <p>모델 출력은 라벨이 아니라 {@code float[]} 벡터이므로, 이름은
 * {@link #LABELS_FILE} (또는 모델 메타데이터)에서 인덱스 순서대로 읽어 붙인다.
 *
 * <p>전처리는 학습 스크립트(src/train.py + scripts/prepare_cache.sh)와 동일하게 맞춘다.
 * <ul>
 *   <li>224×224 direct resize <b>Lanczos3</b> — 학습 캐시가 ImageMagick 기본 필터(Lanczos)로
 *       만들어졌기 때문. bilinear 로 줄이면 같은 사진에도 확률이 크게 달라진다(실측 30% ↔ 84%).</li>
 *   <li>{@code (p / 255 - 0.498) / 0.502} — 학습의 Normalize(mean=0.498, std=0.502) 와 동일</li>
 *   <li>NHWC(float32) 로 RGB 순서 그대로 기록</li>
 * </ul>
 */
public final class TrashClassifier implements AutoCloseable {

    private static final String TAG = "TrashClassifier";

    /** 직접 학습한 모델로 교체할 때 덮어쓰는 파일. */
    public static final String MODEL_FILE = "models/trash_model.tflite";
    /** 라벨 파일(한 줄에 하나, 모델 출력 인덱스 순서와 동일). */
    public static final String LABELS_FILE = "models/labels.txt";
    /** 라벨 파일이 없을 때 모델 메타데이터에서 찾아볼 이름(LiteRT 예제 모델). */
    private static final String METADATA_LABELS_FILE = "labels_without_background.txt";

    /** EfficientNet-Lite0 입력 크기. 모델을 교체하면 이 값도 함께 맞춰야 한다. */
    private static final int INPUT_SIZE = 224;

    /**
     * 학습과 동일한 정규화 상수.
     *
     * <p>train.py / predict_image.py: {@code transforms.Normalize((0.498,0.498,0.498),
     * (0.502,0.502,0.502))} → {@code (p/255 - 0.498) / 0.502}.
     */
    private static final float NORMALIZE_MEAN = 0.498f;
    private static final float NORMALIZE_STD = 0.502f;

    private static final int TOP_K = 3;

    /** 출력 합이 1 에서 이 값 이상 벗어나면 softmax 가 없는(logit) 모델로 보고 직접 softmax 한다. */
    private static final float SOFTMAX_TOLERANCE = 0.05f;

    private final AssetManager assets;

    private CompiledModel model;
    private List<String> labels = Collections.emptyList();
    private String errorMessage;

    public TrashClassifier(Context context) {
        this.assets = context.getApplicationContext().getAssets();
    }

    /** 분류 결과 1건(라벨 + 확률). */
    public static final class Prediction {
        public final String label;
        public final float score;

        Prediction(String label, float score) {
            this.label = label;
            this.score = score;
        }
    }

    /** 분류 결과 묶음. */
    public static final class Result {
        public final List<Prediction> predictions;
        public final long inferenceTimeMs;
        /** 실제로 사용한 출력 인덱스 수(= min(라벨 수, 출력 차원)). */
        public final int usedCount;
        /** 모델의 전체 출력 차원. */
        public final int outputCount;

        Result(
                List<Prediction> predictions,
                long inferenceTimeMs,
                int usedCount,
                int outputCount
        ) {
            this.predictions = predictions;
            this.inferenceTimeMs = inferenceTimeMs;
            this.usedCount = usedCount;
            this.outputCount = outputCount;
        }
    }

    public synchronized boolean isReady() {
        return model != null;
    }

    public synchronized String errorMessage() {
        return errorMessage;
    }

    public synchronized List<String> labels() {
        return labels;
    }

    /** 모델과 라벨을 한 번만 로드한다. 실패하면 {@link #errorMessage()} 에 사유가 남는다. */
    public synchronized void load() {
        if (model != null || errorMessage != null) {
            return;
        }
        try {
            labels = readLabelsFromAssets();
            if (labels.isEmpty()) {
                labels = readLabelsFromMetadata();
            }
            model = CompiledModel.create(
                    assets,
                    MODEL_FILE,
                    new CompiledModel.Options(Accelerator.CPU),
                    null
            );
            Log.i(TAG, "모델 로드 완료: " + MODEL_FILE + " / 라벨 " + labels.size() + "개");
        } catch (Exception error) {
            errorMessage = error.getMessage() != null ? error.getMessage() : error.toString();
            Log.e(TAG, "모델을 불러오지 못했습니다.", error);
        }
    }

    /**
     * 사진 한 장을 분류한다.
     *
     * <p>앞쪽 {@code min(라벨 수, 출력 차원)} 개 인덱스만 후보로 보고 상위 {@link #TOP_K} 개를
     * 돌려준다. 점수는 모델 출력 확률을 <b>재정규화 없이 그대로</b> 쓴다(합이 1이 아니면
     * softmax 미포함 모델로 보고 직접 softmax).
     */
    public synchronized Result classify(Bitmap photo) throws LiteRtException {
        CompiledModel current = model;
        if (current == null) {
            throw new IllegalStateException("모델이 준비되지 않았습니다: " + errorMessage);
        }

        long startTime = SystemClock.uptimeMillis();

        Bitmap square = LanczosResizer.resize(photo, INPUT_SIZE);
        float[] input;
        try {
            input = normalize(square);
        } finally {
            if (square != photo) {
                square.recycle();
            }
        }

        float[] output;
        var inputBuffers = current.createInputBuffers();
        var outputBuffers = current.createOutputBuffers();
        try {
            inputBuffers.get(0).writeFloat(input);
            current.run(inputBuffers, outputBuffers);
            output = outputBuffers.get(0).readFloat();
        } finally {
            for (int index = 0; index < inputBuffers.size(); index++) {
                inputBuffers.get(index).close();
            }
            for (int index = 0; index < outputBuffers.size(); index++) {
                outputBuffers.get(index).close();
            }
        }

        float rawSum = 0f;
        float rawMax = Float.NEGATIVE_INFINITY;
        for (float value : output) {
            rawSum += value;
            rawMax = Math.max(rawMax, value);
        }
        boolean wasProbability = Math.abs(rawSum - 1f) <= SOFTMAX_TOLERANCE && rawMax <= 1f + 1e-3f;
        float[] scores = wasProbability ? output : softmax(output, rawMax);

        List<String> currentLabels = labels;
        int limit = currentLabels.isEmpty()
                ? scores.length
                : Math.min(currentLabels.size(), scores.length);

        List<Prediction> predictions = new ArrayList<>(limit);
        for (int index = 0; index < limit; index++) {
            String label = index < currentLabels.size()
                    ? currentLabels.get(index)
                    : "class " + index;
            predictions.add(new Prediction(label, scores[index]));
        }

        predictions.sort((left, right) -> Float.compare(right.score, left.score));
        List<Prediction> top = new ArrayList<>(
                predictions.subList(0, Math.min(TOP_K, predictions.size()))
        );

        long inferenceTimeMs = SystemClock.uptimeMillis() - startTime;
        Log.i(TAG, "분류 완료: " + inferenceTimeMs + "ms, 사용 인덱스 " + limit
                + "/" + scores.length + ", 출력 합계 " + rawSum
                + (wasProbability ? " (softmax)" : " (logit→softmax 적용)"));

        return new Result(top, inferenceTimeMs, limit, scores.length);
    }

    @Override
    public synchronized void close() {
        CompiledModel current = model;
        model = null;
        if (current != null) {
            current.close();
        }
    }

    // ---------------------------------------------------------------------------
    // 전처리 (학습과 동일하게 유지할 것)
    // ---------------------------------------------------------------------------

    private static float[] normalize(Bitmap image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int pixelCount = width * height;
        int[] pixels = new int[pixelCount];
        float[] output = new float[pixelCount * 3];

        image.getPixels(pixels, 0, width, 0, 0, width, height);
        for (int index = 0; index < pixelCount; index++) {
            int pixel = pixels[index];
            int offset = index * 3;
            output[offset] = (Color.red(pixel) / 255f - NORMALIZE_MEAN) / NORMALIZE_STD;
            output[offset + 1] = (Color.green(pixel) / 255f - NORMALIZE_MEAN) / NORMALIZE_STD;
            output[offset + 2] = (Color.blue(pixel) / 255f - NORMALIZE_MEAN) / NORMALIZE_STD;
        }
        return output;
    }

    private static float[] softmax(float[] logits, float max) {
        float[] result = new float[logits.length];
        double total = 0.0;
        for (int index = 0; index < logits.length; index++) {
            result[index] = (float) Math.exp(logits[index] - max);
            total += result[index];
        }
        if (total <= 0.0) {
            return result;
        }
        for (int index = 0; index < logits.length; index++) {
            result[index] = (float) (result[index] / total);
        }
        return result;
    }

    // ---------------------------------------------------------------------------
    // 라벨 읽기
    // ---------------------------------------------------------------------------

    private List<String> readLabelsFromAssets() {
        try (InputStream stream = assets.open(LABELS_FILE)) {
            List<String> lines = readLines(stream);
            Log.i(TAG, "라벨 파일에서 " + lines.size() + "개를 읽었습니다: " + LABELS_FILE);
            return lines;
        } catch (IOException missing) {
            Log.w(TAG, LABELS_FILE + " 이 없어 모델 메타데이터 라벨을 사용합니다.");
            return Collections.emptyList();
        }
    }

    private List<String> readLabelsFromMetadata() {
        try (InputStream modelStream = assets.open(MODEL_FILE)) {
            byte[] modelBytes = readAllBytes(modelStream);
            MetadataExtractor extractor = new MetadataExtractor(ByteBuffer.wrap(modelBytes));
            if (!extractor.hasMetadata()) {
                Log.w(TAG, "모델에 메타데이터가 없습니다.");
                return Collections.emptyList();
            }
            try (InputStream labelStream = extractor.getAssociatedFile(METADATA_LABELS_FILE)) {
                if (labelStream == null) {
                    return Collections.emptyList();
                }
                List<String> lines = readLines(labelStream);
                Log.i(TAG, "메타데이터에서 " + lines.size() + "개 라벨을 읽었습니다.");
                return lines;
            }
        } catch (Exception error) {
            Log.w(TAG, "메타데이터 라벨을 읽지 못했습니다.", error);
            return Collections.emptyList();
        }
    }

    private static List<String> readLines(InputStream stream) throws IOException {
        List<String> lines = new ArrayList<>();
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8)
        );
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.replace("\uFEFF", "").trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    private static byte[] readAllBytes(InputStream stream) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8 * 1024];
        int read;
        while ((read = stream.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        return buffer.toByteArray();
    }
}
