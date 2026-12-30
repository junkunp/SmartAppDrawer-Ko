package com.zhao.appdrawer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Pure-Java, zero-dependency, permission-free offline wallpaper storage and StackBlur engine.
 *
 * Replaces fragile OEM cross-window blur APIs (FLAG_BLUR_BEHIND / setBackgroundBlurRadius)
 * with a strictly opaque, 120Hz hardware-accelerated CenterCrop bitmap backdrop that works
 * identically across Android 8.0–15+ with zero black screens, zero halos, and zero blur drops.
 */
public final class WallpaperBlurHelper {
    private static final String SRC_FILE = "custom_wallpaper_src.jpg";
    private static final String BLUR_FILE = "custom_wallpaper_blur.jpg";
    private static final String META_FILE = "custom_wallpaper_blur.meta";
    private static final int MAX_SRC_EDGE = 1280;
    private static final int MAX_BLUR_EDGE = 420;
    private static final int MAX_STACK_RADIUS = 42;
    private static final int MAX_INPUT_BYTES = 24 * 1024 * 1024; // 24 MB safety guard

    private static final Object IO_LOCK = new Object();

    private WallpaperBlurHelper() {}

    public static File srcFile(Context ctx) {
        return new File(ctx.getFilesDir(), SRC_FILE);
    }

    public static File blurFile(Context ctx) {
        return new File(ctx.getFilesDir(), BLUR_FILE);
    }

    private static File metaFile(Context ctx) {
        return new File(ctx.getFilesDir(), META_FILE);
    }

    public static boolean exists(Context ctx) {
        if (ctx == null) return false;
        File f = srcFile(ctx);
        return f.exists() && f.isFile() && f.length() > 0;
    }

    public static void clear(Context ctx) {
        if (ctx == null) return;
        synchronized (IO_LOCK) {
            safeDelete(srcFile(ctx));
            safeDelete(blurFile(ctx));
            safeDelete(metaFile(ctx));
            safeDelete(new File(ctx.getFilesDir(), SRC_FILE + ".tmp"));
            safeDelete(new File(ctx.getFilesDir(), BLUR_FILE + ".tmp"));
            safeDelete(new File(ctx.getFilesDir(), META_FILE + ".tmp"));
        }
    }

    /**
     * Imports an image picked via ACTION_OPEN_DOCUMENT into private app storage,
     * fixing EXIF orientation and downscaling safely. Returns true on success.
     */
    public static boolean saveSourceFromUri(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return false;
        synchronized (IO_LOCK) {
            byte[] bytes = null;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                if (is == null) return false;
                byte[] buf = new byte[8192];
                int total = 0;
                int n;
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_INPUT_BYTES) {
                        return false;
                    }
                    bos.write(buf, 0, n);
                }
                bytes = bos.toByteArray();
            } catch (Throwable ignored) {
                return false;
            }
            if (bytes == null || bytes.length == 0) return false;

            Bitmap decoded = null;
            Bitmap oriented = null;
            Bitmap scaled = null;
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;

                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, MAX_SRC_EDGE * 2);
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (decoded == null) return false;

                int rotation = readExifRotation(bytes);
                if (rotation != 0) {
                    Matrix m = new Matrix();
                    m.postRotate(rotation);
                    oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), m, true);
                } else {
                    oriented = decoded;
                }

                scaled = downscaleIfNeeded(oriented, MAX_SRC_EDGE, false);

                File tmp = new File(ctx.getFilesDir(), SRC_FILE + ".tmp");
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)) {
                        safeDelete(tmp);
                        return false;
                    }
                    fos.getFD().sync();
                }
                File dst = srcFile(ctx);
                if (!tmp.renameTo(dst)) {
                    safeDelete(dst);
                    if (!tmp.renameTo(dst)) {
                        safeDelete(tmp);
                        return false;
                    }
                }
                // Invalidate blur cache so it regenerates from the new source
                safeDelete(blurFile(ctx));
                safeDelete(metaFile(ctx));
                return true;
            } catch (Throwable ignored) {
                safeDelete(new File(ctx.getFilesDir(), SRC_FILE + ".tmp"));
                return false;
            } finally {
                if (scaled != null && scaled != oriented && scaled != decoded) scaled.recycle();
                if (oriented != null && oriented != decoded) oriented.recycle();
                if (decoded != null) decoded.recycle();
            }
        }
    }

    /**
     * Fast UI-thread-safe cache lookup: returns the cached bitmap ONLY if already rendered
     * for blurRadiusPx (zero StackBlur work on the main thread).
     */
    public static Bitmap loadCachedOnly(Context ctx, int blurRadiusPx) {
        if (ctx == null) return null;
        synchronized (IO_LOCK) {
            File src = srcFile(ctx);
            if (!src.exists() || src.length() == 0) return null;
            int stackRadius = mapBlurRadius(blurRadiusPx);
            if (stackRadius <= 0) {
                return decodeFileSafe(src, MAX_SRC_EDGE, Bitmap.Config.RGB_565);
            }
            String expectedMeta = "r=" + stackRadius + "|m=" + src.lastModified() + "|s=" + src.length();
            File blur = blurFile(ctx);
            File meta = metaFile(ctx);
            if (blur.exists() && blur.length() > 0 && expectedMeta.equals(readMeta(meta))) {
                return decodeFileSafe(blur, MAX_BLUR_EDGE, Bitmap.Config.RGB_565);
            }
            return null;
        }
    }

    /**
     * Loads the cached blurred wallpaper (or generates it atomically if missing/stale).
     * Never call recycle() on the returned Bitmap if attached to a Drawable.
     */
    public static Bitmap loadOrRender(Context ctx, int blurRadiusPx) {
        if (ctx == null) return null;
        synchronized (IO_LOCK) {
            File src = srcFile(ctx);
            if (!src.exists() || src.length() == 0) return null;

            int stackRadius = mapBlurRadius(blurRadiusPx);
            if (stackRadius <= 0) {
                return decodeFileSafe(src, MAX_SRC_EDGE, Bitmap.Config.RGB_565);
            }

            String expectedMeta = "r=" + stackRadius + "|m=" + src.lastModified() + "|s=" + src.length();
            File blur = blurFile(ctx);
            File meta = metaFile(ctx);
            if (blur.exists() && blur.length() > 0 && expectedMeta.equals(readMeta(meta))) {
                Bitmap cached = decodeFileSafe(blur, MAX_BLUR_EDGE, Bitmap.Config.RGB_565);
                if (cached != null) return cached;
            }

            Bitmap small = null;
            Bitmap work = null;
            try {
                small = decodeFileSafe(src, MAX_BLUR_EDGE, Bitmap.Config.ARGB_8888);
                if (small == null) return null;
                work = downscaleIfNeeded(small, MAX_BLUR_EDGE, true);
                if (!work.isMutable()) {
                    Bitmap mut = work.copy(Bitmap.Config.ARGB_8888, true);
                    if (work != small) work.recycle();
                    work = mut;
                }
                if (work == null) return null;
                if (work != small) {
                    small.recycle();
                    small = null;
                }

                stackBlurInPlace(work, stackRadius);

                File tmpBlur = new File(ctx.getFilesDir(), BLUR_FILE + ".tmp");
                try (FileOutputStream fos = new FileOutputStream(tmpBlur)) {
                    if (work.compress(Bitmap.CompressFormat.JPEG, 90, fos)) {
                        fos.getFD().sync();
                    }
                }
                if (tmpBlur.exists() && tmpBlur.length() > 0) {
                    if (!tmpBlur.renameTo(blur)) {
                        safeDelete(blur);
                        tmpBlur.renameTo(blur);
                    }
                    writeMeta(meta, expectedMeta);
                }
                Bitmap result = work;
                work = null;
                return result;
            } catch (Throwable ignored) {
                safeDelete(new File(ctx.getFilesDir(), BLUR_FILE + ".tmp"));
                return null;
            } finally {
                if (work != null) work.recycle();
                if (small != null) small.recycle();
            }
        }
    }

    /** Maps UI slider (0..120px) to StackBlur radius on a 420px downsampled bitmap. */
    static int mapBlurRadius(int blurRadiusPx) {
        if (blurRadiusPx <= 0) return 0;
        int r = Math.round(blurRadiusPx * 0.35f);
        if (r < 1) r = 1;
        if (r > MAX_STACK_RADIUS) r = MAX_STACK_RADIUS;
        return r;
    }

    private static Bitmap decodeFileSafe(File file, int maxEdge, Bitmap.Config config) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxEdge);
            opts.inPreferredConfig = config;
            opts.inMutable = (config == Bitmap.Config.ARGB_8888);
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap downscaleIfNeeded(Bitmap src, int maxEdge, boolean needMutable) {
        int w = src.getWidth();
        int h = src.getHeight();
        int longest = Math.max(w, h);
        if (longest <= maxEdge) {
            return src;
        }
        float scale = (float) maxEdge / (float) longest;
        int nw = Math.max(2, Math.round(w * scale));
        int nh = Math.max(2, Math.round(h * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(src, nw, nh, true);
        if (needMutable && !scaled.isMutable()) {
            Bitmap mut = scaled.copy(Bitmap.Config.ARGB_8888, true);
            if (scaled != src) scaled.recycle();
            return mut;
        }
        return scaled;
    }

    private static int computeSampleSize(int width, int height, int reqMaxEdge) {
        int longest = Math.max(width, height);
        int sample = 1;
        while ((longest / (sample * 2)) >= reqMaxEdge) {
            sample *= 2;
        }
        return Math.max(1, sample);
    }

    private static int readExifRotation(byte[] bytes) {
        try (java.io.ByteArrayInputStream bis = new java.io.ByteArrayInputStream(bytes)) {
            ExifInterface exif = new ExifInterface(bis);
            int ori = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (ori) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static String readMeta(File meta) {
        try {
            if (!meta.exists() || meta.length() == 0 || meta.length() > 256) return "";
            return new String(Files.readAllBytes(meta.toPath()), StandardCharsets.UTF_8).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void writeMeta(File meta, String content) {
        try {
            File tmp = new File(meta.getParentFile(), meta.getName() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            }
            if (!tmp.renameTo(meta)) {
                safeDelete(meta);
                tmp.renameTo(meta);
            }
        } catch (Throwable ignored) {}
    }

    private static void safeDelete(File f) {
        try {
            if (f != null && f.exists()) f.delete();
        } catch (Throwable ignored) {}
    }

    /**
     * Mario Klingemann's fast pure-Java integer StackBlur (in-place on ARGB_8888 bitmap).
     * Forces opaque alpha (0xFF) on every output pixel for maximum compositor stability.
     */
    static void stackBlurInPlace(Bitmap bitmap, int radius) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        if (radius < 1 || w < 2 || h < 2) return;

        int[] pix = new int[w * h];
        bitmap.getPixels(pix, 0, w, 0, 0, w, h);

        int wm = w - 1;
        int hm = h - 1;
        int wh = w * h;
        int div = radius + radius + 1;

        int[] r = new int[wh];
        int[] g = new int[wh];
        int[] b = new int[wh];
        int rsum, gsum, bsum, x, y, i, p, yp, yi, yw;
        int[] vmin = new int[Math.max(w, h)];

        int divsum = (div + 1) >> 1;
        divsum *= divsum;
        int[] dv = new int[256 * divsum];
        for (i = 0; i < 256 * divsum; i++) {
            dv[i] = (i / divsum);
        }

        yw = yi = 0;
        int[][] stack = new int[div][3];
        int stackpointer;
        int stackstart;
        int[] sir;
        int rbs;
        int r1 = radius + 1;
        int routsum, goutsum, boutsum;
        int rinsum, ginsum, binsum;

        for (y = 0; y < h; y++) {
            rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
            for (i = -radius; i <= radius; i++) {
                p = pix[yi + Math.min(wm, Math.max(i, 0))];
                sir = stack[i + radius];
                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = (p & 0x0000ff);
                rbs = r1 - Math.abs(i);
                rsum += sir[0] * rbs;
                gsum += sir[1] * rbs;
                bsum += sir[2] * rbs;
                if (i > 0) {
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                } else {
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                }
            }
            stackpointer = radius;

            for (x = 0; x < w; x++) {
                r[yi] = dv[rsum];
                g[yi] = dv[gsum];
                b[yi] = dv[bsum];

                rsum -= routsum;
                gsum -= goutsum;
                bsum -= boutsum;

                stackstart = stackpointer - radius + div;
                sir = stack[stackstart % div];

                routsum -= sir[0];
                goutsum -= sir[1];
                boutsum -= sir[2];

                if (y == 0) {
                    vmin[x] = Math.min(x + radius + 1, wm);
                }
                p = pix[yw + vmin[x]];

                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = (p & 0x0000ff);

                rinsum += sir[0];
                ginsum += sir[1];
                binsum += sir[2];

                rsum += rinsum;
                gsum += ginsum;
                bsum += binsum;

                stackpointer = (stackpointer + 1) % div;
                sir = stack[stackpointer % div];

                routsum += sir[0];
                goutsum += sir[1];
                boutsum += sir[2];

                rinsum -= sir[0];
                ginsum -= sir[1];
                binsum -= sir[2];

                yi++;
            }
            yw += w;
        }

        for (x = 0; x < w; x++) {
            rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
            yp = -radius * w;
            for (i = -radius; i <= radius; i++) {
                yi = Math.max(0, yp) + x;
                sir = stack[i + radius];
                sir[0] = r[yi];
                sir[1] = g[yi];
                sir[2] = b[yi];
                rbs = r1 - Math.abs(i);
                rsum += r[yi] * rbs;
                gsum += g[yi] * rbs;
                bsum += b[yi] * rbs;
                if (i > 0) {
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                } else {
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                }
                if (i < hm) {
                    yp += w;
                }
            }
            yi = x;
            stackpointer = radius;
            for (y = 0; y < h; y++) {
                pix[yi] = 0xff000000 | (dv[rsum] << 16) | (dv[gsum] << 8) | dv[bsum];

                rsum -= routsum;
                gsum -= goutsum;
                bsum -= boutsum;

                stackstart = stackpointer - radius + div;
                sir = stack[stackstart % div];

                routsum -= sir[0];
                goutsum -= sir[1];
                boutsum -= sir[2];

                if (x == 0) {
                    vmin[y] = Math.min(y + r1, hm) * w;
                }
                p = x + vmin[y];

                sir[0] = r[p];
                sir[1] = g[p];
                sir[2] = b[p];

                rinsum += sir[0];
                ginsum += sir[1];
                binsum += sir[2];

                rsum += rinsum;
                gsum += ginsum;
                bsum += binsum;

                stackpointer = (stackpointer + 1) % div;
                sir = stack[stackpointer];

                routsum += sir[0];
                goutsum += sir[1];
                boutsum += sir[2];

                rinsum -= sir[0];
                ginsum -= sir[1];
                binsum -= sir[2];

                yi += w;
            }
        }

        bitmap.setPixels(pix, 0, w, 0, 0, w, h);
    }

    /**
     * Strictly opaque single-pass CenterCrop bitmap Drawable with optional translucent tint veil.
     * Adapts dynamically to orientation/foldable size changes with zero allocations.
     */
    public static final class CenterCropTintDrawable extends Drawable {
        private final Bitmap bitmap;
        private final int tintColor;
        private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final RectF dstRect = new RectF();

        public CenterCropTintDrawable(Bitmap bitmap, int tintColor) {
            this.bitmap = bitmap;
            this.tintColor = tintColor;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int vw = bounds.width();
            int vh = bounds.height();
            if (vw <= 0 || vh <= 0) return;

            int overallAlpha = bmpPaint.getAlpha();
            if (overallAlpha <= 0) return;

            if (bitmap != null && !bitmap.isRecycled()) {
                int bw = bitmap.getWidth();
                int bh = bitmap.getHeight();
                if (bw > 0 && bh > 0) {
                    float scale = Math.max((float) vw / bw, (float) vh / bh);
                    float dw = bw * scale;
                    float dh = bh * scale;
                    float left = bounds.left + (vw - dw) * 0.5f;
                    float top = bounds.top + (vh - dh) * 0.5f;
                    dstRect.set(left, top, left + dw, top + dh);
                    canvas.drawBitmap(bitmap, null, dstRect, bmpPaint);
                }
            } else {
                int fallback = (overallAlpha << 24) | (tintColor & 0x00FFFFFF);
                canvas.drawColor(fallback);
                return;
            }

            int baseTintAlpha = Color.alpha(tintColor);
            if (baseTintAlpha > 0) {
                int effTintAlpha = Math.round(baseTintAlpha * (overallAlpha / 255f));
                if (effTintAlpha > 0) {
                    int scaledTint = Color.argb(effTintAlpha,
                            Color.red(tintColor), Color.green(tintColor), Color.blue(tintColor));
                    canvas.drawColor(scaledTint);
                }
            }
        }

        @Override public void setAlpha(int alpha) { bmpPaint.setAlpha(Math.max(0, Math.min(255, alpha))); }
        @Override public void setColorFilter(ColorFilter colorFilter) { bmpPaint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /**
     * Strictly opaque in-place crossfade Drawable for seamless 120Hz transitions between
     * blur radii, opacity levels, presets, and light/dark themes without swapping DecorView background.
     * Drops the previous Drawable immediately when the ease-out transition completes.
     */
    public static final class CrossfadeBackgroundDrawable extends Drawable {
        public static final int DEFAULT_DURATION_MS = 220;

        private Drawable prev;
        private Drawable curr;
        private long animStartMs;
        private int animDurationMs;
        private boolean animating;

        public CrossfadeBackgroundDrawable(Drawable initial) {
            this.curr = initial;
        }

        public void transitionTo(Drawable next, int durationMs) {
            if (next == null) return;
            if (curr == null || durationMs <= 0) {
                this.prev = null;
                this.curr = next;
                this.animating = false;
                syncBounds();
                invalidateSelf();
                return;
            }
            this.prev = this.curr;
            this.curr = next;
            this.animStartMs = android.os.SystemClock.uptimeMillis();
            this.animDurationMs = durationMs;
            this.animating = true;
            syncBounds();
            invalidateSelf();
        }

        private void syncBounds() {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            if (prev != null) prev.setBounds(b);
            if (curr != null) curr.setBounds(b);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            if (prev != null) prev.setBounds(bounds);
            if (curr != null) curr.setBounds(bounds);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty() || curr == null) return;

            if (!animating || prev == null) {
                curr.setAlpha(255);
                curr.setBounds(b);
                curr.draw(canvas);
                return;
            }

            long elapsed = android.os.SystemClock.uptimeMillis() - animStartMs;
            if (elapsed >= animDurationMs) {
                animating = false;
                prev = null;
                curr.setAlpha(255);
                curr.setBounds(b);
                curr.draw(canvas);
                return;
            }

            float raw = Math.max(0f, Math.min(1f, elapsed / (float) Math.max(1, animDurationMs)));
            // Smooth cubic ease-out
            float inv = 1f - raw;
            float eased = 1f - inv * inv * inv;
            int alpha = Math.round(eased * 255f);

            prev.setAlpha(255);
            prev.setBounds(b);
            prev.draw(canvas);

            if (alpha > 0) {
                curr.setAlpha(alpha);
                curr.setBounds(b);
                curr.draw(canvas);
            }
            invalidateSelf();
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {
            if (curr != null) curr.setColorFilter(colorFilter);
        }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
