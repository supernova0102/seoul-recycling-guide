package com.mpteam4.seoulrecyclingguide.ml;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;

/** 갤러리 Uri / 카메라 촬영 파일을 화면 표시용 Bitmap 으로 읽어온다. */
public final class ImageBitmaps {

    private static final String TAG = "ImageBitmaps";
    /** 미리보기 + 분류용으로 충분한 해상도까지만 디코드한다. */
    private static final int MAX_DECODE_SIZE = 1024;

    private ImageBitmaps() {
    }

    /**
     * Uri 에서 Bitmap 을 읽고 EXIF 회전을 반영한다.
     *
     * <p>카메라 앱이 세로 사진을 가로로 저장하는 경우가 많아, 회전을 보정하지 않으면
     * 분류 결과가 크게 흔들린다.
     */
    public static Bitmap decode(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = openStream(resolver, uri)) {
            BitmapFactory.decodeStream(stream, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("이미지를 읽을 수 없습니다.");
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap bitmap;
        try (InputStream stream = openStream(resolver, uri)) {
            bitmap = BitmapFactory.decodeStream(stream, null, options);
        }
        if (bitmap == null) {
            throw new IOException("이미지를 읽을 수 없습니다.");
        }

        return rotate(bitmap, readRotation(resolver, uri));
    }

    private static InputStream openStream(ContentResolver resolver, Uri uri) throws IOException {
        InputStream stream = resolver.openInputStream(uri);
        if (stream == null) {
            throw new IOException("이미지를 열 수 없습니다.");
        }
        return stream;
    }

    private static int sampleSize(int width, int height) {
        int sample = 1;
        while (width / sample > MAX_DECODE_SIZE || height / sample > MAX_DECODE_SIZE) {
            sample *= 2;
        }
        return sample;
    }

    private static int readRotation(ContentResolver resolver, Uri uri) {
        try (InputStream stream = openStream(resolver, uri)) {
            ExifInterface exif = new ExifInterface(stream);
            switch (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            )) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception ignored) {
            Log.w(TAG, "EXIF 회전 정보를 읽지 못했습니다.");
            return 0;
        }
    }

    private static Bitmap rotate(Bitmap bitmap, int degrees) {
        if (degrees == 0) {
            return bitmap;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true
        );
        if (rotated != bitmap) {
            bitmap.recycle();
        }
        return rotated;
    }
}
