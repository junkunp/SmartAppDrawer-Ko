package com.zhao.appdrawer;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Modern 4-step bottom-sheet onboarding carousel (pure Java, zero third-party deps).
 * Follows the exact grouped-card aesthetic of SettingsSheetHelper with capsule page indicators,
 * swipe navigation, animated step transitions, and 1-tap quick actions.
 */
final class OnboardingSheetHelper {
    private OnboardingSheetHelper() {}

    private static final class CardItem {
        final int iconRes;
        final int tintColor;
        final String title;
        final String desc;

        CardItem(int iconRes, int tintColor, String title, String desc) {
            this.iconRes = iconRes;
            this.tintColor = tintColor;
            this.title = title;
            this.desc = desc;
        }
    }

    private static final class StepData {
        final int heroIcon;
        final int accentColor;
        final String title;
        final String subtitle;
        final CardItem[] cards;
        final String actionLabel;
        final int actionType; // 0=none, 1=pickWallpaper, 2=openSettings, 3=openUserGuide

        StepData(int heroIcon, int accentColor, String title, String subtitle,
                 CardItem[] cards, String actionLabel, int actionType) {
            this.heroIcon = heroIcon;
            this.accentColor = accentColor;
            this.title = title;
            this.subtitle = subtitle;
            this.cards = cards;
            this.actionLabel = actionLabel;
            this.actionType = actionType;
        }
    }

    static void show(Activity activity, DialogsController.Host host, DialogsController dialogs, boolean replay) {
        if (!host.isAlive()) return;
        final ThemeUtils th = host.getThemeUtils();
        final PrefsStore prefs = host.getPrefs();
        final RuleEngine eng = host.getRepo().getRuleEngine();
        final boolean hasCustomWall = WallpaperBlurHelper.exists(activity);

        final int cBlue = th.night ? Color.parseColor("#8AB4F8") : Color.parseColor("#1A73E8");
        final int cPurple = th.night ? Color.parseColor("#C4B5FD") : Color.parseColor("#7C3AED");
        final int cGreen = th.night ? Color.parseColor("#86EFAC") : Color.parseColor("#16A34A");
        final int cAmber = th.night ? Color.parseColor("#FDBA74") : Color.parseColor("#EA580C");

        final StepData[] steps = {
                new StepData(
                        R.drawable.ic_cat_all,
                        cBlue,
                        "免 Key 秒分类 · 更细更省心",
                        "专为强迫症懒人打造的极轻量应用抽屉",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_cat_tool, cBlue,
                                        "内置离线规则词典",
                                        "自带 " + eng.getCategoryCount() + " 个细分分类、"
                                                + eng.getExceptionCount() + " 条特例、"
                                                + eng.getTokenCount() + " 条规则，断网也能秒归类。"),
                                new CardItem(R.drawable.ic_cat_all, cPurple,
                                        "一应用多标签（•• 标记）",
                                        "同一应用可同时归入多个细分栏；长按右侧标签可快速删改/合并，长按图标可手改标签或置顶。"),
                                new CardItem(R.drawable.ic_search, cGreen,
                                        "全局搜 + 回车直启",
                                        "支持中文、全拼与首字母（如 zfb），按输入法回车键直接打开首个匹配应用。")
                        },
                        null, 0
                ),
                new StepData(
                        R.drawable.ic_cat_photo,
                        cPurple,
                        "选一次壁纸 · 全预设通用",
                        "锤子宫格 / 壁纸透视 / 纯透壁纸 / 极简纯净随心切",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_cat_photo, cPurple,
                                        "零重选 · 自动复用",
                                        "选一次本地图片后，在「壁纸透视（模糊）」与「纯透壁纸（原图无蒙版）」间切换自动复用，无需重选。"),
                                new CardItem(R.drawable.ic_cat_common, cGreen,
                                        "120Hz 零残影零黑底",
                                        "本地壁纸走实心渲染，彻底告别 ColorOS 等机型上的桌面残影、白底闪烁与模糊失效。"),
                                new CardItem(R.drawable.ic_settings, cBlue,
                                        "高度个性化",
                                        "支持第三方图标包、格子透明度、隐藏应用名与分类数量，以及深浅色跟随系统。")
                        },
                        hasCustomWall ? "更换本地壁纸" : "先选一张本地壁纸（推荐）", 1
                ),
                new StepData(
                        R.drawable.ic_tile_drawer,
                        cGreen,
                        "单手侧滑 · 随时呼出",
                        "不用退回桌面翻屏，在任意应用里一滑即开",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_tile_drawer, cGreen,
                                        "边缘侧滑把手",
                                        "舒适的单手握持位置，可调透明度、宽窄与配色；开启时建议顺手点击「防后台误杀」。"),
                                new CardItem(R.drawable.ic_cat_all, cBlue,
                                        "零后台替代入口",
                                        "可在下拉控制中心添加「智能抽屉」磁贴，或在桌面放置可滚动分类小组件。"),
                                new CardItem(R.drawable.ic_cat_recent, cAmber,
                                        "常用 / 最近更精准",
                                        "在「设置」授予使用情况访问权限后，高频使用和最近打开的应用会自动排在前面。")
                        },
                        "打开设置配置把手与权限", 2
                ),
                new StepData(
                        R.drawable.ic_sparkle,
                        cAmber,
                        "可选 AI 分类 · 一键领 Key",
                        "默认本地秒分；需要更细致时再按需手动触发",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_cat_ai, cAmber,
                                        "1 分钟免费领 Key 指南",
                                        "内置硅基流动 / 魔搭 / Gemini 等常用预设，没填 Key 也能点顶部「✦ AI 分类」看图文步骤。"),
                                new CardItem(R.drawable.ic_cat_common, cGreen,
                                        "完全可控 · 可撤销",
                                        "默认纯手动点击触发，零后台流量；支持仅对新应用增量分类，并支持一键撤销恢复。"),
                                new CardItem(R.drawable.ic_cat_read, cBlue,
                                        "随时回看教程",
                                        "之后在「⋯ 更多 → 使用教程」可随时重看本引导，或打开含高清图卡的在线文档。")
                        },
                        "查看在线图文教程", 3
                )
        };

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(th.night ? Color.parseColor("#141923") : Color.parseColor("#F5F7FB"));
        float topR = th.dp(activity, 24f);
        sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0, 0, 0, 0});
        sheet.setBackground(sheetBg);

        // Drag handle pill
        View handle = new View(activity);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setColor(th.night ? 0x44FFFFFF : 0x260F172A);
        hBg.setCornerRadius(th.dp(activity, 99f));
        handle.setBackground(hBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(th.dp(activity, 38), th.dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.topMargin = th.dp(activity, 10);
        hLp.bottomMargin = th.dp(activity, 4);
        sheet.addView(handle, hLp);

        // Top bar: step badge + skip button
        LinearLayout topBar = new LinearLayout(activity);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(th.dp(activity, 18), th.dp(activity, 6), th.dp(activity, 14), th.dp(activity, 4));

        final TextView stepBadge = new TextView(activity);
        stepBadge.setTextSize(11.5f);
        stepBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        stepBadge.setPadding(th.dp(activity, 10), th.dp(activity, 4), th.dp(activity, 10), th.dp(activity, 4));
        topBar.addView(stepBadge);

        View topSpacer = new View(activity);
        topBar.addView(topSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        final TextView skipBtn = new TextView(activity);
        skipBtn.setText(replay ? "关闭" : "跳过");
        skipBtn.setTextSize(13f);
        skipBtn.setTextColor(th.colorSub);
        skipBtn.setPadding(th.dp(activity, 10), th.dp(activity, 6), th.dp(activity, 10), th.dp(activity, 6));
        skipBtn.setBackground(th.borderlessRipple(99f, activity));
        skipBtn.setOnClickListener(v -> {
            prefs.setOnboardingDone(true);
            dialog.dismiss();
        });
        topBar.addView(skipBtn);
        sheet.addView(topBar);

        // Scrollable step content container
        final ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final LinearLayout contentWrap = new LinearLayout(activity);
        contentWrap.setOrientation(LinearLayout.VERTICAL);
        contentWrap.setPadding(th.dp(activity, 18), th.dp(activity, 8), th.dp(activity, 18), th.dp(activity, 12));
        scroll.addView(contentWrap);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Capsule page indicator dots
        final LinearLayout dotsRow = new LinearLayout(activity);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        dotsRow.setPadding(0, th.dp(activity, 6), 0, th.dp(activity, 10));
        final View[] dots = new View[steps.length];
        for (int i = 0; i < steps.length; i++) {
            View dot = new View(activity);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(th.dp(activity, 6), th.dp(activity, 6));
            if (i > 0) dlp.leftMargin = th.dp(activity, 6);
            dots[i] = dot;
            dotsRow.addView(dot, dlp);
        }
        sheet.addView(dotsRow);

        // Footer buttons
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(th.dp(activity, 16), th.dp(activity, 8), th.dp(activity, 16), th.dp(activity, 16));
        footer.setBackgroundColor(th.night ? Color.parseColor("#181E2A") : Color.WHITE);

        final TextView prevBtn = new TextView(activity);
        prevBtn.setText("上一步");
        prevBtn.setTextSize(14f);
        prevBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        prevBtn.setTextColor(th.colorText);
        prevBtn.setGravity(Gravity.CENTER);
        prevBtn.setBackground(pillBg(activity, th,
                th.night ? Color.parseColor("#243044") : Color.parseColor("#EEF2F8"),
                th.night ? 0x24FFFFFF : 0x140F172A, 12f));
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(0, th.dp(activity, 46), 0.9f);
        prevLp.rightMargin = th.dp(activity, 10);
        footer.addView(prevBtn, prevLp);

        final TextView nextBtn = new TextView(activity);
        nextBtn.setTextSize(14.5f);
        nextBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nextBtn.setTextColor(Color.WHITE);
        nextBtn.setGravity(Gravity.CENTER);
        nextBtn.setBackground(th.accentGradientPillDrawable(activity, 12f, true));
        footer.addView(nextBtn, new LinearLayout.LayoutParams(0, th.dp(activity, 46), 1.6f));
        sheet.addView(footer);

        final int[] curStep = {0};
        final Runnable[] renderHolder = new Runnable[1];
        final int[] slideDir = {0}; // 1=forward, -1=backward

        renderHolder[0] = () -> {
            final int idx = curStep[0];
            final StepData sd = steps[idx];

            // Badge
            stepBadge.setText((idx + 1) + " / " + steps.length);
            stepBadge.setTextColor(sd.accentColor);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setColor(Color.argb(th.night ? 46 : 26,
                    Color.red(sd.accentColor), Color.green(sd.accentColor), Color.blue(sd.accentColor)));
            badgeBg.setCornerRadius(th.dp(activity, 99f));
            stepBadge.setBackground(badgeBg);

            // Content rebuild
            contentWrap.removeAllViews();

            // Hero icon circle + title + subtitle
            LinearLayout heroRow = new LinearLayout(activity);
            heroRow.setOrientation(LinearLayout.VERTICAL);
            heroRow.setGravity(Gravity.CENTER_HORIZONTAL);
            heroRow.setPadding(th.dp(activity, 4), th.dp(activity, 2), th.dp(activity, 4), th.dp(activity, 14));

            FrameLayout iconWrap = new FrameLayout(activity);
            GradientDrawable iconCircle = new GradientDrawable();
            iconCircle.setShape(GradientDrawable.OVAL);
            iconCircle.setColor(Color.argb(th.night ? 48 : 24,
                    Color.red(sd.accentColor), Color.green(sd.accentColor), Color.blue(sd.accentColor)));
            iconCircle.setStroke(Math.max(1, th.dp(activity, 1f)),
                    Color.argb(th.night ? 80 : 48,
                            Color.red(sd.accentColor), Color.green(sd.accentColor), Color.blue(sd.accentColor)));
            iconWrap.setBackground(iconCircle);
            ImageView heroIv = new ImageView(activity);
            heroIv.setImageResource(sd.heroIcon);
            heroIv.setColorFilter(sd.accentColor);
            FrameLayout.LayoutParams hivLp = new FrameLayout.LayoutParams(th.dp(activity, 28), th.dp(activity, 28));
            hivLp.gravity = Gravity.CENTER;
            iconWrap.addView(heroIv, hivLp);
            LinearLayout.LayoutParams iwLp = new LinearLayout.LayoutParams(th.dp(activity, 58), th.dp(activity, 58));
            iwLp.bottomMargin = th.dp(activity, 12);
            heroRow.addView(iconWrap, iwLp);

            TextView titleTv = new TextView(activity);
            titleTv.setText(sd.title);
            titleTv.setTextSize(18.5f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            titleTv.setTextColor(th.colorText);
            titleTv.setGravity(Gravity.CENTER);
            heroRow.addView(titleTv);

            TextView subTv = new TextView(activity);
            subTv.setText(sd.subtitle);
            subTv.setTextSize(12.5f);
            subTv.setTextColor(th.colorSub);
            subTv.setGravity(Gravity.CENTER);
            subTv.setPadding(th.dp(activity, 8), th.dp(activity, 5), th.dp(activity, 8), 0);
            heroRow.addView(subTv);
            contentWrap.addView(heroRow);

            // Structured mini feature cards
            for (CardItem ci : sd.cards) {
                LinearLayout card = new LinearLayout(activity);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(th.dp(activity, 13), th.dp(activity, 12), th.dp(activity, 13), th.dp(activity, 12));
                GradientDrawable cBg = new GradientDrawable();
                cBg.setColor(th.night ? Color.parseColor("#1B2331") : Color.WHITE);
                cBg.setCornerRadius(th.dp(activity, 14f));
                cBg.setStroke(Math.max(1, th.dp(activity, 0.6f)), th.night ? 0x1EFFFFFF : 0x100F172A);
                card.setBackground(cBg);

                FrameLayout icBox = new FrameLayout(activity);
                GradientDrawable icBg = new GradientDrawable();
                icBg.setCornerRadius(th.dp(activity, 10f));
                icBg.setColor(Color.argb(th.night ? 44 : 22,
                        Color.red(ci.tintColor), Color.green(ci.tintColor), Color.blue(ci.tintColor)));
                icBox.setBackground(icBg);
                ImageView iv = new ImageView(activity);
                iv.setImageResource(ci.iconRes);
                iv.setColorFilter(ci.tintColor);
                FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(th.dp(activity, 18), th.dp(activity, 18));
                ivLp.gravity = Gravity.CENTER;
                icBox.addView(iv, ivLp);
                LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(th.dp(activity, 36), th.dp(activity, 36));
                ibLp.rightMargin = th.dp(activity, 12);
                card.addView(icBox, ibLp);

                LinearLayout textCol = new LinearLayout(activity);
                textCol.setOrientation(LinearLayout.VERTICAL);
                TextView ct = new TextView(activity);
                ct.setText(ci.title);
                ct.setTextSize(13.5f);
                ct.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                ct.setTextColor(th.colorText);
                textCol.addView(ct);

                TextView cd = new TextView(activity);
                cd.setText(ci.desc);
                cd.setTextSize(12f);
                cd.setLineSpacing(th.dp(activity, 2f), 1.0f);
                cd.setTextColor(th.colorSub);
                cd.setPadding(0, th.dp(activity, 3), 0, 0);
                textCol.addView(cd);
                card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.bottomMargin = th.dp(activity, 9);
                contentWrap.addView(card, clp);
            }

            // Optional 1-tap quick action button
            if (sd.actionLabel != null && sd.actionType > 0) {
                TextView actBtn = new TextView(activity);
                actBtn.setText(sd.actionLabel);
                actBtn.setTextSize(13f);
                actBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                actBtn.setTextColor(sd.accentColor);
                actBtn.setGravity(Gravity.CENTER);
                actBtn.setPadding(th.dp(activity, 12), th.dp(activity, 10), th.dp(activity, 12), th.dp(activity, 10));
                actBtn.setBackground(pillBg(activity, th,
                        Color.argb(th.night ? 36 : 18,
                                Color.red(sd.accentColor), Color.green(sd.accentColor), Color.blue(sd.accentColor)),
                        Color.argb(th.night ? 86 : 56,
                                Color.red(sd.accentColor), Color.green(sd.accentColor), Color.blue(sd.accentColor)),
                        12f));
                actBtn.setOnClickListener(v -> {
                    prefs.setOnboardingDone(true);
                    dialog.dismiss();
                    if (sd.actionType == 1) {
                        host.requestPickCustomWallpaper();
                    } else if (sd.actionType == 2) {
                        dialogs.showSettings();
                    } else if (sd.actionType == 3) {
                        String repo = activity.getString(R.string.github_repo_url).trim();
                        if (repo.isEmpty()) repo = "https://github.com/feiflyfly/SmartAppDrawer";
                        dialogs.openExternalUrl(repo + "/blob/main/docs/USER_GUIDE.md");
                    }
                });
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                alp.topMargin = th.dp(activity, 3);
                contentWrap.addView(actBtn, alp);
            }

            // Update capsule dots
            for (int i = 0; i < dots.length; i++) {
                boolean active = (i == idx);
                LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) dots[i].getLayoutParams();
                dlp.width = th.dp(activity, active ? 20 : 6);
                dlp.height = th.dp(activity, 6);
                dots[i].setLayoutParams(dlp);
                GradientDrawable dBg = new GradientDrawable();
                dBg.setColor(active ? sd.accentColor : (th.night ? 0x33FFFFFF : 0x260F172A));
                dBg.setCornerRadius(th.dp(activity, 99f));
                dots[i].setBackground(dBg);
            }

            // Footer button states
            prevBtn.setVisibility(idx == 0 ? View.GONE : View.VISIBLE);
            nextBtn.setText(idx < steps.length - 1 ? "下一步" : "开始使用");
            skipBtn.setVisibility(idx == steps.length - 1 && !replay ? View.INVISIBLE : View.VISIBLE);
            scroll.scrollTo(0, 0);

            // Subtle directional transition when stepping
            if (slideDir[0] != 0) {
                contentWrap.animate().cancel();
                contentWrap.setAlpha(0.15f);
                contentWrap.setTranslationX(slideDir[0] * th.dp(activity, 24));
                contentWrap.animate()
                        .alpha(1f)
                        .translationX(0f)
                        .setDuration(200L)
                        .setInterpolator(new DecelerateInterpolator(2.0f))
                        .start();
            }
        };

        prevBtn.setOnClickListener(v -> {
            if (curStep[0] > 0) {
                slideDir[0] = -1;
                curStep[0]--;
                renderHolder[0].run();
            }
        });
        nextBtn.setOnClickListener(v -> {
            if (curStep[0] < steps.length - 1) {
                slideDir[0] = 1;
                curStep[0]++;
                renderHolder[0].run();
            } else {
                prefs.setOnboardingDone(true);
                dialog.dismiss();
            }
        });

        // Horizontal swipe navigation on the card area
        final float[] downXY = new float[2];
        final float swipeThresh = th.dp(activity, 48f);
        scroll.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                downXY[0] = ev.getRawX();
                downXY[1] = ev.getRawY();
            } else if (act == MotionEvent.ACTION_UP) {
                float dx = ev.getRawX() - downXY[0];
                float dy = ev.getRawY() - downXY[1];
                if (Math.abs(dx) > swipeThresh && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                    if (dx < 0 && curStep[0] < steps.length - 1) {
                        slideDir[0] = 1;
                        curStep[0]++;
                        renderHolder[0].run();
                        return true;
                    } else if (dx > 0 && curStep[0] > 0) {
                        slideDir[0] = -1;
                        curStep[0]--;
                        renderHolder[0].run();
                        return true;
                    }
                }
            }
            return false;
        });

        dialog.setOnCancelListener(d -> prefs.setOnboardingDone(true));
        renderHolder[0].run();

        dialog.setContentView(sheet);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int sheetWidth = Math.min(dm.widthPixels, th.dp(activity, 540));
            int sheetHeight = Math.min(Math.round(dm.heightPixels * 0.78f), th.dp(activity, 640));
            w.setLayout(sheetWidth, sheetHeight);
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = th.night ? 0.62f : 0.36f;
            w.setAttributes(wlp);
        }
        dialog.show();
    }

    private static RippleDrawable pillBg(Activity a, ThemeUtils th, int fillColor, int strokeColor, float radiusDp) {
        float r = th.dp(a, radiusDp);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(fillColor);
        fill.setCornerRadius(r);
        fill.setStroke(Math.max(1, th.dp(a, 0.8f)), strokeColor);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(r);
        return new RippleDrawable(ColorStateList.valueOf(th.colorRipple), fill, mask);
    }
}
