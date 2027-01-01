package com.zhao.appdrawer;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * Built-in 24-icon Material vector library + safe local gallery image cropping/caching
 * for custom category icons (zero third-party dependencies).
 */
public final class CategoryIcons {
    public static final String PREFIX_VEC = "vec:";
    public static final String PREFIX_FILE = "file:";
    private static final String ICON_DIR = "cat_icons";

    public static final String[] BUILTIN_NAMES = {
            "ic_cat_social", "ic_cat_food", "ic_cat_grocery", "ic_cat_shop",
            "ic_cat_finance", "ic_cat_map", "ic_cat_express", "ic_cat_gov",
            "ic_cat_bill", "ic_cat_health", "ic_cat_job", "ic_cat_home",
            "ic_cat_browser", "ic_cat_ai", "ic_cat_video", "ic_cat_game",
            "ic_cat_read", "ic_cat_photo", "ic_cat_cloud", "ic_cat_tool",
            "ic_cat_common", "ic_cat_recent", "ic_cat_all", "ic_cat_hidden"
    };

    public static final String[] BUILTIN_LABELS = {
            "소셜 말풍선", "배달·외식", "장보기 신선", "쇼핑백",
            "금융 지갑", "지도·교통", "택배 상자", "공공 방패",
            "전기·통신", "운동·건강", "업무·취업", "주거·부동산",
            "브라우저", "AI 반짝임", "영상·음악", "게임 패드",
            "독서·학습", "카메라·사진", "클라우드 백업", "도구·설정",
            "자주 쓰는 별", "최근 시계", "전체 그리드", "숨긴 눈"
    };

    private static final LruCache<String, Bitmap> FILE_CACHE = new LruCache<>(32);

    private CategoryIcons() {}

    public static String defaultVecForCategory(String catName) {
        if (catName == null) return "ic_cat_tool";
        if (RuleEngine.TAB_ALL.equals(catName)) return "ic_cat_all";
        if (RuleEngine.TAB_COMMON.equals(catName)) return "ic_cat_common";
        if (RuleEngine.TAB_RECENT.equals(catName)) return "ic_cat_recent";
        if (RuleEngine.TAB_HIDDEN.equals(catName)) return "ic_cat_hidden";

        String s = catName.toLowerCase(Locale.ROOT);
        if (s.contains("外卖") || s.contains("餐饮") || s.contains("美食") || s.contains("배달") || s.contains("외식") || s.contains("카페")) return "ic_cat_food";
        if (s.contains("买菜") || s.contains("生鲜") || s.contains("장보기") || s.contains("마트")) return "ic_cat_grocery";
        if (s.contains("购物") || s.contains("支付") || s.contains("电商") || s.contains("쇼핑") || s.contains("결제")) return "ic_cat_shop";
        if (s.contains("金融") || s.contains("银行") || s.contains("记账") || s.contains("股票") || s.contains("基金") || s.contains("금융") || s.contains("은행")) return "ic_cat_finance";
        if (s.contains("社交") || s.contains("聊天") || s.contains("社区") || s.contains("소셜") || s.contains("메신저")) return "ic_cat_social";
        if (s.contains("出行") || s.contains("地图") || s.contains("车") || s.contains("票") || s.contains("지도") || s.contains("교통")) return "ic_cat_map";
        if (s.contains("快递") || s.contains("物流") || s.contains("택배") || s.contains("배송")) return "ic_cat_express";
        if (s.contains("政务") || s.contains("社保") || s.contains("安全") || s.contains("密码") || s.contains("공공") || s.contains("행정") || s.contains("보안")) return "ic_cat_gov";
        if (s.contains("缴费") || s.contains("通信") || s.contains("공과금") || s.contains("통신")) return "ic_cat_bill";
        if (s.contains("健康") || s.contains("运动") || s.contains("건강") || s.contains("운동")) return "ic_cat_health";
        if (s.contains("求职") || s.contains("招聘") || s.contains("办公") || s.contains("취업") || s.contains("구인") || s.contains("업무")) return "ic_cat_job";
        if (s.contains("房产") || s.contains("租房") || s.contains("生活") || s.contains("부동산") || s.contains("주거")) return "ic_cat_home";
        if (s.contains("浏览") || s.contains("代理") || s.contains("网络") || s.contains("브라우저") || s.contains("프록시")) return "ic_cat_browser";
        if (s.contains("ai") || s.contains("智能") || s.contains("google") || s.contains("생산성")) return "ic_cat_ai";
        if (s.contains("视频") || s.contains("音乐") || s.contains("影音") || s.contains("영상") || s.contains("음악")) return "ic_cat_video";
        if (s.contains("游戏") || s.contains("게임")) return "ic_cat_game";
        if (s.contains("阅读") || s.contains("学习") || s.contains("小说") || s.contains("학습") || s.contains("독서")) return "ic_cat_read";
        if (s.contains("拍照") || s.contains("摄影") || s.contains("相册") || s.contains("图") || s.contains("사진") || s.contains("편집")) return "ic_cat_photo";
        if (s.contains("网盘") || s.contains("云") || s.contains("클라우드") || s.contains("저장소")) return "ic_cat_cloud";
        if (s.contains("커뮤니티")) return "ic_cat_social";
        if (s.contains("시스템")) return "ic_cat_tool";
        return "ic_cat_tool";
    }

    public static Drawable loadDrawable(Context ctx, String spec, String catName, int tintColor) {
        if (spec != null && spec.startsWith(PREFIX_FILE)) {
            String fname = spec.substring(PREFIX_FILE.length()).trim();
            Bitmap bmp = loadCachedFileBitmap(ctx, fname);
            if (bmp != null) {
                return new BitmapDrawable(ctx.getResources(), bmp);
            }
        }
        String vecName = (spec != null && spec.startsWith(PREFIX_VEC))
                ? spec.substring(PREFIX_VEC.length()).trim()
                : defaultVecForCategory(catName);
        int resId = ctx.getResources().getIdentifier(vecName, "drawable", ctx.getPackageName());
        if (resId == 0) {
            resId = ctx.getResources().getIdentifier("ic_cat_tool", "drawable", ctx.getPackageName());
        }
        Drawable d = resId != 0 ? ctx.getDrawable(resId) : null;
        if (d != null) {
            d = d.mutate();
            d.setColorFilter(tintColor, PorterDuff.Mode.SRC_IN);
        }
        return d;
    }

    private static Bitmap loadCachedFileBitmap(Context ctx, String fname) {
        if (fname.isEmpty()) return null;
        Bitmap cached = FILE_CACHE.get(fname);
        if (cached != null && !cached.isRecycled()) return cached;
        File f = new File(new File(ctx.getFilesDir(), ICON_DIR), fname);
        if (!f.exists()) return null;
        Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (bmp != null) FILE_CACHE.put(fname, bmp);
        return bmp;
    }

    /**
     * Safely decodes, center-crops, rounds corners (128x128), and stores as compact WebP
     * inside app-private files/cat_icons/. Returns "file:<name>" or null on failure.
     */
    public static String saveCustomImageFromUri(Context ctx, Uri uri) {
        if (uri == null) return null;
        ContentResolver cr = ctx.getContentResolver();
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = cr.openInputStream(uri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int sample = 1;
            int minDim = Math.min(bounds.outWidth, bounds.outHeight);
            while (minDim / (sample * 2) >= 128) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream is2 = cr.openInputStream(uri)) {
                if (is2 == null) return null;
                decoded = BitmapFactory.decodeStream(is2, null, opts);
            }
            if (decoded == null) return null;

            int size = 128;
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            RectF dst = new RectF(0, 0, size, size);
            canvas.drawRoundRect(dst, 28f, 28f, paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));

            int sw = decoded.getWidth();
            int sh = decoded.getHeight();
            int crop = Math.min(sw, sh);
            int sx = (sw - crop) / 2;
            int sy = (sh - crop) / 2;
            canvas.drawBitmap(decoded, new Rect(sx, sy, sx + crop, sy + crop), dst, paint);
            decoded.recycle();

            File dir = new File(ctx.getFilesDir(), ICON_DIR);
            if (!dir.exists()) dir.mkdirs();
            String fname = "cat_" + System.currentTimeMillis() + ".webp";
            File outFile = new File(dir, fname);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                Bitmap.CompressFormat fmt = Build.VERSION.SDK_INT >= 30
                        ? Bitmap.CompressFormat.WEBP_LOSSY
                        : Bitmap.CompressFormat.WEBP;
                out.compress(fmt, 88, fos);
            }
            FILE_CACHE.put(fname, out);
            return PREFIX_FILE + fname;
        } catch (Throwable e) {
            return null;
        }
    }
}
