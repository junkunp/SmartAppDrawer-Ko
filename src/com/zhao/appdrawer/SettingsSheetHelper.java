package com.zhao.appdrawer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Modern grouped card-based bottom sheet for Settings (4 tabs: 外观 / 规则 / 把手 / AI)
 * and overflow More Tools menu. Zero third-party dependencies (pure Android SDK).
 */
final class SettingsSheetHelper {

    private SettingsSheetHelper() {}

    static void showSettingsSheet(Activity activity, DialogsController.Host host, DialogsController dialogs) {
        final ThemeUtils th = host.getThemeUtils();
        final PrefsStore prefs = host.getPrefs();
        final AppRepository repo = host.getRepo();
        final String ver = getVersionName(activity);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Outer sheet container (top-rounded surface matching system light/dark mode)
        final LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        int sheetColor = th.night ? Color.parseColor("#111827") : Color.parseColor("#F4F6FA");
        sheetBg.setColor(sheetColor);
        float topR = th.dp(activity, 22f);
        sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0, 0, 0, 0});
        sheetBg.setStroke(Math.max(1, th.dp(activity, 0.7f)),
                th.night ? Color.argb(46, 255, 255, 255) : Color.argb(18, 15, 23, 42));
        sheet.setBackground(sheetBg);

        // Grab handle
        View grab = new View(activity);
        GradientDrawable grabBg = new GradientDrawable();
        grabBg.setColor(th.night ? 0x44FFFFFF : 0x260F172A);
        grabBg.setCornerRadius(th.dp(activity, 99f));
        grab.setBackground(grabBg);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(th.dp(activity, 36), th.dp(activity, 4));
        gLp.gravity = Gravity.CENTER_HORIZONTAL;
        gLp.topMargin = th.dp(activity, 10);
        gLp.bottomMargin = th.dp(activity, 6);
        sheet.addView(grab, gLp);

        // Header row: title + version badge + close button
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(th.dp(activity, 18), th.dp(activity, 4), th.dp(activity, 14), th.dp(activity, 10));

        TextView title = new TextView(activity);
        title.setText("설정");
        title.setTextSize(20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(th.colorText);
        header.addView(title);

        TextView verPill = new TextView(activity);
        verPill.setText("v" + ver);
        verPill.setTextSize(11);
        verPill.setTextColor(th.colorAccent);
        verPill.setPadding(th.dp(activity, 8), th.dp(activity, 2), th.dp(activity, 8), th.dp(activity, 2));
        GradientDrawable vpBg = new GradientDrawable();
        vpBg.setColor(Color.argb(th.night ? 46 : 26,
                Color.red(th.colorAccent), Color.green(th.colorAccent), Color.blue(th.colorAccent)));
        vpBg.setCornerRadius(th.dp(activity, 99f));
        verPill.setBackground(vpBg);
        LinearLayout.LayoutParams vpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vpLp.leftMargin = th.dp(activity, 8);
        header.addView(verPill, vpLp);

        View headerSpacer = new View(activity);
        header.addView(headerSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView closeBtn = new TextView(activity);
        closeBtn.setText("✕");
        closeBtn.setTextSize(15);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setTextColor(th.colorSub);
        closeBtn.setBackground(th.borderlessRipple(99f, activity));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        header.addView(closeBtn, new LinearLayout.LayoutParams(th.dp(activity, 34), th.dp(activity, 34)));
        sheet.addView(header);

        // 4-tab segmented pill bar
        LinearLayout segWrap = new LinearLayout(activity);
        segWrap.setOrientation(LinearLayout.HORIZONTAL);
        segWrap.setPadding(th.dp(activity, 4), th.dp(activity, 4), th.dp(activity, 4), th.dp(activity, 4));
        GradientDrawable segBg = new GradientDrawable();
        segBg.setColor(th.night ? Color.parseColor("#1D2636") : Color.parseColor("#E6ECF5"));
        segBg.setCornerRadius(th.dp(activity, 13f));
        segWrap.setBackground(segBg);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.leftMargin = th.dp(activity, 16);
        swLp.rightMargin = th.dp(activity, 16);
        swLp.bottomMargin = th.dp(activity, 10);
        sheet.addView(segWrap, swLp);

        String[] tabNames = {"디자인", "규칙", "핸들", "AI"};
        TextView[] tabBtns = new TextView[tabNames.length];
        LinearLayout[] tabPages = new LinearLayout[tabNames.length];

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        FrameLayout pageHolder = new FrameLayout(activity);
        pageHolder.setPadding(th.dp(activity, 14), th.dp(activity, 2), th.dp(activity, 14), th.dp(activity, 16));
        scroll.addView(pageHolder);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            TextView tb = new TextView(activity);
            tb.setText(tabNames[i]);
            tb.setTextSize(13.5f);
            tb.setGravity(Gravity.CENTER);
            tb.setPadding(0, th.dp(activity, 8), 0, th.dp(activity, 8));
            tabBtns[i] = tb;
            segWrap.addView(tb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout page = new LinearLayout(activity);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
            tabPages[i] = page;
            pageHolder.addView(page, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            tb.setOnClickListener(v -> {
                switchTab(activity, th, tabBtns, tabPages, idx);
                scroll.scrollTo(0, 0);
            });
        }
        switchTab(activity, th, tabBtns, tabPages, 0);

        // ============================================================
        // TAB 0: 外观 (Appearance & Smartisan Grid)
        // ============================================================
        LinearLayout pLook = tabPages[0];

        // Card 1: Presets & Theme
        LinearLayout presetCard = cardGroup(activity, th, "빠른 프리셋과 테마");
        TextView presetStatus = subText(activity, th, "현재 프리셋: 심리스 그리드 · 기본 추천");
        presetCard.addView(presetStatus);

        LinearLayout presetRow = new LinearLayout(activity);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = th.dp(activity, 8);
        prLp.bottomMargin = th.dp(activity, 10);
        presetCard.addView(presetRow, prLp);

        TextView pBest = presetChip(activity, th, "심리스 그리드");
        TextView pWall = presetChip(activity, th, "배경 비침");
        TextView pPure = presetChip(activity, th, "순수 배경");
        TextView pFlat = presetChip(activity, th, "미니멀");
        presetRow.addView(pBest, chipLp(activity, th, true));
        presetRow.addView(pWall, chipLp(activity, th, true));
        presetRow.addView(pPure, chipLp(activity, th, true));
        presetRow.addView(pFlat, chipLp(activity, th, false));

        presetCard.addView(fieldLabel(activity, th, "라이트 / 다크 모드"));
        Spinner themeSpinner = styledSpinner(activity, th, new String[]{
                "시스템 설정 따르기(자동 전환)", "항상 라이트 모드", "항상 다크 모드"});
        themeSpinner.setSelection(prefs.getThemeMode());
        presetCard.addView(themeSpinner);
        pLook.addView(presetCard);

        // Card 2: Grid & Smartisan tiles
        LinearLayout gridCard = cardGroup(activity, th, "그리드 타일과 아이콘");
        gridCard.addView(fieldLabel(activity, th, "앱 그리드 스타일"));
        Spinner appCardStyleSpinner = styledSpinner(activity, th, new String[]{
                "심리스 그리드(기본, 얇은 구분선)", "둥근 마이크로 카드(10dp 개별 카드)"});
        appCardStyleSpinner.setSelection(prefs.getAppCardStyle());
        gridCard.addView(appCardStyleSpinner);

        TextView appCardAlphaVal = valueBadge(activity, th, prefs.getAppCardAlpha() + "%");
        SeekBar appCardAlphaBar = new SeekBar(activity);
        appCardAlphaBar.setMax(100);
        appCardAlphaBar.setProgress(prefs.getAppCardAlpha());
        gridCard.addView(sliderHeader(activity, th, "타일 불투명도(투명 ↔ 반투명 ↔ 불투명)", appCardAlphaVal));
        gridCard.addView(appCardAlphaBar);

        gridCard.addView(fieldLabel(activity, th, "그리드 열 수"));
        Spinner colsSpinner = styledSpinner(activity, th, new String[]{
                "자동(폰 / 폴더블 / 태블릿)", "3열", "4열", "5열", "6열"});
        int savedCols = prefs.getGridCols();
        colsSpinner.setSelection(savedCols >= 3 && savedCols <= 6 ? savedCols - 2 : 0);
        gridCard.addView(colsSpinner);

        final List<IconPackHelper.IconPackInfo> installedPacks = IconPackHelper.scanInstalledIconPacks(activity);
        final List<String> packPkgs = new ArrayList<>();
        final List<String> packLabels = new ArrayList<>();
        packPkgs.add("");
        packLabels.add("시스템 기본(런처 아이콘 우선)");
        String curPack = prefs.getAppIconPack();
        int curPackIdx = 0;
        for (IconPackHelper.IconPackInfo info : installedPacks) {
            packPkgs.add(info.packageName);
            packLabels.add(info.label);
            if (info.packageName.equals(curPack)) curPackIdx = packPkgs.size() - 1;
        }
        gridCard.addView(fieldLabel(activity, th, "서드파티 아이콘팩("
                + (installedPacks.isEmpty() ? "설치된 팩 없음" : installedPacks.size() + "개 감지됨") + ")"));
        Spinner iconPackSpinner = styledSpinner(activity, th, packLabels.toArray(new String[0]));
        iconPackSpinner.setSelection(curPackIdx);
        gridCard.addView(iconPackSpinner);
        TextView packTip = subText(activity, th, "ADW / Nova / Lawnchair / SmartLauncher / OnePlus 등 표준 .apk 아이콘팩을 지원합니다.");
        packTip.setPadding(0, th.dp(activity, 5), 0, 0);
        gridCard.addView(packTip);
        pLook.addView(gridCard);

        // Card 3: Background & Blur
        LinearLayout glassCard = cardGroup(activity, th, "리퀴드 글라스와 배경 흐림");
        Switch glassSw = styledSwitch(activity, th, "리퀴드 글라스 하이라이트 효과", prefs.isGlassOn());
        glassCard.addView(glassSw);

        TextView frostVal = valueBadge(activity, th, prefs.getFrost() + "%");
        SeekBar frostBar = new SeekBar(activity);
        frostBar.setMax(100);
        frostBar.setProgress(prefs.getFrost());
        frostBar.setEnabled(prefs.isGlassOn());
        glassCard.addView(sliderHeader(activity, th, "카드 / 상단바 블러 강도", frostVal));
        glassCard.addView(frostBar);

        TextView bgAlphaVal = valueBadge(activity, th, prefs.getBgAlpha() + "%");
        SeekBar bgAlphaBar = new SeekBar(activity);
        bgAlphaBar.setMax(100);
        bgAlphaBar.setProgress(prefs.getBgAlpha());
        glassCard.addView(sliderHeader(activity, th, "배경 불투명도(100% 미만이면 배경 비침)", bgAlphaVal));
        glassCard.addView(bgAlphaBar);

        // Local offline StackBlur wallpaper (shared across 壁纸透视 & 纯透壁纸; 100% opaque, zero glitches)
        final boolean hasCustomWall = WallpaperBlurHelper.exists(activity);
        final boolean[] customWallDraft = { prefs.isCustomWallpaperEnabled() && hasCustomWall };

        TextView customWallStatus = subText(activity, th, customWallDraft[0]
                ? "로컬 배경: 사용 중(배경 비침 / 순수 배경 공용, 잔상·검은 배경 없음)"
                : (hasCustomWall
                    ? "로컬 배경: 캐시됨(배경 비침 / 순수 배경 전환 시 자동 재사용)"
                    : "로컬 배경: 미선택(한 번 선택하면 모든 프리셋 공용, 잔상·검은 배경 제거)"));
        customWallStatus.setPadding(0, th.dp(activity, 8), 0, th.dp(activity, 6));
        glassCard.addView(customWallStatus);

        LinearLayout wallBtnRow = new LinearLayout(activity);
        wallBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView pickWallBtn = ghostButton(activity, th,
                hasCustomWall ? "로컬 배경 이미지 변경" : "로컬 배경 이미지 선택(추천)", th.colorAccent);
        pickWallBtn.setOnClickListener(v -> {
            dialog.dismiss();
            host.requestPickCustomWallpaper();
        });
        LinearLayout.LayoutParams pwLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f);
        if (hasCustomWall) pwLp.rightMargin = th.dp(activity, 8);
        wallBtnRow.addView(pickWallBtn, pwLp);

        if (hasCustomWall) {
            TextView clearWallBtn = ghostButton(activity, th, "배경 지우기", th.colorDanger);
            clearWallBtn.setOnClickListener(v -> {
                dialog.dismiss();
                host.clearCustomWallpaper();
            });
            wallBtnRow.addView(clearWallBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        }
        glassCard.addView(wallBtnRow);

        Switch wallpaperSw = styledSwitch(activity, th, "시스템 실시간 배경 투명(일부 ROM은 흐림 미지원)", prefs.isWallpaperBg());
        glassCard.addView(wallpaperSw);

        TextView blurVal = valueBadge(activity, th, prefs.getBlurRadius() + "px");
        SeekBar blurBar = new SeekBar(activity);
        blurBar.setMax(120);
        blurBar.setProgress(prefs.getBlurRadius());
        blurBar.setEnabled(customWallDraft[0] || (prefs.isWallpaperBg() && Build.VERSION.SDK_INT >= 31));
        glassCard.addView(sliderHeader(activity, th,
                customWallDraft[0]
                        ? "배경 흐림 반경(로컬 오프라인 가우시안 흐림)"
                        : (Build.VERSION.SDK_INT >= 31 ? "배경 흐림 반경(시스템 실시간 · ROM 지원 여부에 따름)" : "배경 흐림 반경(로컬 배경 선택 후 사용 가능)"),
                blurVal));
        glassCard.addView(blurBar);
        pLook.addView(glassCard);

        // Card 4: Display & Side Rail
        LinearLayout railCard = cardGroup(activity, th, "표시와 오른쪽 분류 바");
        railCard.addView(fieldLabel(activity, th, "분류 바 표시 스타일"));
        Spinner tabDisplaySpinner = styledSpinner(activity, th, new String[]{
                "텍스트만(기본)", "아이콘 + 텍스트", "아이콘만(미니멀)"});
        tabDisplaySpinner.setSelection(prefs.getTabDisplayMode());
        railCard.addView(tabDisplaySpinner);

        Switch hideNamesSw = styledSwitch(activity, th, "앱 이름 숨기기(아이콘만 표시)", prefs.isHideNames());
        Switch hideTabCountsSw = styledSwitch(activity, th, "분류 바 앱 개수 숨기기", prefs.isHideTabCounts());
        Switch hideEmptySw = styledSwitch(activity, th, "빈 분류 숨기기(세분화 분류와 함께 쓰면 깔끔)", prefs.isHideEmptyCats());
        railCard.addView(hideNamesSw);
        railCard.addView(hideTabCountsSw);
        railCard.addView(hideEmptySw);

        TextView resetVisualBtn = ghostButton(activity, th, "기본 디자인으로 복원(심리스 그리드)", th.colorAccent);
        LinearLayout.LayoutParams rvbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rvbLp.topMargin = th.dp(activity, 8);
        railCard.addView(resetVisualBtn, rvbLp);
        pLook.addView(railCard);

        // Wire Appearance Presets
        Runnable refreshPresetState = () -> {
            boolean g = glassSw.isChecked();
            int f = frostBar.getProgress();
            int ba = bgAlphaBar.getProgress();
            boolean w = wallpaperSw.isChecked();
            int b = blurBar.getProgress();
            boolean hn = hideNamesSw.isChecked();
            boolean htc = hideTabCountsSw.isChecked();
            int tdm = tabDisplaySpinner.getSelectedItemPosition();
            int acs = appCardStyleSpinner.getSelectedItemPosition();
            int aca = appCardAlphaBar.getProgress();
            boolean he = hideEmptySw.isChecked();
            int colPos = colsSpinner.getSelectedItemPosition();

            boolean isBest = !customWallDraft[0]
                    && g == PrefsStore.DEFAULT_GLASS_ON
                    && f == PrefsStore.DEFAULT_GLASS_FROST
                    && ba == PrefsStore.DEFAULT_BG_ALPHA
                    && w == PrefsStore.DEFAULT_WALLPAPER_BG
                    && b == PrefsStore.DEFAULT_BLUR_RADIUS
                    && hn == PrefsStore.DEFAULT_HIDE_NAMES
                    && htc == PrefsStore.DEFAULT_HIDE_TAB_COUNTS
                    && tdm == PrefsStore.DEFAULT_TAB_DISPLAY_MODE
                    && acs == PrefsStore.DEFAULT_APP_CARD_STYLE
                    && aca == PrefsStore.DEFAULT_APP_CARD_ALPHA
                    && he == PrefsStore.DEFAULT_HIDE_EMPTY_CATS
                    && colPos == 0;
            boolean isWall = g && f == 54 && ba == 58 && (customWallDraft[0] || w) && b == 48 && acs == 0 && aca == 28 && !hn && !htc && he && colPos == 0;
            boolean isPure = !g && ba == 0 && (customWallDraft[0] || w) && b == 0 && acs == 0 && aca == 0 && !hn && !htc && he && colPos == 0;
            boolean isFlat = !customWallDraft[0] && !g && ba == 100 && !w && acs == 0 && aca == 100 && !hn && !htc && he && colPos == 0;

            stylePresetChip(activity, th, pBest, isBest);
            stylePresetChip(activity, th, pWall, isWall);
            stylePresetChip(activity, th, pPure, isPure);
            stylePresetChip(activity, th, pFlat, isFlat);
            if (isBest) {
                presetStatus.setText("현재 프리셋: 심리스 그리드 · 기본 추천");
            } else if (isWall) {
                presetStatus.setText(customWallDraft[0]
                        ? "현재 프리셋: 배경 비침(로컬 오프라인 흐림 · 잔상/검은 배경 없음)"
                        : "현재 프리셋: 배경 비침(시스템 배경 · 로컬 배경 선택이 더 안정적)");
            } else if (isPure) {
                presetStatus.setText(customWallDraft[0]
                        ? "현재 프리셋: 순수 배경(로컬 원본 · 잔상/마스크 없음)"
                        : "현재 프리셋: 순수 배경(시스템 배경 · 로컬 배경 선택 시 잔상 제거)");
            } else if (isFlat) {
                presetStatus.setText("현재 프리셋: 미니멀(불투명 타일)");
            } else if (customWallDraft[0]) {
                presetStatus.setText("현재 프리셋: 사용자 지정(로컬 공용 배경)");
            } else {
                presetStatus.setText("현재 프리셋: 사용자 지정");
            }
            customWallStatus.setText(customWallDraft[0]
                    ? "로컬 배경: 사용 중(배경 비침 / 순수 배경 공용, 잔상·검은 배경 없음)"
                    : (hasCustomWall
                        ? "로컬 배경: 캐시됨(배경 비침 / 순수 배경 전환 시 자동 재사용)"
                        : "로컬 배경: 미선택(한 번 선택하면 모든 프리셋 공용, 잔상·검은 배경 제거)"));
        };

        Runnable applyBestPreset = () -> {
            customWallDraft[0] = false;
            themeSpinner.setSelection(PrefsStore.DEFAULT_THEME_MODE);
            glassSw.setChecked(PrefsStore.DEFAULT_GLASS_ON);
            frostBar.setProgress(PrefsStore.DEFAULT_GLASS_FROST);
            appCardStyleSpinner.setSelection(PrefsStore.DEFAULT_APP_CARD_STYLE);
            appCardAlphaBar.setProgress(PrefsStore.DEFAULT_APP_CARD_ALPHA);
            bgAlphaBar.setProgress(PrefsStore.DEFAULT_BG_ALPHA);
            wallpaperSw.setChecked(PrefsStore.DEFAULT_WALLPAPER_BG);
            blurBar.setProgress(PrefsStore.DEFAULT_BLUR_RADIUS);
            hideNamesSw.setChecked(PrefsStore.DEFAULT_HIDE_NAMES);
            hideTabCountsSw.setChecked(PrefsStore.DEFAULT_HIDE_TAB_COUNTS);
            tabDisplaySpinner.setSelection(PrefsStore.DEFAULT_TAB_DISPLAY_MODE);
            hideEmptySw.setChecked(PrefsStore.DEFAULT_HIDE_EMPTY_CATS);
            colsSpinner.setSelection(0);
            blurBar.setEnabled(wallpaperSw.isChecked() && Build.VERSION.SDK_INT >= 31);
            refreshPresetState.run();
        };
        pBest.setOnClickListener(v -> applyBestPreset.run());
        pWall.setOnClickListener(v -> {
            customWallDraft[0] = hasCustomWall;
            glassSw.setChecked(true);
            frostBar.setProgress(54);
            appCardStyleSpinner.setSelection(0);
            appCardAlphaBar.setProgress(28);
            bgAlphaBar.setProgress(58);
            wallpaperSw.setChecked(true);
            blurBar.setProgress(48);
            hideNamesSw.setChecked(false);
            hideTabCountsSw.setChecked(false);
            hideEmptySw.setChecked(true);
            colsSpinner.setSelection(0);
            blurBar.setEnabled(hasCustomWall || Build.VERSION.SDK_INT >= 31);
            refreshPresetState.run();
        });
        pPure.setOnClickListener(v -> {
            customWallDraft[0] = hasCustomWall;
            glassSw.setChecked(false);
            frostBar.setProgress(PrefsStore.DEFAULT_GLASS_FROST);
            appCardStyleSpinner.setSelection(0);
            appCardAlphaBar.setProgress(0);
            bgAlphaBar.setProgress(0);
            wallpaperSw.setChecked(true);
            blurBar.setProgress(0);
            hideNamesSw.setChecked(false);
            hideTabCountsSw.setChecked(false);
            hideEmptySw.setChecked(true);
            colsSpinner.setSelection(0);
            blurBar.setEnabled(hasCustomWall || Build.VERSION.SDK_INT >= 31);
            refreshPresetState.run();
        });
        pFlat.setOnClickListener(v -> {
            customWallDraft[0] = false;
            glassSw.setChecked(false);
            frostBar.setProgress(PrefsStore.DEFAULT_GLASS_FROST);
            appCardStyleSpinner.setSelection(0);
            appCardAlphaBar.setProgress(100);
            bgAlphaBar.setProgress(100);
            wallpaperSw.setChecked(false);
            blurBar.setProgress(0);
            hideNamesSw.setChecked(false);
            hideTabCountsSw.setChecked(false);
            hideEmptySw.setChecked(true);
            colsSpinner.setSelection(0);
            blurBar.setEnabled(false);
            refreshPresetState.run();
        });
        resetVisualBtn.setOnClickListener(v -> {
            applyBestPreset.run();
            toast(activity, "「심리스 그리드」 기본 디자인으로 복원했습니다. 저장을 눌러 적용하세요");
        });

        glassSw.setOnCheckedChangeListener((b, c) -> { frostBar.setEnabled(c); refreshPresetState.run(); });
        wallpaperSw.setOnCheckedChangeListener((b, c) -> {
            blurBar.setEnabled(customWallDraft[0] || (c && Build.VERSION.SDK_INT >= 31));
            refreshPresetState.run();
        });
        hideNamesSw.setOnCheckedChangeListener((b, c) -> refreshPresetState.run());
        hideTabCountsSw.setOnCheckedChangeListener((b, c) -> refreshPresetState.run());
        hideEmptySw.setOnCheckedChangeListener((b, c) -> refreshPresetState.run());
        bindSimpleSeek(frostBar, frostVal, "%", refreshPresetState);
        bindSimpleSeek(appCardAlphaBar, appCardAlphaVal, "%", refreshPresetState);
        bindSimpleSeek(bgAlphaBar, bgAlphaVal, "%", refreshPresetState);
        bindSimpleSeek(blurBar, blurVal, "px", refreshPresetState);
        AdapterView.OnItemSelectedListener spinRefresh = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { refreshPresetState.run(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        };
        colsSpinner.setOnItemSelectedListener(spinRefresh);
        tabDisplaySpinner.setOnItemSelectedListener(spinRefresh);
        appCardStyleSpinner.setOnItemSelectedListener(spinRefresh);
        refreshPresetState.run();

        // ============================================================
        // TAB 1: 规则 (Offline Rule Ecosystem & Management)
        // ============================================================
        LinearLayout pRules = tabPages[1];
        RuleEngine eng = repo.getRuleEngine();
        boolean usingRemote = repo.isUsingRemoteRules();
        String ruleStatus = eng.getCategoryCount() + "개 분류 · " + eng.getExceptionCount() + "개 예외 · " + eng.getTokenCount() + "개 키워드";
        if (usingRemote) {
            long ts = prefs.getRemoteRulesSyncMs();
            String dateStr = ts > 0 ? new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(new Date(ts)) : "동기화됨";
            ruleStatus += "\n출처: 클라우드 사전(" + dateStr + ")";
        } else {
            ruleStatus += "\n출처: 앱 내장 사전(키 없이 오프라인 즉시 분류)";
        }

        LinearLayout ecoCard = cardGroup(activity, th, "오프라인 규칙 엔진(듀얼 엔진)");
        TextView ruleStatsTxt = subText(activity, th, ruleStatus);
        ruleStatsTxt.setPadding(0, 0, 0, th.dp(activity, 8));
        ecoCard.addView(ruleStatsTxt);
        addActionRow(activity, th, ecoCard, "온라인 규칙 사전 동기화", "수동으로 최신 규칙 받기 · 백그라운드 트래픽 없음", () -> {
            dialog.dismiss();
            RuleEcoHelper.showRuleSyncDialog(activity, host);
        }, true);
        addActionRow(activity, th, ecoCard, "내 분류 규칙 제보", "직접 수정한 앱을 골라 커뮤니티에 제출", () -> {
            dialog.dismiss();
            RuleEcoHelper.showContributeRulesDialog(activity, host);
        }, false);
        pRules.addView(ecoCard);

        LinearLayout manageCard = cardGroup(activity, th, "로컬 관리와 데이터");
        addActionRow(activity, th, manageCard, "분류 관리", "분류 추가·이름 변경·병합·정렬·아이콘 변경", () -> {
            dialog.dismiss();
            dialogs.showCategoryManager();
        }, true);
        addActionRow(activity, th, manageCard, "사용자 지정 로컬 키워드 규칙", "내장·클라우드 사전보다 우선 적용", () -> {
            dialog.dismiss();
            dialogs.showCustomRulesDialog();
        }, true);
        addActionRow(activity, th, manageCard, "설정 백업 및 복원(JSON)", "분류·디자인 설정 내보내기/가져오기(Key 제외)", () -> {
            dialog.dismiss();
            dialogs.showBackupDialog();
        }, false);
        pRules.addView(manageCard);

        LinearLayout helpCard = cardGroup(activity, th, "사용 안내와 버전");
        addActionRow(activity, th, helpCard, "사용 안내", "앱 내 4단계 안내 / 온라인 문서", () -> {
            dialog.dismiss();
            dialogs.showGuideChooser();
        }, true);
        addActionRow(activity, th, helpCard, "업데이트 확인", "GitHub Releases 최신 서명 버전 확인", () -> {
            dialog.dismiss();
            dialogs.checkForUpdates();
        }, false);
        pRules.addView(helpCard);

        // ============================================================
        // TAB 2: 把手 (Edge Handle & Permissions)
        // ============================================================
        LinearLayout pEdge = tabPages[2];

        LinearLayout permCard = cardGroup(activity, th, "시스템 권한과 백그라운드 종료 방지");
        boolean hasUsage = UsageHelper.hasUsagePermission(activity);
        addActionRow(activity, th, permCard,
                hasUsage ? "✓ 「사용 정보 접근」 허용됨" : "「사용 정보 접근」 허용",
                "「자주 쓰는 앱 / 최근」 스마트 정렬 정확도 향상",
                () -> UsageHelper.openUsageSettings(activity), true);
        addActionRow(activity, th, permCard,
                "백그라운드 종료 방지(백그라운드 실행 허용)",
                "시스템 배터리 설정에서 「제한 없음」으로 설정해 엣지 핸들이 정리되지 않게 하세요",
                () -> {
                    toast(activity, "「배터리 관리 / 자동 시작」에서 백그라운드 실행을 허용해 주세요");
                    try {
                        activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + activity.getPackageName())));
                    } catch (Throwable ignored) {}
                }, false);
        pEdge.addView(permCard);

        LinearLayout edgeCard = cardGroup(activity, th, "화면 가장자리 핸들");
        Switch edgeSw = styledSwitch(activity, th, "화면 가장자리 스와이프 핸들 사용",
                prefs.isEdgeEnabled() && Settings.canDrawOverlays(activity));
        edgeCard.addView(edgeSw);

        FrameLayout edgePreviewBox = new FrameLayout(activity);
        GradientDrawable prevBg = new GradientDrawable();
        prevBg.setColor(th.night ? Color.parseColor("#0D121B") : Color.parseColor("#E9EFF7"));
        prevBg.setStroke(Math.max(1, th.dp(activity, 0.8f)), th.night ? 0x33FFFFFF : 0x1A0F172A);
        prevBg.setCornerRadius(th.dp(activity, 12f));
        edgePreviewBox.setBackground(prevBg);
        LinearLayout.LayoutParams epLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, th.dp(activity, 88));
        epLp.topMargin = th.dp(activity, 8);
        epLp.bottomMargin = th.dp(activity, 8);
        edgeCard.addView(edgePreviewBox, epLp);

        TextView edgePreviewTxt = new TextView(activity);
        edgePreviewTxt.setTextSize(12);
        edgePreviewTxt.setTextColor(th.colorSub);
        edgePreviewTxt.setGravity(Gravity.CENTER);
        edgePreviewBox.addView(edgePreviewTxt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View edgePreviewPill = new View(activity);
        edgePreviewBox.addView(edgePreviewPill, new FrameLayout.LayoutParams(th.dp(activity, 5), th.dp(activity, 40)));

        edgeCard.addView(fieldLabel(activity, th, "붙일 가장자리"));
        Spinner sideSpinner = styledSpinner(activity, th, new String[]{
                "오른쪽 가장자리(오른손 추천)", "왼쪽 가장자리(왼손 파지)"});
        sideSpinner.setSelection(prefs.getEdgeSide() == 1 ? 1 : 0);
        edgeCard.addView(sideSpinner);

        edgeCard.addView(fieldLabel(activity, th, "핸들 색상"));
        Spinner colorSpinner = styledSpinner(activity, th, EdgeSidebarService.COLOR_LABELS);
        colorSpinner.setSelection(prefs.getEdgeColorIdx());
        edgeCard.addView(colorSpinner);

        TextView yVal = valueBadge(activity, th, prefs.getEdgeYPct() + "%");
        SeekBar yBar = new SeekBar(activity);
        yBar.setMax(70);
        yBar.setProgress(Math.max(0, prefs.getEdgeYPct() - 15));
        edgeCard.addView(sliderHeader(activity, th, "세로 위치(한 손 추천 60~68%)", yVal));
        edgeCard.addView(yBar);

        TextView alphaVal = valueBadge(activity, th, prefs.getEdgeAlphaPct() + "%");
        SeekBar alphaBar = new SeekBar(activity);
        alphaBar.setMax(100);
        alphaBar.setProgress(prefs.getEdgeAlphaPct());
        edgeCard.addView(sliderHeader(activity, th, "투명도(0%면 터치 영역만 보이지 않음)", alphaVal));
        edgeCard.addView(alphaBar);

        TextView hVal = valueBadge(activity, th, prefs.getEdgeHeightDp() + "dp");
        SeekBar hBar = new SeekBar(activity);
        hBar.setMax(164);
        hBar.setProgress(Math.max(0, prefs.getEdgeHeightDp() - 36));
        edgeCard.addView(sliderHeader(activity, th, "핸들 길이", hVal));
        edgeCard.addView(hBar);

        TextView wVal = valueBadge(activity, th, prefs.getEdgeWidthDp() + "dp");
        SeekBar wBar = new SeekBar(activity);
        wBar.setMax(18);
        wBar.setProgress(Math.max(0, prefs.getEdgeWidthDp() - 2));
        edgeCard.addView(sliderHeader(activity, th, "핸들 굵기(터치 영역 최소 16dp 보장)", wVal));
        edgeCard.addView(wBar);

        TextView resetEdgeBtn = ghostButton(activity, th, "한 손 편한 기본값 복원(오른쪽 · 64% · 88×5dp)", th.colorAccent);
        LinearLayout.LayoutParams rebLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rebLp.topMargin = th.dp(activity, 8);
        edgeCard.addView(resetEdgeBtn, rebLp);
        pEdge.addView(edgeCard);

        Runnable refreshEdgePreview = () -> {
            boolean isLeft = sideSpinner.getSelectedItemPosition() == 1;
            int yPct = yBar.getProgress() + 15;
            int aPct = alphaBar.getProgress();
            int hDp = hBar.getProgress() + 36;
            int wDp = wBar.getProgress() + 2;
            int cIdx = colorSpinner.getSelectedItemPosition();

            yVal.setText(yPct + "%");
            alphaVal.setText(aPct + "%");
            hVal.setText(hDp + "dp");
            wVal.setText(wDp + "dp");

            int scaledH = th.dp(activity, Math.max(16f, hDp * 0.42f));
            int visW = th.dp(activity, wDp);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(visW, scaledH);
            lp.gravity = (isLeft ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
            int maxShift = th.dp(activity, 22f);
            lp.topMargin = Math.round(((yPct - 50) / 35f) * maxShift);
            edgePreviewPill.setLayoutParams(lp);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(EdgeSidebarService.resolveColor(cIdx, aPct));
            float r = Math.min(visW, th.dp(activity, 8f));
            bg.setCornerRadii(isLeft
                    ? new float[]{0, 0, r, r, r, r, 0, 0}
                    : new float[]{r, r, 0, 0, 0, 0, r, r});
            edgePreviewPill.setBackground(bg);
            edgePreviewTxt.setText("실시간 미리보기: " + (isLeft ? "왼쪽" : "오른쪽") + " " + yPct + "% · 투명도 " + aPct + "%\n"
                    + "길이 " + hDp + "dp · 너비 " + wDp + "dp" + (aPct == 0 ? "(보이지 않는 터치 영역)" : ""));
        };

        AdapterView.OnItemSelectedListener edgeSpinListener = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { refreshEdgePreview.run(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        };
        sideSpinner.setOnItemSelectedListener(edgeSpinListener);
        colorSpinner.setOnItemSelectedListener(edgeSpinListener);
        SeekBar.OnSeekBarChangeListener edgeSeek = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) { refreshEdgePreview.run(); }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        };
        yBar.setOnSeekBarChangeListener(edgeSeek);
        alphaBar.setOnSeekBarChangeListener(edgeSeek);
        hBar.setOnSeekBarChangeListener(edgeSeek);
        wBar.setOnSeekBarChangeListener(edgeSeek);
        resetEdgeBtn.setOnClickListener(v -> {
            sideSpinner.setSelection(PrefsStore.DEFAULT_EDGE_SIDE);
            colorSpinner.setSelection(PrefsStore.DEFAULT_EDGE_COLOR);
            yBar.setProgress(PrefsStore.DEFAULT_EDGE_Y_PCT - 15);
            alphaBar.setProgress(PrefsStore.DEFAULT_EDGE_ALPHA_PCT);
            hBar.setProgress(PrefsStore.DEFAULT_EDGE_HEIGHT_DP - 36);
            wBar.setProgress(PrefsStore.DEFAULT_EDGE_WIDTH_DP - 2);
            refreshEdgePreview.run();
            toast(activity, "한 손 편한 기본 위치와 모양으로 복원했습니다. 저장을 눌러 적용하세요");
        });
        refreshEdgePreview.run();

        // ============================================================
        // TAB 3: AI (Optional LLM Classification Engine)
        // ============================================================
        LinearLayout pAi = tabPages[3];

        LinearLayout aiCard = cardGroup(activity, th, "대형 언어 모델 인터페이스 설정(선택 · Key 없이도 정상 사용)");
        aiCard.addView(fieldLabel(activity, th, "서비스 제공자 프리셋"));
        Spinner provSpinner = styledSpinner(activity, th, AiClient.PROVIDER_NAMES);
        provSpinner.setSelection(prefs.getAiProvider());
        aiCard.addView(provSpinner);

        aiCard.addView(fieldLabel(activity, th, "인터페이스 주소(Base URL)"));
        EditText baseEt = styledField(activity, th, "https://…/v1", prefs.getAiBase(), false);
        aiCard.addView(baseEt);

        aiCard.addView(fieldLabel(activity, th, "모델 이름"));
        EditText modelEt = styledField(activity, th, "model name", prefs.getAiModel(), false);
        aiCard.addView(modelEt);

        aiCard.addView(fieldLabel(activity, th, "API Key(Keystore 하드웨어 암호화, 로컬 Ollama는 비워도 됨)"));
        EditText keyEt = styledField(activity, th, "sk-… 또는 비워 두기", prefs.getApiKey(), true);
        aiCard.addView(keyEt);

        LinearLayout aiBtnRow = new LinearLayout(activity);
        aiBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams abrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        abrLp.topMargin = th.dp(activity, 10);
        aiCard.addView(aiBtnRow, abrLp);

        TextView freeKeyBtn = ghostButton(activity, th, "1분 무료 Key 발급", th.colorAccent);
        freeKeyBtn.setOnClickListener(v -> dialogs.showFreeKeyProvidersDialog());
        LinearLayout.LayoutParams fkbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fkbLp.rightMargin = th.dp(activity, 8);
        aiBtnRow.addView(freeKeyBtn, fkbLp);

        TextView testBtn = ghostButton(activity, th, "연결 테스트", th.colorText);
        aiBtnRow.addView(testBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        testBtn.setOnClickListener(v -> runDiagTest(activity, host, dialogs, testBtn, baseEt, modelEt, keyEt));
        pAi.addView(aiCard);

        LinearLayout behaviorCard = cardGroup(activity, th, "분류 전략과 사용자 요청");
        Switch jsonModeSw = styledSwitch(activity, th, "JSON Mode 사용(미지원 시 자동 해제)", prefs.isAiJsonMode());
        Switch incSw = styledSwitch(activity, th, "기본 증분 분류(새 앱 또는 「기타」만 처리)", prefs.isAiIncremental());
        behaviorCard.addView(jsonModeSw);
        behaviorCard.addView(incSw);

        behaviorCard.addView(fieldLabel(activity, th, "사용자 지정 분류 요청(선택)"));
        EditText instEt = styledField(activity, th,
                "예: 연구/실험 앱은 따로 분류; Google 앱은 모두 Google 앱으로",
                prefs.getAiInstruction(), false);
        instEt.setSingleLine(false);
        instEt.setMinLines(2);
        instEt.setGravity(Gravity.TOP | Gravity.START);
        behaviorCard.addView(instEt);
        pAi.addView(behaviorCard);

        LinearLayout privacyCard = cardGroup(activity, th, "개인정보 경계 안내");
        TextView note = subText(activity, th,
                "• 「AI 분류」를 직접 눌렀을 때만 분류 대상 앱 이름과 패키지명을 사용자가 선택한 인터페이스로 전송합니다.\n"
                        + "• API Key는 Android Keystore(AES-256-GCM)로 암호화 저장되며 클라우드 백업과 내보내기 JSON에 포함되지 않습니다.\n"
                        + "• 원격 인터페이스는 HTTPS를 강제하며 localhost / 127.0.0.1만 HTTP를 허용합니다.");
        privacyCard.addView(note);
        pAi.addView(privacyCard);

        final boolean[] firstSelect = {true};
        provSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (firstSelect[0]) {
                    firstSelect[0] = false;
                    return;
                }
                if (pos < AiClient.PROVIDER_NAMES.length - 1) {
                    baseEt.setText(AiClient.PROVIDER_BASES[pos]);
                    modelEt.setText(AiClient.PROVIDER_MODELS[pos]);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        // ============================================================
        // Sticky Bottom Action Bar (always reachable!)
        // ============================================================
        View divider = new View(activity);
        divider.setBackgroundColor(th.night ? 0x1FFFFFFF : 0x140F172A);
        sheet.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(th.dp(activity, 16), th.dp(activity, 10), th.dp(activity, 16), th.dp(activity, 14));
        footer.setBackgroundColor(th.night ? Color.parseColor("#111827") : Color.parseColor("#F4F6FA"));

        TextView cancelBtn = ghostButton(activity, th, "취소", th.colorSub);
        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(0, th.dp(activity, 44), 1f);
        cbLp.rightMargin = th.dp(activity, 10);
        footer.addView(cancelBtn, cbLp);

        TextView saveBtn = new TextView(activity);
        saveBtn.setText("설정 저장");
        saveBtn.setTextSize(14.5f);
        saveBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        saveBtn.setTextColor(Color.WHITE);
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setBackground(th.accentGradientPillDrawable(activity, 12f, true));
        saveBtn.setOnClickListener(v -> {
            int colPos = colsSpinner.getSelectedItemPosition();
            int cols = colPos == 0 ? 0 : colPos + 2;
            prefs.saveAppearance(
                    glassSw.isChecked(),
                    frostBar.getProgress(),
                    bgAlphaBar.getProgress(),
                    wallpaperSw.isChecked(),
                    blurBar.getProgress(),
                    hideNamesSw.isChecked(),
                    hideTabCountsSw.isChecked(),
                    tabDisplaySpinner.getSelectedItemPosition(),
                    themeSpinner.getSelectedItemPosition(),
                    cols,
                    hideEmptySw.isChecked());
            prefs.setCustomWallpaperEnabled(customWallDraft[0]);

            int packSel = iconPackSpinner.getSelectedItemPosition();
            String newPack = (packSel >= 0 && packSel < packPkgs.size()) ? packPkgs.get(packSel) : "";
            boolean packChanged = !newPack.equals(prefs.getAppIconPack());
            prefs.setAppCardAndPack(
                    appCardStyleSpinner.getSelectedItemPosition(),
                    appCardAlphaBar.getProgress(),
                    newPack);
            if (packChanged) host.clearIconCache();

            prefs.saveAiConfig(
                    provSpinner.getSelectedItemPosition(),
                    baseEt.getText().toString(),
                    modelEt.getText().toString(),
                    keyEt.getText().toString(),
                    instEt.getText().toString(),
                    jsonModeSw.isChecked(),
                    incSw.isChecked());

            boolean wantEdge = edgeSw.isChecked();
            prefs.setEdgeConfig(
                    wantEdge,
                    sideSpinner.getSelectedItemPosition(),
                    yBar.getProgress() + 15,
                    alphaBar.getProgress(),
                    hBar.getProgress() + 36,
                    wBar.getProgress() + 2,
                    colorSpinner.getSelectedItemPosition());
            if (wantEdge && !Settings.canDrawOverlays(activity)) {
                toast(activity, "엣지 핸들을 켜려면 화면 위에 표시 권한을 먼저 허용하세요");
                try {
                    activity.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + activity.getPackageName())));
                } catch (Throwable ignored) {}
            } else {
                host.toggleEdgeService(wantEdge);
            }
            dialog.dismiss();
            toast(activity, "설정을 저장했습니다");
            host.onAppearanceChanged();
        });
        footer.addView(saveBtn, new LinearLayout.LayoutParams(0, th.dp(activity, 44), 1.6f));
        sheet.addView(footer);

        dialog.setContentView(sheet);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int sheetWidth = Math.min(dm.widthPixels, th.dp(activity, 560));
            int sheetHeight = Math.round(dm.heightPixels * 0.88f);
            w.setLayout(sheetWidth, sheetHeight);
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = th.night ? 0.62f : 0.36f;
            w.setAttributes(wlp);
        }
        dialog.show();
    }

    /**
     * Sleek grouped card-based bottom sheet replacing the plain AlertDialog.setItems More menu.
     */
    static void showMoreMenuSheet(Activity activity, DialogsController.Host host, DialogsController dialogs) {
        final ThemeUtils th = host.getThemeUtils();
        final PrefsStore prefs = host.getPrefs();
        final RuleEngine eng = host.getRepo().getRuleEngine();
        final String ver = getVersionName(activity);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(th.night ? Color.parseColor("#111827") : Color.parseColor("#F4F6FA"));
        float topR = th.dp(activity, 22f);
        sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0, 0, 0, 0});
        sheetBg.setStroke(Math.max(1, th.dp(activity, 0.7f)),
                th.night ? Color.argb(46, 255, 255, 255) : Color.argb(18, 15, 23, 42));
        sheet.setBackground(sheetBg);

        View grab = new View(activity);
        GradientDrawable grabBg = new GradientDrawable();
        grabBg.setColor(th.night ? 0x44FFFFFF : 0x260F172A);
        grabBg.setCornerRadius(th.dp(activity, 99f));
        grab.setBackground(grabBg);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(th.dp(activity, 36), th.dp(activity, 4));
        gLp.gravity = Gravity.CENTER_HORIZONTAL;
        gLp.topMargin = th.dp(activity, 10);
        gLp.bottomMargin = th.dp(activity, 6);
        sheet.addView(grab, gLp);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(th.dp(activity, 18), th.dp(activity, 4), th.dp(activity, 14), th.dp(activity, 10));
        TextView title = new TextView(activity);
        title.setText("더보기 도구");
        title.setTextSize(19);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(th.colorText);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView closeBtn = new TextView(activity);
        closeBtn.setText("✕");
        closeBtn.setTextSize(15);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setTextColor(th.colorSub);
        closeBtn.setBackground(th.borderlessRipple(99f, activity));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        header.addView(closeBtn, new LinearLayout.LayoutParams(th.dp(activity, 34), th.dp(activity, 34)));
        sheet.addView(header);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(th.dp(activity, 14), 0, th.dp(activity, 14), th.dp(activity, 18));
        scroll.addView(body);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Group 1: 分类与规则生态
        LinearLayout g1 = cardGroup(activity, th, "분류와 규칙 생태계");
        addActionRow(activity, th, g1, "분류 관리", "추가·삭제 / 이름 변경 / 병합 / 정렬 / 아이콘 변경", () -> {
            dialog.dismiss();
            dialogs.showCategoryManager();
        }, true);
        addActionRow(activity, th, g1, "온라인 규칙 사전 동기화", "최신 사전 수동 받기 · 백그라운드 트래픽 없음", () -> {
            dialog.dismiss();
            RuleEcoHelper.showRuleSyncDialog(activity, host);
        }, true);
        addActionRow(activity, th, g1, "내 분류 규칙 제보", "직접 수정한 앱을 골라 커뮤니티에 제출", () -> {
            dialog.dismiss();
            RuleEcoHelper.showContributeRulesDialog(activity, host);
        }, true);
        addActionRow(activity, th, g1, "사용자 지정 로컬 키워드 규칙", "최우선 키워드 매핑", () -> {
            dialog.dismiss();
            dialogs.showCustomRulesDialog();
        }, true);
        addActionRow(activity, th, g1, "여러 앱 선택 일괄 관리", "여러 앱의 태그를 한 번에 추가/수정", () -> {
            dialog.dismiss();
            host.enterMultiSelect(null);
        }, false);
        body.addView(g1);

        // Group 2: AI 与数据
        LinearLayout g2 = cardGroup(activity, th, "AI와 데이터");
        if (prefs.hasAiSnapshot()) {
            addActionRow(activity, th, g2, "마지막 AI 분류 결과 되돌리기", "원클릭으로 직전 상태로 롤백", () -> {
                dialog.dismiss();
                int n = prefs.undoLastAiSnapshot();
                host.getRepo().reResolveAllCategories(host.getAllApps());
                host.onDataChanged(true);
                toast(activity, "앱 " + n + "개의 AI 분류를 롤백했습니다");
            }, true);
        }
        addActionRow(activity, th, g2, "전체 AI 재분류", "증분 캐시 무시하고 정밀 재분류(수동 고정 유지)", () -> {
            dialog.dismiss();
            new AlertDialog.Builder(activity, th.dialogThemeRes())
                    .setTitle("전체 AI 분류")
                    .setMessage("수동 고정되지 않은 모든 앱을 AI로 정밀 재분류합니다(한 앱이 여러 분류에 중복 가능, 알려진 앱 교정 힌트 전달, 수동 고정은 덮어쓰지 않음).")
                    .setPositiveButton("시작", (d, w) -> {
                        if (activity instanceof MainActivity) {
                            ((MainActivity) activity).startAiClassify(false);
                        }
                    })
                    .setNegativeButton("취소", null)
                    .show();
        }, true);
        addActionRow(activity, th, g2, "AI 캐시 비우기", "최신 오프라인 규칙 사전으로 복귀", () -> {
            dialog.dismiss();
            new AlertDialog.Builder(activity, th.dialogThemeRes())
                    .setTitle("AI 캐시 비우기")
                    .setMessage("모든 AI 분류 캐시를 지우고 최신 오프라인 규칙으로 되돌립니다(수동 고정 분류는 유지).")
                    .setPositiveButton("비우고 복원", (d, w) -> {
                        int n = prefs.clearAllAiCache();
                        host.getRepo().reResolveAllCategories(host.getAllApps());
                        host.onDataChanged(true);
                        toast(activity, "오프라인 규칙으로 복원(캐시 " + n + "건 정리)");
                    })
                    .setNegativeButton("취소", null)
                    .show();
        }, true);
        addActionRow(activity, th, g2, "설정 백업 및 복원(JSON)", "설정과 분류 내보내기/가져오기(API Key 제외)", () -> {
            dialog.dismiss();
            dialogs.showBackupDialog();
        }, false);
        body.addView(g2);

        // Group 3: 帮助与关于
        LinearLayout g3 = cardGroup(activity, th, "도움말과 정보");
        addActionRow(activity, th, g3, "사용 안내", "앱 내 4단계 안내 / 온라인 문서", () -> {
            dialog.dismiss();
            dialogs.showGuideChooser();
        }, true);
        addActionRow(activity, th, g3, "업데이트 확인", "GitHub Releases 최신 서명 버전 확인", () -> {
            dialog.dismiss();
            dialogs.checkForUpdates();
        }, true);
        addActionRow(activity, th, g3, "원작자 후원하기", "자발적 후원 · 광고·팝업 없음", () -> {
            dialog.dismiss();
            dialogs.showSponsorDialog();
        }, true);
        addActionRow(activity, th, g3, "정보: 스마트 앱 서랍 v" + ver, "서드파티 의존성 0 · 듀얼 엔진 초경량", () -> {
            dialog.dismiss();
            new AlertDialog.Builder(activity, th.dialogThemeRes())
                    .setTitle("스마트 앱 서랍 v" + ver)
                    .setMessage("순수 네이티브 Java 11 · 서드파티 의존성 0 · 초경량 앱 분류 보조 앱\n\n"
                            + "• 듀얼 엔진: 키 없는 오프라인 사전(" + eng.getCategoryCount() + "개 분류 / "
                            + "예외 " + eng.getExceptionCount() + "개 / 키워드 " + eng.getTokenCount() + "개) + 선택형 LLM AI 세분류\n"
                            + "• 수동 클라우드 사전 동기화(jsDelivr / GitHub Raw, 백그라운드 없음) + 원클릭 규칙 제보\n"
                            + "• 심리스 그리드 얇은 구분선 타일 + 서드파티 아이콘팩 지원\n"
                            + "• 내장 벡터 분류 아이콘 24종 + 갤러리 이미지 아이콘\n"
                            + "• 한 손 엣지 핸들 + 백그라운드 종료 방지 + 원작자 후원 입구")
                    .setNeutralButton("사용 안내", (d, w) -> dialogs.showGuideChooser())
                    .setPositiveButton("확인", null)
                    .show();
        }, false);
        body.addView(g3);

        dialog.setContentView(sheet);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int sheetWidth = Math.min(dm.widthPixels, th.dp(activity, 560));
            w.setLayout(sheetWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = th.night ? 0.62f : 0.36f;
            w.setAttributes(wlp);
        }
        dialog.show();
    }

    // ---- Isolated 4-stage AI connection test ----
    private static void runDiagTest(Activity activity, DialogsController.Host host,
                                    DialogsController dialogs, TextView testBtn,
                                    EditText baseEt, EditText modelEt, EditText keyEt) {
        final ThemeUtils th = host.getThemeUtils();
        String base = baseEt.getText().toString().trim();
        String model = modelEt.getText().toString().trim();
        String key = keyEt.getText().toString().trim();
        if (base.isEmpty() || model.isEmpty()) {
            toast(activity, "인터페이스 주소와 모델을 먼저 입력하세요");
            return;
        }
        testBtn.setEnabled(false);
        final long t0 = System.currentTimeMillis();
        final AtomicReference<String> stage = new AtomicReference<>("준비 중");
        final AtomicBoolean done = new AtomicBoolean(false);
        final Handler h = new Handler(Looper.getMainLooper());
        final AiClient testClient = new AiClient();
        final boolean vpnActive = dialogs.isVpnActive();

        final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (done.get() || !host.isAlive()) return;
                long secs = (System.currentTimeMillis() - t0) / 1000L;
                if (secs >= 38) {
                    if (done.compareAndSet(false, true)) {
                        testClient.cancelAsync();
                        testBtn.setEnabled(true);
                        testBtn.setText("연결 테스트");
                        new AlertDialog.Builder(activity, th.dialogThemeRes())
                                .setTitle("연결 테스트 시간 초과")
                                .setMessage("VPN 상태: " + (vpnActive ? "VPN 감지됨" : "VPN 미감지")
                                        + "\n멈춘 단계: " + stage.get() + " (38초 초과)\n\n"
                                        + "VPN 노드를 바꾸거나 분할 터널 규칙을 확인하고, DeepSeek / Qwen DashScope / SiliconFlow 등을 시도해 보세요.")
                                .setPositiveButton("확인", null).show();
                    }
                    return;
                }
                testBtn.setText("테스트 중 " + secs + "s…");
                h.postDelayed(this, 500);
            }
        };
        h.post(tick);

        new Thread(() -> {
            String msg;
            try {
                msg = testClient.diagnoseConnection(base, model, key, vpnActive, stage::set);
            } catch (Throwable t) {
                msg = "테스트 오류: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
            }
            final String finalMsg = msg;
            activity.runOnUiThread(() -> {
                if (!done.compareAndSet(false, true)) return;
                h.removeCallbacksAndMessages(null);
                if (!host.isAlive()) return;
                testBtn.setEnabled(true);
                testBtn.setText("연결 테스트");
                new AlertDialog.Builder(activity, th.dialogThemeRes())
                        .setTitle("연결 진단 결과")
                        .setMessage(finalMsg)
                        .setPositiveButton("확인", null)
                        .show();
            });
        }, "ai-diag-test").start();
    }

    // ---- Lightweight UI primitives (zero third-party deps) ----
    private static void switchTab(Activity a, ThemeUtils th, TextView[] btns, LinearLayout[] pages, int active) {
        for (int i = 0; i < btns.length; i++) {
            boolean sel = (i == active);
            pages[i].setVisibility(sel ? View.VISIBLE : View.GONE);
            btns[i].setTextColor(sel ? th.colorAccent : th.colorSub);
            btns[i].setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            if (sel) {
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(th.night ? Color.parseColor("#2A364B") : Color.WHITE);
                bg.setCornerRadius(th.dp(a, 10f));
                bg.setStroke(Math.max(1, th.dp(a, 0.5f)), th.night ? 0x2AFFFFFF : 0x120F172A);
                btns[i].setBackground(bg);
            } else {
                btns[i].setBackground(null);
            }
        }
    }

    private static LinearLayout cardGroup(Activity a, ThemeUtils th, String headerTitle) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        int ph = th.dp(a, 14);
        int pv = th.dp(a, 12);
        card.setPadding(ph, pv, ph, pv);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(th.night ? Color.parseColor("#1A2332") : Color.WHITE);
        bg.setCornerRadius(th.dp(a, 14f));
        bg.setStroke(Math.max(1, th.dp(a, 0.6f)), th.night ? 0x24FFFFFF : 0x140F172A);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = th.dp(a, 10);
        card.setLayoutParams(lp);

        TextView t = new TextView(a);
        t.setText(headerTitle);
        t.setTextSize(12);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setTextColor(th.colorAccent);
        t.setPadding(0, 0, 0, th.dp(a, 6));
        card.addView(t);
        return card;
    }

    private static void addActionRow(Activity a, ThemeUtils th, LinearLayout parent,
                                     String title, String subtitle, Runnable onClick, boolean dividerBelow) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(th.dp(a, 4), th.dp(a, 10), th.dp(a, 4), th.dp(a, 10));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(th.dp(a, 10f));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(th.colorRipple), null, mask));
        row.setOnClickListener(v -> onClick.run());

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(a);
        tv.setText(title);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(th.colorText);
        texts.addView(tv);

        TextView sub = new TextView(a);
        sub.setText(subtitle);
        sub.setTextSize(11.5f);
        sub.setTextColor(th.colorSub);
        sub.setPadding(0, th.dp(a, 2), 0, 0);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(a);
        arrow.setText("›");
        arrow.setTextSize(18);
        arrow.setTextColor(th.colorSub);
        arrow.setPadding(th.dp(a, 8), 0, th.dp(a, 2), 0);
        row.addView(arrow);
        parent.addView(row);

        if (dividerBelow) {
            View div = new View(a);
            div.setBackgroundColor(th.night ? 0x1AFFFFFF : 0x100F172A);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            dLp.leftMargin = th.dp(a, 4);
            dLp.rightMargin = th.dp(a, 4);
            parent.addView(div, dLp);
        }
    }

    private static TextView fieldLabel(Activity a, ThemeUtils th, String text) {
        TextView tv = new TextView(a);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setTextColor(th.colorSub);
        tv.setPadding(0, th.dp(a, 8), 0, th.dp(a, 3));
        return tv;
    }

    private static TextView subText(Activity a, ThemeUtils th, String text) {
        TextView tv = new TextView(a);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setLineSpacing(th.dp(a, 2), 1f);
        tv.setTextColor(th.colorSub);
        return tv;
    }

    private static LinearLayout sliderHeader(Activity a, ThemeUtils th, String label, TextView badge) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, th.dp(a, 8), 0, th.dp(a, 2));
        TextView l = new TextView(a);
        l.setText(label);
        l.setTextSize(12.5f);
        l.setTextColor(th.colorText);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(badge);
        return row;
    }

    private static TextView valueBadge(Activity a, ThemeUtils th, String text) {
        TextView tv = new TextView(a);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(th.colorAccent);
        tv.setPadding(th.dp(a, 7), th.dp(a, 1.5f), th.dp(a, 7), th.dp(a, 1.5f));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(th.night ? 44 : 24,
                Color.red(th.colorAccent), Color.green(th.colorAccent), Color.blue(th.colorAccent)));
        bg.setCornerRadius(th.dp(a, 99f));
        tv.setBackground(bg);
        return tv;
    }

    private static void bindSimpleSeek(SeekBar bar, TextView badge, String unit, Runnable onChange) {
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                badge.setText(p + unit);
                onChange.run();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
    }

    private static Switch styledSwitch(Activity a, ThemeUtils th, String text, boolean checked) {
        Switch sw = new Switch(a);
        sw.setText(text);
        sw.setTextSize(13.5f);
        sw.setTextColor(th.colorText);
        sw.setChecked(checked);
        sw.setPadding(0, th.dp(a, 8), 0, th.dp(a, 8));
        return sw;
    }

    private static Spinner styledSpinner(Activity a, ThemeUtils th, String[] items) {
        Spinner sp = new Spinner(a);
        ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, items);
        sp.setAdapter(ad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(th.night ? Color.parseColor("#243044") : Color.parseColor("#F1F5FA"));
        bg.setCornerRadius(th.dp(a, 10f));
        bg.setStroke(Math.max(1, th.dp(a, 0.5f)), th.night ? 0x26FFFFFF : 0x140F172A);
        sp.setBackground(bg);
        sp.setPadding(th.dp(a, 6), th.dp(a, 2), th.dp(a, 6), th.dp(a, 2));
        return sp;
    }

    private static EditText styledField(Activity a, ThemeUtils th, String hint, String value, boolean secret) {
        EditText et = new EditText(a);
        et.setHint(hint);
        et.setText(value == null ? "" : value);
        et.setSingleLine(true);
        et.setTextSize(13.5f);
        et.setTextColor(th.colorText);
        et.setHintTextColor(th.colorSub);
        int ph = th.dp(a, 12);
        int pv = th.dp(a, 10);
        et.setPadding(ph, pv, ph, pv);
        if (secret) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(th.night ? Color.parseColor("#243044") : Color.parseColor("#F1F5FA"));
        bg.setCornerRadius(th.dp(a, 10f));
        bg.setStroke(Math.max(1, th.dp(a, 0.5f)), th.night ? 0x26FFFFFF : 0x140F172A);
        et.setBackground(bg);
        return et;
    }

    private static TextView ghostButton(Activity a, ThemeUtils th, String text, int textColor) {
        TextView btn = new TextView(a);
        btn.setText(text);
        btn.setTextSize(13);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(textColor);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(th.dp(a, 10), th.dp(a, 10), th.dp(a, 10), th.dp(a, 10));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(th.night ? Color.parseColor("#243044") : Color.parseColor("#EEF2F8"));
        fill.setCornerRadius(th.dp(a, 10f));
        fill.setStroke(Math.max(1, th.dp(a, 0.5f)), th.night ? 0x24FFFFFF : 0x140F172A);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(th.dp(a, 10f));
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(th.colorRipple), fill, mask));
        return btn;
    }

    private static TextView presetChip(Activity a, ThemeUtils th, String text) {
        TextView tv = new TextView(a);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(th.dp(a, 4), th.dp(a, 8), th.dp(a, 4), th.dp(a, 8));
        return tv;
    }

    private static LinearLayout.LayoutParams chipLp(Activity a, ThemeUtils th, boolean gapRight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (gapRight) lp.rightMargin = th.dp(a, 5);
        return lp;
    }

    private static void stylePresetChip(Activity a, ThemeUtils th, TextView chip, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(th.dp(a, 10f));
        if (active) {
            bg.setColor(Color.argb(th.night ? 70 : 30,
                    Color.red(th.colorAccent), Color.green(th.colorAccent), Color.blue(th.colorAccent)));
            bg.setStroke(Math.max(1, th.dp(a, 1.2f)), th.colorAccent);
            chip.setTextColor(th.colorAccent);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        } else {
            bg.setColor(th.night ? Color.parseColor("#243044") : Color.parseColor("#EEF2F8"));
            bg.setStroke(Math.max(1, th.dp(a, 0.6f)), th.night ? 0x20FFFFFF : 0x120F172A);
            chip.setTextColor(th.colorSub);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        chip.setBackground(bg);
    }

    private static String getVersionName(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "2.5.0";
        }
    }

    private static void toast(Activity a, String msg) {
        Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }
}
