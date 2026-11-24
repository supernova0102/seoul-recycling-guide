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
 * <p>라벨 개수만큼의 앞쪽 인덱스만 사용한다. 직접 학습한 모델로 교체하면
 * 출력 차원과 라벨 개수가 같아져 그대로 전체를 사용하게 된다.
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
    /** EfficientNet 계열 전처리: (pixel - mean) / std. */
    private static final float NORMALIZE_MEAN = 127.5f;
    private static final float NORMALIZE_STD = 127.5f;

    private static final int TOP_K = 3;

    private final AssetManager assets;

    private CompiledModel model;
    private List<String> labels = Collections.emptyList();
    private String errorMessage;

    public TrashClassifier(Context context) {
        this.assets = context.getApplicationContext().getAssets();
    }

    /** 분류 결과 1건(라벨 + 확신도). */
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
        /** 모델의 전체 출력 차원(예제 모델은 1000). */
        public final int outputCount;

        Result(List<Prediction> predictions, long inferenceTimeMs, int usedCount, int outputCount) {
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
     * <p>앞쪽 {@code min(라벨 수, 출력 차원)} 개 인덱스만 후보로 보고, 그 안에서 합계 1로
     * 재정규화한 뒤 상위 {@link #TOP_K} 개를 돌려준다.
     */
    public synchronized Result classify(Bitmap photo) throws LiteRtException {
        CompiledModel current = model;
        if (current == null) {
            throw new IllegalStateException("모델이 준비되지 않았습니다: " + errorMessage);
        }

        long startTime = SystemClock.uptimeMillis();

        Bitmap square = Bitmap.createScaledBitmap(photo, INPUT_SIZE, INPUT_SIZE, true);
        float[] input = normalize(square);
        if (square != photo) {
            square.recycle();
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

        List<String> currentLabels = labels;
        int limit = currentLabels.isEmpty()
                ? output.length
                : Math.min(currentLabels.size(), output.length);

        float total = 0f;
        for (int index = 0; index < limit; index++) {
            total += output[index];
        }

        List<Prediction> predictions = new ArrayList<>(limit);
        for (int index = 0; index < limit; index++) {
            float score = total > 0f ? output[index] / total : 0f;
            String label = index < currentLabels.size()
                    ? currentLabels.get(index)
                    : "class " + index;
            predictions.add(new Prediction(label, score));
        }

        predictions.sort((left, right) -> Float.compare(right.score, left.score));
        List<Prediction> top = new ArrayList<>(
                predictions.subList(0, Math.min(TOP_K, predictions.size()))
        );

        long inferenceTimeMs = SystemClock.uptimeMillis() - startTime;
        Log.i(TAG, "분류 완료: " + inferenceTimeMs + "ms, 사용 인덱스 " + limit + "/" + output.length);

        return new Result(top, inferenceTimeMs, limit, output.length);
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

    // ---------------------------------------------------------------------------
    // 전처리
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
            output[offset] = (Color.red(pixel) - NORMALIZE_MEAN) / NORMALIZE_STD;
            output[offset + 1] = (Color.green(pixel) - NORMALIZE_MEAN) / NORMALIZE_STD;
            output[offset + 2] = (Color.blue(pixel) - NORMALIZE_MEAN) / NORMALIZE_STD;
        }
        return output;
    }
}
