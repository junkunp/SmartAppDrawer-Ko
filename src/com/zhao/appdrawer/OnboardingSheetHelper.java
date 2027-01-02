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
                        "키 없이 즉시 분류 · 더 세밀하고 편하게",
                        "꼼꼼한 분류를 원하는 분들을 위한 초경량 앱 서랍",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_cat_tool, cBlue,
                                        "내장 오프라인 규칙 사전",
                                        "내장 세부 분류 " + eng.getCategoryCount() + "개, "
                                                + "예외 " + eng.getExceptionCount() + "개, "
                                                + "규칙 " + eng.getTokenCount() + "개로 오프라인에서도 즉시 분류합니다."),
                                new CardItem(R.drawable.ic_cat_all, cPurple,
                                        "한 앱에 여러 태그(•• 표시)",
                                        "한 앱을 여러 세부 분류에 동시에 넣을 수 있습니다. 오른쪽 분류를 길게 누르면 수정·삭제·병합, 아이콘을 길게 누르면 태그 편집·고정이 됩니다."),
                                new CardItem(R.drawable.ic_search, cGreen,
                                        "전체 검색 + Enter로 바로 열기",
                                        "한글 이름·초성(예: ㅋㅋㅌ)·영문·키워드로 검색하고, 키보드의 Enter를 누르면 첫 번째 일치 앱이 바로 열립니다.")
                        },
                        null, 0
                ),
                new StepData(
                        R.drawable.ic_cat_photo,
                        cPurple,
                        "배경 한 번만 선택 · 모든 프리셋 공용",
                        "심리스 그리드 / 배경 비침 / 순수 배경 / 미니멀 중 자유롭게",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_cat_photo, cPurple,
                                        "재선택 불필요 · 자동 재사용",
                                        "로컬 이미지를 한 번 고르면 「배경 비침(흐림)」과 「순수 배경(원본, 마스크 없음)」 사이를 오가도 다시 고를 필요가 없습니다."),
                                new CardItem(R.drawable.ic_cat_common, cGreen,
                                        "120Hz 잔상 없음 · 검은 배경 없음",
                                        "로컬 배경을 불투명하게 렌더링해 일부 기기(ColorOS 등)의 잔상·흰 화면 깜빡임·흐림 오류를 없앱니다."),
                                new CardItem(R.drawable.ic_settings, cBlue,
                                        "높은 개인화",
                                        "서드파티 아이콘팩, 타일 투명도, 앱 이름·분류 개수 숨기기, 시스템 다크 모드 자동 전환을 지원합니다.")
                        },
                        hasCustomWall ? "로컬 배경 이미지 변경" : "먼저 로컬 배경 이미지 선택(추천)", 1
                ),
                new StepData(
                        R.drawable.ic_tile_drawer,
                        cGreen,
                        "빠른 설정 타일 · 홈 화면 위젯",
                        "권한이나 백그라운드 실행 없이도 어디서든 앱 서랍을 바로 열 수 있습니다",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_tile_drawer, cGreen,
                                        "알림 패널의 「앱 서랍」 타일",
                                        "알림 패널을 내려 빠른 설정 편집에서 「앱 서랍」 타일을 추가하면 어떤 화면에서든 한 번에 열 수 있습니다. 상시 실행이나 화면 위 표시 권한이 필요 없습니다."),
                                new CardItem(R.drawable.ic_cat_all, cBlue,
                                        "홈 화면 분류 위젯 · 아이콘 길게 누르기",
                                        "홈 화면에 스크롤 가능한 분류 위젯을 놓거나, 앱 아이콘을 길게 눌러 자주 쓰는 앱·검색·AI 분류로 바로 들어갈 수 있습니다."),
                                new CardItem(R.drawable.ic_cat_recent, cAmber,
                                        "자주 쓰는 앱 / 최근 정확도 향상",
                                        "「설정」에서 사용 정보 접근 권한을 허용하면 자주 쓰고 최근에 연 앱이 앞에 자동으로 정렬됩니다.")
                        },
                        "설정에서 권한 구성하기", 2
                ),
                new StepData(
                        R.drawable.ic_sparkle,
                        cAmber,
                        "선택형 AI 분류 · 원클릭 Key 발급",
                        "기본은 로컬 즉시 분류, 더 세밀하게 원할 때만 수동으로 실행",
                        new CardItem[]{
                                new CardItem(R.drawable.ic_cat_ai, cAmber,
                                        "1분 무료 Key 발급 안내",
                                        "SiliconFlow / ModelScope / Gemini 등 자주 쓰는 프리셋이 내장되어 있고, Key가 없어도 상단 「✦ AI 분류」에서 단계별 안내를 볼 수 있습니다."),
                                new CardItem(R.drawable.ic_cat_common, cGreen,
                                        "완전한 통제 · 되돌리기 가능",
                                        "기본은 수동 클릭으로만 실행하며 백그라운드 통신이 없습니다. 새 앱만 증분 분류하거나 원클릭으로 되돌리기를 지원합니다."),
                                new CardItem(R.drawable.ic_cat_read, cBlue,
                                        "언제든 안내 다시 보기",
                                        "나중에 「⋯ 더보기 → 사용 안내」에서 이 안내를 다시 보거나 온라인 문서를 열 수 있습니다.")
                        },
                        "온라인 사용 안내 보기", 3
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
        skipBtn.setText(replay ? "닫기" : "건너뛰기");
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
        prevBtn.setText("이전");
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
                        if (repo.isEmpty()) repo = "https://github.com/junkunp/SmartAppDrawer-Ko";
                        dialogs.openExternalUrl(repo + "/blob/main/README.md");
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
            nextBtn.setText(idx < steps.length - 1 ? "다음" : "시작하기");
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
