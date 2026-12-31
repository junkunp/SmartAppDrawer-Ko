package com.zhao.appdrawer;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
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
 * Google-inspired Liquid Glass palette, Follow-System/Light/Dark theme modes,
 * adjustable background opacity, multi-layer frosted glass drawables, and flicker-free wallpaper blur.
 */
public final class ThemeUtils {
    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public final int themeMode;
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
        this(ctx, THEME_SYSTEM);
    }

    public ThemeUtils(Context ctx, int themeMode) {
        this.themeMode = themeMode;
        if (themeMode == THEME_LIGHT) {
            this.night = false;
        } else if (themeMode == THEME_DARK) {
            this.night = true;
        } else {
            int ui = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            this.night = (ui == Configuration.UI_MODE_NIGHT_YES);
        }
        this.colorBg = Color.parseColor(night ? "#0D121B" : "#F2F6FC");
        this.colorSurface = Color.parseColor(night ? "#1A2230" : "#FFFFFF");
        this.colorText = Color.parseColor(night ? "#EDF2F7" : "#1E293B");
        this.colorSub = Color.parseColor(night ? "#9AA6B8" : "#5F6B7A");
        this.colorAccent = Color.parseColor(night ? "#4C8BF5" : "#1A73E8");
        this.colorAccentLight = Color.parseColor(night ? "#6EA8FE" : "#4285F4");
        this.colorStar = Color.parseColor("#F9AB00");
        this.colorDanger = Color.parseColor(night ? "#F28B82" : "#D93025");
        this.colorRipple = night ? 0x2EFFFFFF : 0x1E1A73E8;
    }

    public int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    /**
     * Multi-layer Liquid Glass ambient background with adjustable opacity (0..100%).
     */
    public Drawable ambientBackground(int bgAlphaPct) {
        int a = Math.round(Math.max(0, Math.min(100, bgAlphaPct)) * 2.55f);
        int[] baseColors = night
                ? new int[]{
                    Color.argb(a, 11, 18, 34),
                    Color.argb(a, 17, 26, 46),
                    Color.argb(a, 24, 21, 44)}
                : new int[]{
                    Color.argb(a, 228, 239, 255),
                    Color.argb(a, 242, 246, 253),
                    Color.argb(a, 251, 236, 234)};
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR, baseColors);

        // Luminous top-left blue/cyan liquid glow
        int glow1Alpha = Math.round(a * (night ? 0.34f : 0.45f));
        GradientDrawable glow1 = new GradientDrawable();
        glow1.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow1.setGradientCenter(0.18f, 0.14f);
        glow1.setGradientRadius(900f);
        glow1.setColors(new int[]{
                Color.argb(glow1Alpha, 66, 133, 244),
                Color.TRANSPARENT
        });

        // Soft bottom-right warm/green liquid refraction
        int glow2Alpha = Math.round(a * (night ? 0.24f : 0.30f));
        GradientDrawable glow2 = new GradientDrawable();
        glow2.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow2.setGradientCenter(0.86f, 0.82f);
        glow2.setGradientRadius(820f);
        glow2.setColors(new int[]{
                Color.argb(glow2Alpha, 52, 168, 83),
                Color.TRANSPARENT
        });

        return new LayerDrawable(new Drawable[]{base, glow1, glow2});
    }

    public Drawable cardDrawable(Context ctx, boolean glassOn, int frost, float radiusDp, boolean withRipple) {
        float r = dp(ctx, radiusDp);
        Drawable surface;
        if (glassOn) {
            // Liquid Glass specular highlight + translucent body
            int alphaTop = Math.min(248, Math.max(46, (int) (68 + frost * 1.72f)));
            int alphaBot = Math.min(238, Math.max(32, (int) (46 + frost * 1.56f)));
            int base = night ? Color.parseColor("#1D2636") : Color.WHITE;
            int cTop = Color.argb(alphaTop, Color.red(base), Color.green(base), Color.blue(base));
            int cBot = Color.argb(alphaBot, Color.red(base), Color.green(base), Color.blue(base));

            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{cTop, cBot});
            fill.setCornerRadius(r);
            int innerStroke = night ? Color.argb(72, 255, 255, 255) : Color.argb(205, 255, 255, 255);
            fill.setStroke(Math.max(1, dp(ctx, 1.0f)), innerStroke);

            GradientDrawable outerRim = new GradientDrawable();
            outerRim.setColor(Color.TRANSPARENT);
            outerRim.setCornerRadius(r);
            int rimColor = night ? Color.argb(56, 0, 0, 0) : Color.argb(22, 15, 23, 42);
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

    /**
     * App grid card background supporting 0% (borderless flat), 1..99% (translucent frosted),
     * and 100% (solid rounded white/dark card).
     */
    public Drawable appCardDrawable(Context ctx, boolean glassOn, int cardAlphaPct, float radiusDp) {
        if (cardAlphaPct <= 0) {
            return borderlessRipple(radiusDp, ctx);
        }
        float r = dp(ctx, radiusDp);
        float t = Math.max(0f, Math.min(1f, cardAlphaPct / 100f));
        int base = night ? Color.parseColor("#1D2636") : Color.WHITE;
        Drawable surface;
        if (cardAlphaPct >= 100) {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(base);
            shape.setCornerRadius(r);
            shape.setStroke(Math.max(1, dp(ctx, 0.7f)), night ? 0x2AFFFFFF : 0x1A0F172A);
            surface = shape;
        } else if (glassOn) {
            int alphaTop = Math.min(255, Math.max(4, Math.round(t * 252f)));
            int alphaBot = Math.min(255, Math.max(3, Math.round(t * 236f)));
            int cTop = Color.argb(alphaTop, Color.red(base), Color.green(base), Color.blue(base));
            int cBot = Color.argb(alphaBot, Color.red(base), Color.green(base), Color.blue(base));

            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{cTop, cBot});
            fill.setCornerRadius(r);
            int strokeAlpha = Math.round(t * (night ? 76f : 210f));
            fill.setStroke(Math.max(1, dp(ctx, 1.0f)), Color.argb(strokeAlpha, 255, 255, 255));

            GradientDrawable outerRim = new GradientDrawable();
            outerRim.setColor(Color.TRANSPARENT);
            outerRim.setCornerRadius(r);
            int rimAlpha = Math.round(t * (night ? 56f : 24f));
            outerRim.setStroke(Math.max(1, dp(ctx, 0.7f)), night ? Color.argb(rimAlpha, 0, 0, 0) : Color.argb(rimAlpha, 15, 23, 42));

            surface = new LayerDrawable(new Drawable[]{fill, outerRim});
        } else {
            int alpha = Math.min(255, Math.max(4, Math.round(t * 255f)));
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base)));
            shape.setCornerRadius(r);
            shape.setStroke(Math.max(1, dp(ctx, 0.6f)),
                    Color.argb(Math.round(t * (night ? 34f : 22f)), night ? 255 : 15, night ? 255 : 23, night ? 255 : 42));
            surface = shape;
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(r);
        return new RippleDrawable(ColorStateList.valueOf(colorRipple), surface, mask);
    }

    /**
     * Authentic Smartisan OS ("锤子桌面") seamless grid tile drawable.
     * Uses exact-pixel 1px hairline bevels (top/left specular highlight + right/bottom divider)
     * with zero LayerDrawable density-scaling distortion and native ripple touch feedback.
     */
    public Drawable smartisanTileDrawable(Context ctx, boolean selected, int cardAlphaPct, boolean glassOn) {
        final boolean isNight = this.night;
        final int accent = this.colorAccentLight;
        final int alphaPct = Math.max(0, Math.min(100, cardAlphaPct));
        final float t = alphaPct / 100f;
        final int hairlinePx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.55f));

        final Drawable content = new Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint();

            @Override
            public void draw(android.graphics.Canvas c) {
                android.graphics.Rect b = getBounds();
                if (b.isEmpty()) return;
                float l = b.left, top = b.top, r = b.right, bot = b.bottom;

                if (selected) {
                    int fill = Color.argb(isNight ? 96 : 80,
                            Color.red(accent), Color.green(accent), Color.blue(accent));
                    paint.setShader(null);
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    paint.setColor(fill);
                    c.drawRect(l, top, r, bot, paint);
                } else if (alphaPct > 0) {
                    int baseR = isNight ? 28 : 250;
                    int baseG = isNight ? 36 : 252;
                    int baseB = isNight ? 50 : 255;
                    int aTop, aBot;
                    if (alphaPct >= 100) {
                        aTop = 255;
                        aBot = 255;
                    } else if (glassOn) {
                        // Subtle top-to-bottom glass pane sheen (matches Smartisan frosted grid)
                        aTop = Math.min(248, Math.round(t * 238f + 10f));
                        aBot = Math.min(238, Math.round(t * 204f));
                    } else {
                        aTop = Math.round(t * 255f);
                        aBot = aTop;
                    }
                    if (aTop != aBot) {
                        paint.setShader(new android.graphics.LinearGradient(
                                l, top, l, bot,
                                Color.argb(aTop, baseR, baseG, baseB),
                                Color.argb(aBot, baseR, baseG, baseB),
                                android.graphics.Shader.TileMode.CLAMP));
                    } else {
                        paint.setShader(null);
                        paint.setColor(Color.argb(aTop, baseR, baseG, baseB));
                    }
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    c.drawRect(l, top, r, bot, paint);
                    paint.setShader(null);
                }

                // Crisp Smartisan hairline dividers: bright top/left bevel, subtle dark right/bottom edge
                int hiAlpha = selected ? 90 : (isNight ? Math.round(22 + t * 24) : Math.round(58 + t * 90));
                int loAlpha = selected ? 80 : (isNight ? Math.round(68 + t * 42) : Math.round(22 + t * 22));
                paint.setStyle(android.graphics.Paint.Style.FILL);

                // Top specular highlight
                paint.setColor(Color.argb(hiAlpha, 255, 255, 255));
                c.drawRect(l, top, r, top + hairlinePx, paint);
                // Left highlight
                paint.setColor(Color.argb(Math.round(hiAlpha * 0.7f), 255, 255, 255));
                c.drawRect(l, top, l + hairlinePx, bot, paint);
                // Right hairline divider
                paint.setColor(isNight ? Color.argb(loAlpha, 0, 0, 0) : Color.argb(loAlpha, 15, 23, 42));
                c.drawRect(r - hairlinePx, top, r, bot, paint);
                // Bottom hairline divider
                paint.setColor(isNight ? Color.argb(loAlpha, 0, 0, 0) : Color.argb(loAlpha, 15, 23, 42));
                c.drawRect(l, bot - hairlinePx, r, bot, paint);
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };

        ColorDrawable mask = new ColorDrawable(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(colorRipple), content, mask);
    }

    /**
     * Outer hairline perimeter frame for the seamless Smartisan tile grid.
     */
    public Drawable smartisanGridOuterBorder(Context ctx, float radiusDp) {
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(dp(ctx, radiusDp));
        int strokePx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.65f));
        border.setStroke(strokePx, night ? Color.argb(54, 255, 255, 255) : Color.argb(36, 15, 23, 42));
        return border;
    }

    public Drawable glassCircleDrawable(Context ctx, boolean glassOn, int frost) {
        return cardDrawable(ctx, glassOn, Math.min(100, frost + 10), 999f, true);
    }

    public Drawable accentGradientPillDrawable(Context ctx, float radiusDp, boolean glassOn) {
        float r = dp(ctx, radiusDp);
        int top = glassOn
                ? Color.argb(242, Color.red(colorAccentLight), Color.green(colorAccentLight), Color.blue(colorAccentLight))
                : colorAccentLight;
        int bot = glassOn
                ? Color.argb(244, Color.red(colorAccent), Color.green(colorAccent), Color.blue(colorAccent))
                : colorAccent;
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bot});
        shape.setCornerRadius(r);
        shape.setStroke(Math.max(1, dp(ctx, 0.8f)), Color.argb(82, 255, 255, 255));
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
            bg.setColor(night ? Color.argb(195, 32, 37, 48) : Color.argb(230, 255, 251, 235));
            bg.setStroke(Math.max(1, dp(ctx, 0.6f)), night ? Color.argb(70, 249, 171, 0) : Color.argb(60, 242, 153, 0));
        } else {
            bg.setColor(night ? Color.argb(190, 32, 42, 58) : Color.argb(225, 232, 240, 254));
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
     * Applies edge-to-edge transparent bars, light/dark system icons, adjustable background opacity,
     * and flicker-free wallpaper blur.
     *
     * Idempotent: only updates Window format/flags/background when the state actually changes,
     * preventing ColorOS from tearing down and re-initializing cross-window blur ~1s after launch.
     */
    public Drawable applyWindowStyle(Activity activity, View root, boolean glassOn, int bgAlphaPct,
                                     boolean wallpaperBg, int blurRadius) {
        return applyWindowStyle(activity, root, glassOn, bgAlphaPct, wallpaperBg, blurRadius, true);
    }

    public Drawable applyWindowStyle(Activity activity, View root, boolean glassOn, int bgAlphaPct,
                                     boolean wallpaperBg, int blurRadius, boolean crossWindowBlurActive) {
        return applyWindowStyle(activity, root, glassOn, bgAlphaPct, wallpaperBg, blurRadius,
                crossWindowBlurActive, null);
    }

    public Drawable applyWindowStyle(Activity activity, View root, boolean glassOn, int bgAlphaPct,
                                     boolean wallpaperBg, int blurRadius, boolean crossWindowBlurActive,
                                     android.graphics.Bitmap customWallpaper) {
        Window window = activity.getWindow();
        if (window == null) return null;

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

        // Never dim behind window
        WindowManager.LayoutParams lp = window.getAttributes();
        boolean lpDirty = false;
        if ((lp.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
            lp.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            lpDirty = true;
        }
        if (lp.dimAmount != 0f) {
            lp.dimAmount = 0f;
            lpDirty = true;
        }

        // Priority 1: Local offline StackBlur custom wallpaper (100% opaque, zero OEM blur bugs!)
        if (customWallpaper != null && !customWallpaper.isRecycled()) {
            if (Build.VERSION.SDK_INT >= 30) {
                try { activity.setTranslucent(false); } catch (Throwable ignored) {}
            }
            if (lp.format != PixelFormat.OPAQUE) {
                lp.format = PixelFormat.OPAQUE;
                lpDirty = true;
            }
            if ((lp.flags & WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER) != 0) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER;
                lpDirty = true;
            }
            if ((lp.flags & WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lpDirty = true;
            }
            if (Build.VERSION.SDK_INT >= 31) {
                window.setBackgroundBlurRadius(0);
                if (lp.getBlurBehindRadius() != 0) {
                    lp.setBlurBehindRadius(0);
                    lpDirty = true;
                }
            }
            if (lpDirty) {
                window.setAttributes(lp);
            }
            int a = Math.round(Math.max(0, Math.min(100, bgAlphaPct)) * 2.55f);
            int tint = night
                    ? Color.argb(a, 14, 20, 34)
                    : Color.argb(a, 232, 238, 246);
            Drawable wallBackdrop = new WallpaperBlurHelper.CenterCropTintDrawable(customWallpaper, tint);
            applyOpaqueBackdrop(window, wallBackdrop);
            if (root.getBackground() != null) {
                root.setBackground(null);
            }
            return wallBackdrop;
        }

        boolean needsWallpaperLayer = wallpaperBg || bgAlphaPct < 100;
        boolean blurSupported = false;
        if (Build.VERSION.SDK_INT >= 31 && needsWallpaperLayer && wallpaperBg) {
            try {
                blurSupported = crossWindowBlurActive
                        && activity.getWindowManager().isCrossWindowBlurEnabled();
            } catch (Throwable ignored) {}
        }
        int effBlur = (wallpaperBg && blurSupported && blurRadius > 0) ? blurRadius : 0;

        // If wallpaper blur is requested but disabled by ROM/power-saver,
        // keep a soft readable veil (>= 74%) instead of flashing raw vivid wallpaper.
        // Note: blurRadius == 0 (e.g. "纯透壁纸") intentionally keeps effAlphaPct untouched (0%).
        int effAlphaPct = bgAlphaPct;
        if (wallpaperBg && blurRadius > 0 && !blurSupported && effAlphaPct < 74) {
            effAlphaPct = 74;
        }
        int a = Math.round(Math.max(0, Math.min(100, effAlphaPct)) * 2.55f);

        Drawable backdrop;
        if (needsWallpaperLayer) {
            if (Build.VERSION.SDK_INT >= 30) {
                try { activity.setTranslucent(true); } catch (Throwable ignored) {}
            }
            if (lp.format != PixelFormat.TRANSLUCENT) {
                lp.format = PixelFormat.TRANSLUCENT;
                lpDirty = true;
            }
            if ((lp.flags & WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER) == 0) {
                lp.flags |= WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER;
                lpDirty = true;
            }
            // Permanently keep FLAG_BLUR_BEHIND cleared: on ColorOS, FLAG_BLUR_BEHIND on an Activity
            // window triggers pure black #000000 + self-blurred icon halos on warm launch.
            if ((lp.flags & WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lpDirty = true;
            }
            if (Build.VERSION.SDK_INT >= 31 && lp.getBlurBehindRadius() != 0) {
                lp.setBlurBehindRadius(0);
                lpDirty = true;
            }
            if (lpDirty) {
                window.setAttributes(lp);
            }

            // Keep Window background strictly TRANSPARENT so backdrop is never double-blended
            Drawable curWinBg = window.getDecorView() != null ? window.getDecorView().getBackground() : null;
            if (!(curWinBg instanceof ColorDrawable) || ((ColorDrawable) curWinBg).getColor() != Color.TRANSPARENT) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
            // Apply PhoneWindow background blur after setting windowBackground so DecorView wraps cleanly.
            if (Build.VERSION.SDK_INT >= 31) {
                window.setBackgroundBlurRadius(effBlur);
            }

            if (wallpaperBg) {
                if (a <= 0) {
                    backdrop = new ColorDrawable(Color.TRANSPARENT);
                } else {
                    int baseColor = night
                            ? Color.argb(a, 14, 20, 34)
                            : Color.argb(a, 232, 238, 246);
                    backdrop = new ColorDrawable(baseColor);
                }
            } else if (glassOn) {
                backdrop = ambientBackground(effAlphaPct);
            } else {
                backdrop = new ColorDrawable(Color.argb(a, Color.red(colorBg), Color.green(colorBg), Color.blue(colorBg)));
            }
        } else {
            if (Build.VERSION.SDK_INT >= 30) {
                try { activity.setTranslucent(false); } catch (Throwable ignored) {}
            }
            if (lp.format != PixelFormat.OPAQUE) {
                lp.format = PixelFormat.OPAQUE;
                lpDirty = true;
            }
            if ((lp.flags & WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER) != 0) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER;
                lpDirty = true;
            }
            if ((lp.flags & WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lpDirty = true;
            }
            if (Build.VERSION.SDK_INT >= 31) {
                window.setBackgroundBlurRadius(0);
                if (lp.getBlurBehindRadius() != 0) {
                    lp.setBlurBehindRadius(0);
                    lpDirty = true;
                }
            }
            if (lpDirty) {
                window.setAttributes(lp);
            }
            backdrop = glassOn ? ambientBackground(100) : new ColorDrawable(colorBg);
            applyOpaqueBackdrop(window, backdrop);
        }
        if (root.getBackground() != null) {
            root.setBackground(null);
        }
        return backdrop;
    }

    private static void applyOpaqueBackdrop(Window window, Drawable next) {
        Drawable curWinBg = window.getDecorView() != null ? window.getDecorView().getBackground() : null;
        if (curWinBg instanceof WallpaperBlurHelper.CrossfadeBackgroundDrawable) {
            ((WallpaperBlurHelper.CrossfadeBackgroundDrawable) curWinBg)
                    .transitionTo(next, WallpaperBlurHelper.CrossfadeBackgroundDrawable.DEFAULT_DURATION_MS);
        } else {
            window.setBackgroundDrawable(new WallpaperBlurHelper.CrossfadeBackgroundDrawable(next));
        }
    }

    /**
     * Releases cross-window blur flags/radii when the drawer is hidden or destroyed,
     * preventing stale self-blur task snapshots and SurfaceControl leaks on ColorOS.
     */
    public void clearBlurBehind(Activity activity) {
        Window window = activity != null ? activity.getWindow() : null;
        if (window == null) return;
        WindowManager.LayoutParams lp = window.getAttributes();
        boolean lpDirty = false;
        if ((lp.flags & WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
            lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lpDirty = true;
        }
        if (Build.VERSION.SDK_INT >= 31) {
            try { window.setBackgroundBlurRadius(0); } catch (Throwable ignored) {}
            try {
                if (lp.getBlurBehindRadius() != 0) {
                    lp.setBlurBehindRadius(0);
                    lpDirty = true;
                }
            } catch (Throwable ignored) {}
        }
        if (lpDirty) {
            try { window.setAttributes(lp); } catch (Throwable ignored) {}
        }
    }

    public int dialogThemeRes() {
        return night
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }
}
