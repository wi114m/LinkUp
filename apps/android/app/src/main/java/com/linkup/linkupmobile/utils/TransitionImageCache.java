package com.linkup.linkupmobile.utils;

import android.graphics.Bitmap;

public class TransitionImageCache {
    private static Bitmap bitmap;

    public static void setBitmap(Bitmap b) {
        bitmap = b;
    }

    public static Bitmap getBitmap() {
        return bitmap;
    }

    public static void clear() {
        bitmap = null;
    }
}