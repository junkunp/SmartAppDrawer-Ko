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
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Minimal, user-friendly settings bottom sheet.
 * Only the essentials are exposed: auto-classification, display (sort/grid/theme),
 * optional AI classification connection, and app info. Advanced internals keep
 * sensible defaults in PrefsStore and never break when not shown.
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

        final LinearLayout sheet = buildSheetShell(activity, th, dialog, "설정", "v" + ver);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(th.dp(activity, 14), th.dp(activity, 2), th.dp(activity, 14), th.dp(activity, 16));
        scroll.addView(page);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ============================================================
        // Card 1: 분류 (auto classification)
        // ============================================================
        LinearLayout classCard = cardGroup(activity, th, "분류");
        TextView classHint = subText(activity, th,
                "앱을 자동으로 분류합니다. 앱을 길게 누르면 분류를 직접 바꿀 수 있어요.");
        classHint.setPadding(0, 0, 0, th.dp(activity, 4));
        classCard.addView(classHint);

        addActionRow(activity, th, classCard, "자동 분류 다시 실행",
                "내장 규칙으로 모든 앱을 다시 분류합니다", () -> {
                    dialog.dismiss();
                    prefs.clearAllAiCache();
                    repo.resetToBuiltinRules();
                    repo.reResolveAllCategories(host.getAllApps());
                    host.onDataChanged(true);
                    toast(activity, "자동 분류를 다시 실행했습니다");
                }, true);
        addActionRow(activity, th, classCard, "분류 규칙 초기화",
                "직접 바꾼 분류와 규칙을 모두 기본값으로 되돌립니다", () -> {
                    new AlertDialog.Builder(activity, th.dialogThemeRes())
                            .setTitle("분류 규칙 초기화")
                            .setMessage("직접 바꾼 분류, 사용자 키워드 규칙, 분류 순서와 AI 분류 결과를 모두 지우고 기본 규칙으로 되돌립니다. 계속할까요?")
                            .setPositiveButton("초기화", (d, w) -> {
                                dialog.dismiss();
                                prefs.resetClassificationState();
                                repo.resetToBuiltinRules();
                                repo.reResolveAllCategories(host.getAllApps());
                                host.onDataChanged(true);
                                toast(activity, "분류 규칙을 기본값으로 되돌렸습니다");
                            })
                            .setNegativeButton("취소", null)
                            .show();
                }, true);
        addActionRow(activity, th, classCard, "분류 관리",
                "분류 이름·순서·아이콘 편집", () -> {
                    dialog.dismiss();
                    dialogs.showCategoryManager();
                }, false);
        page.addView(classCard);

        // ============================================================
        // Card 2: 화면 (sort / grid / theme only)
        // ============================================================
        LinearLayout lookCard = cardGroup(activity, th, "화면");

        lookCard.addView(fieldLabel(activity, th, "앱 정렬"));
        Spinner sortSpinner = styledSpinner(activity, th, new String[]{
                "이름순", "자주 쓰는 순", "최근 사용 순", "설치 순"});
        sortSpinner.setSelection(prefs.getSortMode());
        lookCard.addView(sortSpinner);

        lookCard.addView(fieldLabel(activity, th, "그리드 열 수"));
        Spinner colsSpinner = styledSpinner(activity, th, new String[]{
                "자동(화면 크기에 맞춤)", "3열", "4열", "5열", "6열"});
        int savedCols = prefs.getGridCols();
        colsSpinner.setSelection(savedCols >= 3 && savedCols <= 6 ? savedCols - 2 : 0);
        lookCard.addView(colsSpinner);

        lookCard.addView(fieldLabel(activity, th, "테마"));
        Spinner themeSpinner = styledSpinner(activity, th, new String[]{
                "시스템 설정 따르기", "라이트 모드", "다크 모드"});
        themeSpinner.setSelection(prefs.getThemeMode());
        lookCard.addView(themeSpinner);
        page.addView(lookCard);

        // ============================================================
        // Card 3: 편의 기능 (edge handle on/off + usage access)
        // ============================================================
        LinearLayout extraCard = cardGroup(activity, th, "편의 기능");
        Switch edgeSw = styledSwitch(activity, th, "화면 가장자리 핸들 사용",
                prefs.isEdgeEnabled() && Settings.canDrawOverlays(activity));
        extraCard.addView(edgeSw);
        TextView edgeHint = subText(activity, th, "화면 옆을 밀면 어디서든 앱 서랍을 엽니다.");
        edgeHint.setPadding(0, 0, 0, th.dp(activity, 4));
        extraCard.addView(edgeHint);
        boolean hasUsage = UsageHelper.hasUsagePermission(activity);
        addActionRow(activity, th, extraCard,
                hasUsage ? "사용 정보 접근 허용됨" : "사용 정보 접근 권한 켜기",
                "자주 쓰는 순·최근 사용 순 정렬에 사용합니다",
                () -> UsageHelper.openUsageSettings(activity), false);
        page.addView(extraCard);

        // ============================================================
        // Card 4: AI 분류 (optional, minimal connection fields)
        // ============================================================
        LinearLayout aiCard = cardGroup(activity, th, "AI 분류 (선택)");
        TextView aiHint = subText(activity, th,
                "원하는 AI 서비스와 API 키를 넣으면 앱을 더 세밀하게 분류합니다. 비워 두어도 내장 규칙으로 정상 동작합니다.");
        aiHint.setPadding(0, 0, 0, th.dp(activity, 2));
        aiCard.addView(aiHint);

        aiCard.addView(fieldLabel(activity, th, "AI 서비스"));
        Spinner provSpinner = styledSpinner(activity, th, AiClient.PROVIDER_NAMES);
        int initProv = prefs.getAiProvider();
        provSpinner.setSelection(initProv);
        aiCard.addView(provSpinner);

        boolean customProvider = initProv == AiClient.PROVIDER_NAMES.length - 1;

        TextView baseLabel = fieldLabel(activity, th, "API 주소 (OpenAI 호환)");
        EditText baseEt = styledField(activity, th, "https://…/v1",
                initProv >= 0 && initProv < AiClient.PROVIDER_BASES.length - 1
                        ? AiClient.PROVIDER_BASES[initProv] : prefs.getAiBase(), false);
        baseLabel.setVisibility(customProvider ? View.VISIBLE : View.GONE);
        baseEt.setVisibility(customProvider ? View.VISIBLE : View.GONE);
        aiCard.addView(baseLabel);
        aiCard.addView(baseEt);

        aiCard.addView(fieldLabel(activity, th, "모델 이름"));
        EditText modelEt = styledField(activity, th, "모델 이름", prefs.getAiModel(), false);
        aiCard.addView(modelEt);

        aiCard.addView(fieldLabel(activity, th, "API 키 (기기에 암호화 저장)"));
        EditText keyEt = styledField(activity, th, "API 키 입력", prefs.getApiKey(), true);
        aiCard.addView(keyEt);

        TextView testBtn = ghostButton(activity, th, "연결 테스트", th.colorText);
        LinearLayout.LayoutParams testLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        testLp.topMargin = th.dp(activity, 10);
        aiCard.addView(testBtn, testLp);
        testBtn.setOnClickListener(v -> runDiagTest(activity, host, dialogs, testBtn, baseEt, modelEt, keyEt));

        final boolean[] firstSelect = {true};
        provSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                boolean custom = pos == AiClient.PROVIDER_NAMES.length - 1;
                baseLabel.setVisibility(custom ? View.VISIBLE : View.GONE);
                baseEt.setVisibility(custom ? View.VISIBLE : View.GONE);
                if (firstSelect[0]) {
                    firstSelect[0] = false;
                    return;
                }
                if (!custom && pos >= 0 && pos < AiClient.PROVIDER_BASES.length) {
                    baseEt.setText(AiClient.PROVIDER_BASES[pos]);
                    modelEt.setText(AiClient.PROVIDER_MODELS[pos]);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        page.addView(aiCard);

        // ============================================================
        // Card 5: 정보
        // ============================================================
        LinearLayout infoCard = cardGroup(activity, th, "정보");
        addActionRow(activity, th, infoCard, "사용 안내",
                "앱 사용법을 다시 봅니다", () -> {
                    dialog.dismiss();
                    dialogs.showGuideChooser();
                }, true);
        addActionRow(activity, th, infoCard, "업데이트 확인",
                "GitHub Releases에서 최신 버전 확인", () -> {
                    dialog.dismiss();
                    dialogs.checkForUpdates();
                }, true);
        addActionRow(activity, th, infoCard, "앱 정보",
                "스마트 앱 서랍 v" + ver, () -> {
                    RuleEngine eng = repo.getRuleEngine();
                    new AlertDialog.Builder(activity, th.dialogThemeRes())
                            .setTitle("스마트 앱 서랍 v" + ver)
                            .setMessage("인터넷 없이 동작하는 앱 자동 분류 서랍입니다.\n\n"
                                    + "• 분류 " + eng.getCategoryCount() + "개 · 예외 " + eng.getExceptionCount()
                                    + "개 · 키워드 " + eng.getTokenCount() + "개 내장 규칙\n"
                                    + "• 한글 초성 검색, 고정, 숨김, 길게 눌러 분류 편집\n"
                                    + "• 선택형 AI 분류(API 키는 기기에만 암호화 저장)\n\n"
                                    + "원본: feiflyfly/SmartAppDrawer (MIT License)")
                            .setPositiveButton("확인", null)
                            .show();
                }, false);
        page.addView(infoCard);

        // ============================================================
        // Sticky footer: 취소 / 설정 저장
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
            prefs.setSortMode(sortSpinner.getSelectedItemPosition());
            int colPos = colsSpinner.getSelectedItemPosition();
            int cols = colPos == 0 ? 0 : colPos + 2;
            prefs.saveAppearance(
                    prefs.isGlassOn(), prefs.getFrost(), prefs.getBgAlpha(), prefs.isWallpaperBg(),
                    prefs.getBlurRadius(), prefs.isHideNames(), prefs.isHideTabCounts(),
                    prefs.getTabDisplayMode(), themeSpinner.getSelectedItemPosition(), cols,
                    prefs.isHideEmptyCats());

            int prov = provSpinner.getSelectedItemPosition();
            if (prov < 0) prov = 0;
            boolean custom = prov == AiClient.PROVIDER_NAMES.length - 1;
            String base = custom ? baseEt.getText().toString() : AiClient.PROVIDER_BASES[prov];
            prefs.saveAiConfig(prov, base, modelEt.getText().toString(),
                    keyEt.getText().toString(), prefs.getAiInstruction(),
                    prefs.isAiJsonMode(), prefs.isAiIncremental());

            boolean wantEdge = edgeSw.isChecked();
            prefs.setEdgeConfig(wantEdge, prefs.getEdgeSide(), prefs.getEdgeYPct());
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
            int sheetHeight = Math.round(dm.heightPixels * 0.82f);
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
     * Compact "더보기" sheet: only secondary management actions and help/info.
     */
    static void showMoreMenuSheet(Activity activity, DialogsController.Host host, DialogsController dialogs) {
        final ThemeUtils th = host.getThemeUtils();
        final PrefsStore prefs = host.getPrefs();
        final RuleEngine eng = host.getRepo().getRuleEngine();
        final String ver = getVersionName(activity);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = buildSheetShell(activity, th, dialog, "더보기", null);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(th.dp(activity, 14), 0, th.dp(activity, 14), th.dp(activity, 18));
        scroll.addView(body);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout g1 = cardGroup(activity, th, "관리");
        addActionRow(activity, th, g1, "분류 관리", "분류 추가·이름 변경·병합·순서·아이콘", () -> {
            dialog.dismiss();
            dialogs.showCategoryManager();
        }, true);
        addActionRow(activity, th, g1, "여러 앱 선택(일괄 분류)", "체크해서 여러 앱의 분류를 한 번에 바꾸기", () -> {
            dialog.dismiss();
            host.enterMultiSelect(null);
        }, true);
        addActionRow(activity, th, g1, "AI 분류 결과 지우기", "AI가 바꾼 분류를 지우고 내장 규칙으로 되돌리기", () -> {
            dialog.dismiss();
            int n = prefs.clearAllAiCache();
            host.getRepo().reResolveAllCategories(host.getAllApps());
            host.onDataChanged(true);
            toast(activity, "내장 규칙으로 되돌렸습니다(캐시 " + n + "건 정리)");
        }, false);
        body.addView(g1);

        LinearLayout g2 = cardGroup(activity, th, "도움말과 정보");
        addActionRow(activity, th, g2, "사용 안내", "앱 사용법을 다시 봅니다", () -> {
            dialog.dismiss();
            dialogs.showGuideChooser();
        }, true);
        addActionRow(activity, th, g2, "업데이트 확인", "GitHub Releases 최신 버전 확인", () -> {
            dialog.dismiss();
            dialogs.checkForUpdates();
        }, true);
        addActionRow(activity, th, g2, "앱 정보", "스마트 앱 서랍 v" + ver
                + " · 분류 " + eng.getCategoryCount() + "개", () -> {
            dialog.dismiss();
            new AlertDialog.Builder(activity, th.dialogThemeRes())
                    .setTitle("스마트 앱 서랍 v" + ver)
                    .setMessage("인터넷 없이 동작하는 앱 자동 분류 서랍입니다.\n\n"
                            + "• 내장 규칙: " + eng.getCategoryCount() + "개 분류 · 예외 "
                            + eng.getExceptionCount() + "개 · 키워드 " + eng.getTokenCount() + "개\n"
                            + "• 한글 초성 검색 · 고정 · 숨김 · 길게 눌러 분류 편집\n\n"
                            + "원본: feiflyfly/SmartAppDrawer (MIT License)")
                    .setPositiveButton("확인", null)
                    .show();
        }, false);
        body.addView(g2);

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

    /** Shared rounded bottom-sheet shell with grab handle and header row. */
    private static LinearLayout buildSheetShell(Activity activity, ThemeUtils th,
                                                Dialog dialog, String titleText, String badgeText) {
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
        title.setText(titleText);
        title.setTextSize(20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(th.colorText);
        header.addView(title);

        if (badgeText != null && !badgeText.isEmpty()) {
            TextView verPill = new TextView(activity);
            verPill.setText(badgeText);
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
        }

        View spacer = new View(activity);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView closeBtn = new TextView(activity);
        closeBtn.setText("✕");
        closeBtn.setTextSize(15);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setTextColor(th.colorSub);
        closeBtn.setBackground(th.borderlessRipple(99f, activity));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        header.addView(closeBtn, new LinearLayout.LayoutParams(th.dp(activity, 34), th.dp(activity, 34)));
        sheet.addView(header);
        return sheet;
    }

    // ---- Isolated AI connection test ----
    private static void runDiagTest(Activity activity, DialogsController.Host host,
                                    DialogsController dialogs, TextView testBtn,
                                    EditText baseEt, EditText modelEt, EditText keyEt) {
        final ThemeUtils th = host.getThemeUtils();
        String base = baseEt.getText().toString().trim();
        String model = modelEt.getText().toString().trim();
        String key = keyEt.getText().toString().trim();
        if (base.isEmpty() || model.isEmpty()) {
            toast(activity, "AI 서비스와 모델을 먼저 선택하세요");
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
                                        + "네트워크 연결을 확인하거나 다른 AI 서비스를 선택해 보세요.")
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
                        .setTitle("연결 테스트 결과")
                        .setMessage(finalMsg)
                        .setPositiveButton("확인", null)
                        .show();
            });
        }, "ai-diag-test").start();
    }

    // ---- Lightweight UI primitives (zero third-party deps) ----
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

    private static String getVersionName(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "2.6.8-ko.4";
        }
    }

    private static void toast(Activity a, String msg) {
        Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }
}
