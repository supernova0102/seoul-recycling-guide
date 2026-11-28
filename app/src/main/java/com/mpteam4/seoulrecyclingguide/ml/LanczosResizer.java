package com.mpteam4.seoulrecyclingguide.ml;

import android.graphics.Bitmap;

/**
 * Lanczos3 리샘플러 (separable two-pass).
 *
 * <p>학습 캐시는 {@code prepare_cache.sh} 의 {@code mogrify -resize 224x224!} 로 만들어졌고,
 * ImageMagick 의 기본 resize 필터는 Lanczos 다. 추론 단계에서 bilinear 로 줄이면
 * 학습 때와 픽셀 도메인이 달라져서 같은 사진에도 전혀 다른 확률이 나온다(실측: 30% ↔ 84%).
 *
 * <p>Android {@link Bitmap} 은 Lanczos 를 제공하지 않으므로 직접 구현한다.
 * 커널은 PIL/torchvision 의 LANCZOS3 와 동일한 {@code sinc(x)sinc(x/3)} 이다.
 */
public final class LanczosResizer {

    /** Lanczos3: support = 3 (dest 픽셀 기준). */
    private static final int A = 3;

    private LanczosResizer() {
    }

    /**
     * {@code source} 를 {@code size × size} 로 Lanczos3 리샘플링한 새 Bitmap 을 만든다.
     *
     * <p>입력이 이미 같은 크기면 복사본을 돌려준다(호출자가 원본을 재활용하지 않도록).
     */
    public static Bitmap resize(Bitmap source, int size) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw new IllegalArgumentException("빈 이미지는 리샘플링할 수 없습니다.");
        }
        if (sourceWidth == size && sourceHeight == size) {
            return source.copy(Bitmap.Config.ARGB_8888, false);
        }

        int[] sourcePixels = new int[sourceWidth * sourceHeight];
        source.getPixels(sourcePixels, 0, sourceWidth, 0, 0, sourceWidth, sourceHeight);

        // 가로 패스: sourceWidth -> size, 높이는 그대로
        SamplePlan planX = SamplePlan.create(sourceWidth, size);
        float[] redPass = new float[size * sourceHeight];
        float[] greenPass = new float[size * sourceHeight];
        float[] bluePass = new float[size * sourceHeight];

        for (int y = 0; y < sourceHeight; y++) {
            int sourceRow = y * sourceWidth;
            int outputRow = y * size;
            for (int x = 0; x < size; x++) {
                int start = planX.start[x];
                int count = planX.counts[x];
                float[] weights = planX.weights[x];
                float red = 0f;
                float green = 0f;
                float blue = 0f;
                for (int tap = 0; tap < count; tap++) {
                    int pixel = sourcePixels[sourceRow + start + tap];
                    float weight = weights[tap];
                    red += ((pixel >> 16) & 0xFF) * weight;
                    green += ((pixel >> 8) & 0xFF) * weight;
                    blue += (pixel & 0xFF) * weight;
                }
                int index = outputRow + x;
                redPass[index] = red;
                greenPass[index] = green;
                bluePass[index] = blue;
            }
        }

        // 세로 패스: sourceHeight -> size
        SamplePlan planY = SamplePlan.create(sourceHeight, size);
        int[] outputPixels = new int[size * size];

        for (int y = 0; y < size; y++) {
            int start = planY.start[y];
            int count = planY.counts[y];
            float[] weights = planY.weights[y];
            int outputRow = y * size;
            for (int x = 0; x < size; x++) {
                float red = 0f;
                float green = 0f;
                float blue = 0f;
                for (int tap = 0; tap < count; tap++) {
                    int index = (start + tap) * size + x;
                    float weight = weights[tap];
                    red += redPass[index] * weight;
                    green += greenPass[index] * weight;
                    blue += bluePass[index] * weight;
                }
                outputPixels[outputRow + x] = 0xFF000000
                        | (clamp(red) << 16)
                        | (clamp(green) << 8)
                        | clamp(blue);
            }
        }

        return Bitmap.createBitmap(outputPixels, size, size, Bitmap.Config.ARGB_8888);
    }

    private static int clamp(float value) {
        if (value <= 0f) {
            return 0;
        }
        if (value >= 255f) {
            return 255;
        }
        return Math.round(value);
    }

    /** Lanczos3 커널: sinc(x)·sinc(x/3). */
    private static float lanczos(double x) {
        double distance = Math.abs(x);
        if (distance < 1e-8) {
            return 1f;
        }
        if (distance >= A) {
            return 0f;
        }
        double scaled = Math.PI * distance;
        return (float) (A * Math.sin(scaled) * Math.sin(scaled / A) / (scaled * scaled));
    }

    /** dest 픽셀마다 (source 시작 인덱스, 탭 수, 정규화된 가중치)를 미리 계산한다. */
    private static final class SamplePlan {
        final int[] start;
        final int[] counts;
        final float[][] weights;

        private SamplePlan(int[] start, int[] counts, float[][] weights) {
            this.start = start;
            this.counts = counts;
            this.weights = weights;
        }

        static SamplePlan create(int sourceSize, int targetSize) {
            double scale = (double) sourceSize / targetSize;
            double filterScale = Math.max(scale, 1.0);
            double support = A * filterScale;

            int[] start = new int[targetSize];
            int[] counts = new int[targetSize];
            float[][] weights = new float[targetSize][];

            for (int index = 0; index < targetSize; index++) {
                double center = (index + 0.5) * scale;
                int left = (int) Math.floor(center - support);
                int right = (int) Math.ceil(center + support);
                if (left < 0) {
                    left = 0;
                }
                if (right > sourceSize) {
                    right = sourceSize;
                }
                int count = right - left;
                if (count <= 0) {
                    left = 0;
                    count = 1;
                }

                float[] taps = new float[count];
                double total = 0.0;
                for (int tap = 0; tap < count; tap++) {
                    double offset = ((left + tap + 0.5) - center) / filterScale;
                    taps[tap] = lanczos(offset);
                    total += taps[tap];
                }
                if (total != 0.0) {
                    for (int tap = 0; tap < count; tap++) {
                        taps[tap] = (float) (taps[tap] / total);
                    }
                }

                start[index] = left;
                counts[index] = count;
                weights[index] = taps;
            }

            return new SamplePlan(start, counts, weights);
        }
    }
}
