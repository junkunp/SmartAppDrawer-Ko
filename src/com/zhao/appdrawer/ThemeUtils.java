package com.zhao.appdrawer;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/**
 * Google-inspired Material You / DayNight palette, multi-layer frosted glass drawables,
 * real wallpaper blur, ripples, and system-bar theming.
 */
public final class ThemeUtils {
    public final boolean night;
    public final int colorBg;
    public final int colorSurface;
    public final int colorText;
    public final int colorSub;
    public final int colorAccent;
    public final int colorAccentLight;
    public final int colorStar;
    public final int colorDanger;
    public final int colorRipple;

    public ThemeUtils(Context ctx) {
        int ui = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        this.night = (ui == Configuration.UI_MODE_NIGHT_YES);
        this.colorBg = Color.parseColor(night ? "#0F131A" : "#F3F6FB");
        this.colorSurface = Color.parseColor(night ? "#1C212B" : "#FFFFFF");
        this.colorText = Color.parseColor(night ? "#E8EAED" : "#1F2937");
        this.colorSub = Color.parseColor(night ? "#9AA0A6" : "#5F6368");
        this.colorAccent = Color.parseColor("#1A73E8");
        this.colorAccentLight = Color.parseColor("#4285F4");
        this.colorStar = Color.parseColor("#F9AB00");
        this.colorDanger = Color.parseColor(night ? "#F28B82" : "#D93025");
        this.colorRipple = night ? 0x2EFFFFFF : 0x1E1A73E8;
    }

    public int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public GradientDrawable ambientBackground() {
        int[] colors = night
                ? new int[]{Color.parseColor("#0B1120"), Color.parseColor("#121A2B"), Color.parseColor("#1B1528")}
                : new int[]{Color.parseColor("#E6EFFC"), Color.parseColor("#F3F6FC"), Color.parseColor("#F9EAE8")};
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
    }

    public Drawable cardDrawable(Context ctx, boolean glassOn, int frost, float radiusDp, boolean withRipple) {
        float r = dp(ctx, radiusDp);
        Drawable surface;
        if (glassOn) {
            int alphaTop = Math.min(248, Math.max(58, (int) (78 + frost * 1.65f)));
            int alphaBot = Math.min(238, Math.max(40, (int) (54 + frost * 1.55f)));
            int base = night ? Color.parseColor("#1E2532") : Color.WHITE;
            int cTop = Color.argb(alphaTop, Color.red(base), Color.green(base), Color.blue(base));
            int cBot = Color.argb(alphaBot, Color.red(base), Color.green(base), Color.blue(base));

            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{cTop, cBot});
            fill.setCornerRadius(r);
            int innerStroke = night ? Color.argb(58, 255, 255, 255) : Color.argb(175, 255, 255, 255);
            fill.setStroke(Math.max(1, dp(ctx, 0.9f)), innerStroke);

            // Subtle crisp outer hairline rim gives glass cards depth without muddy shadow halos
            GradientDrawable outerRim = new GradientDrawable();
            outerRim.setColor(Color.TRANSPARENT);
            outerRim.setCornerRadius(r);
            int rimColor = night ? Color.argb(46, 0, 0, 0) : Color.argb(20, 15, 23, 42);
            outerRim.setStroke(Math.max(1, dp(ctx, 0.7f)), rimColor);

            surface = new LayerDrawable(new Drawable[]{fill, outerRim});
        } else {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(colorSurface);
            shape.setStroke(Math.max(1, dp(ctx, 0.6f)), night ? 0x22FFFFFF : 0x160F172A);
            shape.setCornerRadius(r);
            surface = shape;
        }
        if (!withRipple) return surface;
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(r);
        return new RippleDrawable(ColorStateList.valueOf(colorRipple), surface, mask);
    }

    public Drawable glassCircleDrawable(Context ctx, boolean glassOn, int frost) {
        return cardDrawable(ctx, glassOn, Math.min(100, frost + 10), 999f, true);
    }

    public Drawable accentGradientPillDrawable(Context ctx, float radiusDp, boolean glassOn) {
        float r = dp(ctx, radiusDp);
        int top = glassOn
                ? Color.argb(240, Color.red(colorAccentLight), Color.green(colorAccentLight), Color.blue(colorAccentLight))
                : colorAccentLight;
        int bot = glassOn
                ? Color.argb(242, Color.red(colorAccent), Color.green(colorAccent), Color.blue(colorAccent))
                : colorAccent;
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bot});
        shape.setCornerRadius(r);
        shape.setStroke(Math.max(1, dp(ctx, 0.75f)), Color.argb(66, 255, 255, 255));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(r);
        return new RippleDrawable(ColorStateList.valueOf(0x3DFFFFFF), shape, mask);
    }

    public Drawable miniBadgeDrawable(Context ctx, boolean selected, boolean starred) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(ctx, 99f));
        if (selected) {
            bg.setColor(colorAccent);
            bg.setStroke(Math.max(1, dp(ctx, 0.8f)), Color.argb(180, 255, 255, 255));
        } else if (starred) {
            bg.setColor(night ? Color.argb(190, 32, 37, 48) : Color.argb(225, 255, 251, 235));
            bg.setStroke(Math.max(1, dp(ctx, 0.6f)), night ? Color.argb(70, 249, 171, 0) : Color.argb(60, 242, 153, 0));
        } else {
            bg.setColor(night ? Color.argb(185, 32, 42, 58) : Color.argb(220, 232, 240, 254));
            bg.setStroke(Math.max(1, dp(ctx, 0.5f)), night ? Color.argb(60, 138, 180, 248) : Color.argb(45, 26, 115, 232));
        }
        return bg;
    }

    public Drawable pillDrawable(Context ctx, int fillColor, float radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fillColor);
        shape.setCornerRadius(dp(ctx, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, shape);
    }

    public Drawable borderlessRipple(float radiusDp, Context ctx) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(ctx, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(colorRipple), null, mask);
    }

    /**
     * Applies edge-to-edge transparent bars, proper light/dark system icons,
     * and optional real wallpaper background + Android 12+ cross-window blur.
     */
    public void applyWindowStyle(Activity activity, View root, boolean glassOn, boolean wallpaperBg, int blurRadius) {
        Window window = activity.getWindow();
        if (window == null) return;

        // Edge-to-edge layout behind status & navigation bars
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        } else {
            View decor = window.getDecorView();
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!night) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }

        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);

        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = window.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(night ? 0 : mask, mask);
            }
        }

        // Real wallpaper transparency + Android 12+ Window blur behind
        if (wallpaperBg) {
            window.setFormat(android.graphics.PixelFormat.TRANSLUCENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int scrimAlpha = night ? 128 : 148;
            if (Build.VERSION.SDK_INT >= 31) {
                window.setDimAmount(0f);
                boolean blurSupported = false;
                try {
                    blurSupported = activity.getWindowManager().isCrossWindowBlurEnabled();
                } catch (Throwable ignored) {}
                if (blurSupported && blurRadius > 0) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    WindowManager.LayoutParams lp = window.getAttributes();
                    lp.setBlurBehindRadius(blurRadius);
                    window.setAttributes(lp);
                    window.setBackgroundBlurRadius(blurRadius);
                    scrimAlpha = night ? 115 : 138;
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    window.setBackgroundBlurRadius(0);
                    scrimAlpha = night ? 165 : 185;
                }
            }
            int base = night ? Color.parseColor("#0F1520") : Color.parseColor("#F5F8FD");
            root.setBackgroundColor(Color.argb(scrimAlpha, Color.red(base), Color.green(base), Color.blue(base)));
        } else {
            window.setFormat(android.graphics.PixelFormat.OPAQUE);
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            if (Build.VERSION.SDK_INT >= 31) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                window.setBackgroundBlurRadius(0);
            }
            window.setBackgroundDrawable(new ColorDrawable(colorBg));
            if (glassOn) {
                root.setBackground(ambientBackground());
            } else {
                root.setBackgroundColor(colorBg);
            }
        }
    }

    public int dialogThemeRes() {
        return night
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }
}
