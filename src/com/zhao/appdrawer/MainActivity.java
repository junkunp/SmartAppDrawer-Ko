package com.zhao.appdrawer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 智能分类抽屉 v2.1.1 MainActivity
 * Pure Android SDK, zero third-party deps, Google-inspired Material glassmorphism,
 * vector chrome, uniform single-line cards, pinyin search, fine-grained multi-tag AI.
 */
public class MainActivity extends Activity implements DialogsController.Host {
    private static final int REQ_EXPORT_JSON = 2001;
    private static final int REQ_IMPORT_JSON = 2002;
    private static final int REQ_PICK_CAT_ICON = 2003;
    private static final int REQ_PICK_WALLPAPER = 2004;
    private static final int AI_BATCH_SIZE = 30;
    private static final int AI_CONCURRENCY = 3;
    private static final int AI_MODE_ONLY_OTHER = 0;
    private static final int AI_MODE_NO_AI = 1;
    private static final int AI_MODE_ALL = 2;
    private static final int AI_MODE_CURRENT_TAB = 3;

    private static final String[] SORT_LABELS = {"이름", "자주 쓰는 앱", "최근", "설치순"};

    private ThemeUtils theme;
    private PrefsStore prefs;
    private AppRepository repo;
    private AiClient aiClient;
    private DialogsController dialogs;
    private ExecutorService iconExecutor;

    private final List<AppItem> allApps = new ArrayList<>();
    private final List<AppItem> shown = new ArrayList<>();
    private final Set<String> selectedPkgs = new HashSet<>();

    private String currentTab = RuleEngine.TAB_ALL;
    private String queryLower = "";
    private boolean multiSelectMode;
    private boolean initialLoadDone;
    private String pendingIconCatName;
    private String lastWindowStyleKey = "";
    private boolean crossWindowBlurActive = true;
    private Object blurListenerObj;
    private volatile Bitmap customWallpaperBmp;
    private volatile int customWallpaperBlurPx = -1;
    private int wallpaperReqGen;
    private long lastScanElapsedMs;
    private String lastAppsFingerprint = "";
    private int gridScrollState = android.widget.AbsListView.OnScrollListener.SCROLL_STATE_IDLE;
    private List<AppItem> pendingScannedApps;
    private String pendingScannedFp;

    // UI references for in-place styling without destroying scroll/focus state
    private ClearRootLayout root;
    private TextView titleView;
    private LinearLayout aiBtn;
    private ImageButton moreBtn;
    private ImageButton gearBtn;
    private TextView statusView;
    private TextView selectChip;
    private TextView sortChip;
    private LinearLayout searchWrap;
    private ImageView searchIcon;
    private EditText searchBox;
    private ImageButton clearBtn;
    private LinearLayout multiBar;
    private TextView multiCountView;
    private TextView multiAllBtn;
    private TextView multiCancelBtn;
    private TextView multiMoveBtn;
    private TextView multiMoreBtn;
    private FrameLayout gridFrame;
    private GridView grid;
    private ScrollView railScroll;
    private LinearLayout chipRow;
    private AppAdapter adapter;
    private int lastGridWidthPx;

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getData() == null) return;
            String pkg = intent.getData().getSchemeSpecificPart();
            if (pkg != null) repo.evictIcon(pkg);
            loadAppsAsync();
            CategoryWidgetProvider.refreshAll(MainActivity.this);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.content.SharedPreferences sp = getSharedPreferences(PrefsStore.PREF_NAME, MODE_PRIVATE);
                boolean wallBg = sp.getBoolean(PrefsStore.K_WALLPAPER_BG, PrefsStore.DEFAULT_WALLPAPER_BG);
                boolean customWall = sp.getBoolean(PrefsStore.K_CUSTOM_WALLPAPER, false);
                int bgAlpha = sp.getInt(PrefsStore.K_BG_ALPHA, PrefsStore.DEFAULT_BG_ALPHA);
                boolean needsTranslucent = !customWall && (wallBg || bgAlpha < 100);
                setTranslucent(needsTranslucent);
            } catch (Throwable ignored) {}
        }
        super.onCreate(savedInstanceState);
        prefs = new PrefsStore(this);
        theme = new ThemeUtils(this, prefs.getThemeMode());
        repo = new AppRepository(this, prefs);
        aiClient = new AiClient();
        dialogs = new DialogsController(this, this);
        iconExecutor = Executors.newFixedThreadPool(3);

        buildUi();
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                java.util.function.Consumer<Boolean> listener = enabled -> {
                    boolean active = Boolean.TRUE.equals(enabled);
                    if (crossWindowBlurActive != active) {
                        crossWindowBlurActive = active;
                        if (isAlive()) {
                            syncWindowStyle(true);
                        }
                    }
                };
                blurListenerObj = listener;
                getWindowManager().addCrossWindowBlurEnabledListener(getMainExecutor(), listener);
                crossWindowBlurActive = getWindowManager().isCrossWindowBlurEnabled();
            } catch (Throwable ignored) {}
        }
        if (prefs.isCustomWallpaperEnabled() && WallpaperBlurHelper.exists(this)) {
            int blurPx = prefs.getBlurRadius();
            Bitmap cached = WallpaperBlurHelper.loadCachedOnly(this, blurPx);
            if (cached != null) {
                customWallpaperBmp = cached;
                customWallpaperBlurPx = blurPx;
            } else {
                reloadCustomWallpaperAsync(blurPx);
            }
        }
        applyThemeAndStylesInPlace();
        registerPkgReceiver();

        if (prefs.isEdgeEnabled() && Settings.canDrawOverlays(this)) {
            toggleEdgeService(true);
        }

        handleLaunchIntent(getIntent());
        loadAppsAsync();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (prefs != null && !prefs.isCustomWallpaperEnabled()
                && prefs.isWallpaperBg() && prefs.getBlurRadius() > 0 && Build.VERSION.SDK_INT >= 31) {
            try {
                crossWindowBlurActive = getWindowManager().isCrossWindowBlurEnabled();
                syncWindowStyle(true);
            } catch (Throwable ignored) {}
        }
    }

    private boolean leftToBackground;

    private boolean isLocalWallpaperActive() {
        return prefs != null && prefs.isCustomWallpaperEnabled()
                && customWallpaperBmp != null && !customWallpaperBmp.isRecycled();
    }

    private boolean isPureWallpaperMode() {
        if (prefs == null) return false;
        boolean localPure = isLocalWallpaperActive()
                && prefs.getBgAlpha() == 0
                && prefs.getBlurRadius() == 0;
        boolean sysPure = !prefs.isCustomWallpaperEnabled()
                && prefs.isWallpaperBg()
                && prefs.getBgAlpha() == 0
                && prefs.getBlurRadius() == 0;
        return localPure || sysPure;
    }

    /**
     * Gentle 220ms GPU-property reveal used ONLY for un-picked system-wallpaper fallback mode
     * to soften ColorOS launcher exit transitions. Never runs on opaque/local-wallpaper modes.
     */
    private void playSystemWallEntryReveal() {
        if (root == null) return;
        if (isLocalWallpaperActive() || prefs == null || !prefs.isWallpaperBg()) {
            root.animate().cancel();
            if (root.getAlpha() != 1f) root.setAlpha(1f);
            if (root.getScaleX() != 1f) root.setScaleX(1f);
            if (root.getScaleY() != 1f) root.setScaleY(1f);
            return;
        }
        root.animate().cancel();
        root.setAlpha(0.84f);
        root.setScaleX(0.97f);
        root.setScaleY(0.97f);
        root.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2.0f))
                .start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isLocalWallpaperActive() && Build.VERSION.SDK_INT >= 31) {
            try {
                crossWindowBlurActive = getWindowManager().isCrossWindowBlurEnabled();
            } catch (Throwable ignored) {}
        }
        syncWindowStyle(false);
        if (leftToBackground) {
            leftToBackground = false;
            playSystemWallEntryReveal();
        }
        if (prefs.isEdgeEnabled() && Settings.canDrawOverlays(this)) {
            toggleEdgeService(true);
        }
        if (initialLoadDone
                && android.os.SystemClock.elapsedRealtime() - lastScanElapsedMs > 60_000L) {
            // Silently refresh apps/usage stats occasionally without flickering on every resume
            loadAppsAsync();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && prefs != null) {
            if (!isLocalWallpaperActive() && Build.VERSION.SDK_INT >= 31) {
                try {
                    crossWindowBlurActive = getWindowManager().isCrossWindowBlurEnabled();
                } catch (Throwable ignored) {}
            }
            syncWindowStyle(false);
        }
    }

    @Override
    protected void onStop() {
        // Keep lastWindowStyleKey & window background intact across warm launches so returning
        // to the drawer never triggers a redundant background rebind flash in either mode.
        leftToBackground = true;
        if (root != null) {
            root.animate().cancel();
            root.setAlpha(1f);
            root.setScaleX(1f);
            root.setScaleY(1f);
        }
        super.onStop();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        theme = new ThemeUtils(this, prefs.getThemeMode());
        applyThemeAndStylesInPlace();
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void onDestroy() {
        customWallpaperBmp = null;
        if (theme != null) {
            theme.clearBlurBehind(this);
        }
        if (Build.VERSION.SDK_INT >= 31 && blurListenerObj != null) {
            try {
                getWindowManager().removeCrossWindowBlurEnabledListener(
                        (java.util.function.Consumer<Boolean>) blurListenerObj);
            } catch (Throwable ignored) {}
            blurListenerObj = null;
        }
        try { unregisterReceiver(pkgReceiver); } catch (Throwable ignored) {}
        if (iconExecutor != null) iconExecutor.shutdownNow();
        aiClient.cancelAsync();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_JSON) {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    os.write(prefs.exportBackupJson().getBytes(StandardCharsets.UTF_8));
                    toast("설정을 내보냈습니다(API Key 제외)");
                }
            } catch (Exception e) {
                toast("내보내기 실패: " + e.getMessage());
            }
        } else if (requestCode == REQ_IMPORT_JSON) {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                if (is != null) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                    String json = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    if (prefs.importBackupJson(json)) {
                        repo.reResolveAllCategories(allApps);
                        onAppearanceChanged();
                        CategoryWidgetProvider.refreshAll(this);
                        toast("설정을 복원했습니다");
                    } else {
                        toast("JSON 형식이 올바르지 않습니다");
                    }
                }
            } catch (Exception e) {
                toast("가져오기 실패: " + e.getMessage());
            }
        } else if (requestCode == REQ_PICK_CAT_ICON) {
            final String targetCat = pendingIconCatName;
            pendingIconCatName = null;
            if (targetCat == null || targetCat.isEmpty()) return;
            new Thread(() -> {
                String spec = CategoryIcons.saveCustomImageFromUri(this, uri);
                runOnUiThread(() -> {
                    if (!isAlive()) return;
                    if (spec != null) {
                        prefs.setCategoryIconSpec(targetCat, spec);
                        buildChips();
                        toast("「" + targetCat + "」 아이콘을 업데이트했습니다");
                    } else {
                        toast("이미지를 읽지 못했습니다. 다른 이미지로 다시 시도하세요");
                    }
                });
            }, "save-cat-icon").start();
        } else if (requestCode == REQ_PICK_WALLPAPER) {
            final int gen = ++wallpaperReqGen;
            final int blurPx = prefs.getBlurRadius();
            toast("로컬 흐린 배경 이미지를 처리하는 중…");
            new Thread(() -> {
                boolean ok = WallpaperBlurHelper.saveSourceFromUri(this, uri);
                Bitmap bmp = ok ? WallpaperBlurHelper.loadOrRender(this, blurPx) : null;
                runOnUiThread(() -> {
                    if (!isAlive() || gen != wallpaperReqGen) return;
                    if (ok && bmp != null) {
                        prefs.setCustomWallpaperEnabled(true);
                        boolean lowered = false;
                        if (prefs.getBgAlpha() >= 90) {
                            prefs.setBgAlpha(24);
                            lowered = true;
                        }
                        customWallpaperBmp = bmp;
                        customWallpaperBlurPx = blurPx;
                        onAppearanceChanged();
                        toast(lowered
                                ? "로컬 오프라인 흐린 배경을 켰습니다(배경 투명도 24%로 설정)"
                                : "로컬 오프라인 흐린 배경을 켰습니다(흐림이 안정적으로 유지됩니다)");
                    } else {
                        toast("배경 이미지를 읽지 못했습니다. 다른 이미지로 다시 시도하세요(최대 24MB)");
                    }
                });
            }, "save-wallpaper").start();
        }
    }

    private void registerPkgReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(pkgReceiver, filter);
        }
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null) return;
        String tab = intent.getStringExtra("tab");
        if (tab != null && !tab.trim().isEmpty()) {
            currentTab = tab.trim();
            if (initialLoadDone) {
                buildChips();
                refreshList();
            }
        }
        boolean focusSearch = intent.getBooleanExtra("focus_search", false)
                || "true".equals(intent.getStringExtra("focus_search"));
        if (focusSearch && searchBox != null) {
            searchBox.postDelayed(() -> {
                searchBox.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchBox, InputMethodManager.SHOW_IMPLICIT);
            }, 180);
        }
        if ("ai_classify".equals(intent.getStringExtra("action"))) {
            if (initialLoadDone) startAiClassify(prefs.isAiIncremental());
            else {
                // Defer until scan finishes via extra
                intent.putExtra("action", "ai_classify_pending");
            }
        }
    }

    // ---- UI Build ----
    private void buildUi() {
        root = new ClearRootLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final int baseH = dp(14);
        final int baseV = dp(8);
        root.setPadding(baseH, baseV, baseH, baseV);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                int bottom = Math.max(bars.bottom, ime.bottom);
                v.setPadding(baseH + bars.left, baseV + bars.top, baseH + bars.right, baseV + bottom);
            } else {
                v.setPadding(baseH, baseV + insets.getSystemWindowInsetTop(),
                        baseH, baseV + insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(4), dp(2), dp(4));

        titleView = new TextView(this);
        titleView.setText("스마트 앱 서랍");
        titleView.setTextSize(22);
        titleView.setLetterSpacing(-0.02f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        header.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        aiBtn = new LinearLayout(this);
        aiBtn.setOrientation(LinearLayout.HORIZONTAL);
        aiBtn.setGravity(Gravity.CENTER);
        aiBtn.setPadding(dp(13), dp(8), dp(14), dp(8));
        aiBtn.setElevation(dp(2));
        aiBtn.setClickable(true);
        aiBtn.setFocusable(true);
        aiBtn.setContentDescription("AI 스마트 분류 사용");
        ImageView sparkleIv = new ImageView(this);
        sparkleIv.setImageResource(R.drawable.ic_sparkle);
        sparkleIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(14), dp(14));
        spLp.rightMargin = dp(5);
        aiBtn.addView(sparkleIv, spLp);
        TextView aiTv = new TextView(this);
        aiTv.setText("AI 분류");
        aiTv.setTextSize(12.5f);
        aiTv.setTextColor(Color.WHITE);
        aiTv.setLetterSpacing(0.01f);
        aiTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        aiBtn.addView(aiTv);
        aiBtn.setOnClickListener(v -> showAiModePicker());
        LinearLayout.LayoutParams aiLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        aiLp.rightMargin = dp(7);
        header.addView(aiBtn, aiLp);

        moreBtn = new ImageButton(this);
        moreBtn.setImageResource(R.drawable.ic_more);
        moreBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        moreBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        moreBtn.setContentDescription("더보기 도구");
        moreBtn.setOnClickListener(v -> dialogs.showMoreMenu());
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        moreLp.rightMargin = dp(6);
        header.addView(moreBtn, moreLp);

        gearBtn = new ImageButton(this);
        gearBtn.setImageResource(R.drawable.ic_settings);
        gearBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        gearBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        gearBtn.setContentDescription("설정");
        gearBtn.setOnClickListener(v -> dialogs.showSettings());
        header.addView(gearBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        root.addView(header);

        // Status + Sort Chip Row
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(2), dp(2), dp(2), dp(7));

        statusView = new TextView(this);
        statusView.setText("앱 스캔 중…");
        statusView.setTextSize(12);
        statusView.setSingleLine(true);
        statusView.setEllipsize(TextUtils.TruncateAt.END);
        statusView.setPadding(0, 0, dp(8), 0);
        statusRow.addView(statusView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sortChip = new TextView(this);
        sortChip.setTextSize(11.5f);
        sortChip.setLetterSpacing(0.01f);
        sortChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        sortChip.setPadding(dp(11), dp(5), dp(11), dp(5));
        sortChip.setContentDescription("정렬 방식 변경");
        sortChip.setOnClickListener(v -> {
            int next = (prefs.getSortMode() + 1) % SORT_LABELS.length;
            prefs.setSortMode(next);
            updateSortChip();
            refreshList();
        });
        selectChip = new TextView(this);
        selectChip.setText("선택");
        selectChip.setTextSize(11.5f);
        selectChip.setLetterSpacing(0.01f);
        selectChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        selectChip.setPadding(dp(11), dp(5), dp(11), dp(5));
        selectChip.setContentDescription("여러 앱 선택해서 분류 한 번에 바꾸기");
        selectChip.setOnClickListener(v -> {
            if (multiSelectMode) exitMultiSelect();
            else enterMultiSelect(null);
        });
        LinearLayout.LayoutParams selLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        selLp.rightMargin = dp(6);
        statusRow.addView(selectChip, selLp);

        statusRow.addView(sortChip);
        root.addView(statusRow);

        // Pixel-inspired Frosted Pill Search Bar with vector search & clear icons
        searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(14), dp(2), dp(6), dp(2));

        searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams sIconLp = new LinearLayout.LayoutParams(dp(17), dp(17));
        sIconLp.rightMargin = dp(8);
        searchWrap.addView(searchIcon, sIconLp);

        searchBox = new EditText(this);
        searchBox.setHint("전체 앱 검색(이름 / 초성 / 키워드)");
        searchBox.setSingleLine(true);
        searchBox.setTextSize(13.5f);
        searchBox.setBackground(null);
        searchBox.setImeOptions(EditorInfo.IME_ACTION_GO);
        searchBox.setPadding(0, dp(10), 0, dp(10));
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String raw = s == null ? "" : s.toString();
                queryLower = raw.trim().toLowerCase(Locale.ROOT);
                clearBtn.setVisibility(raw.isEmpty() ? View.GONE : View.VISIBLE);
                refreshList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchBox.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if ((actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH || enter)
                    && !shown.isEmpty()) {
                launchApp(shown.get(0));
                return true;
            }
            return false;
        });
        searchWrap.addView(searchBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearBtn = new ImageButton(this);
        clearBtn.setImageResource(R.drawable.ic_close);
        clearBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        clearBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        clearBtn.setVisibility(View.GONE);
        clearBtn.setContentDescription("검색어 지우기");
        clearBtn.setOnClickListener(v -> searchBox.setText(""));
        searchWrap.addView(clearBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        root.addView(searchWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Multi-select bar (shown when batch editing)
        multiBar = new LinearLayout(this);
        multiBar.setOrientation(LinearLayout.VERTICAL);
        multiBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        multiBar.setVisibility(View.GONE);

        LinearLayout multiRow1 = new LinearLayout(this);
        multiRow1.setOrientation(LinearLayout.HORIZONTAL);
        multiRow1.setGravity(Gravity.CENTER_VERTICAL);

        multiCountView = new TextView(this);
        multiCountView.setTextSize(14);
        multiCountView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        multiRow1.addView(multiCountView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        multiAllBtn = multiActionPill("전체 선택", false, v -> {
            boolean allShownSelected = !shown.isEmpty();
            for (AppItem a : shown) {
                if (!selectedPkgs.contains(a.pkg)) { allShownSelected = false; break; }
            }
            if (allShownSelected) {
                selectedPkgs.clear();
            } else {
                for (AppItem a : shown) selectedPkgs.add(a.pkg);
            }
            updateMultiBarState();
            adapter.notifyDataSetChanged();
        });
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        allLp.rightMargin = dp(6);
        multiRow1.addView(multiAllBtn, allLp);

        multiCancelBtn = multiActionPill("취소", false, v -> exitMultiSelect());
        multiRow1.addView(multiCancelBtn);
        multiBar.addView(multiRow1);

        LinearLayout multiRow2 = new LinearLayout(this);
        multiRow2.setOrientation(LinearLayout.HORIZONTAL);
        multiRow2.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams row2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row2Lp.topMargin = dp(8);

        multiMoveBtn = multiActionPill("분류 이동", true, v -> {
            List<AppItem> list = selectedItems();
            if (list.isEmpty()) { toast("먼저 앱을 선택하세요"); return; }
            dialogs.showBatchCategoryPicker(list, this::exitMultiSelect);
        });
        multiMoveBtn.setTextSize(13.5f);
        multiRow2.addView(multiMoveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        multiMoreBtn = multiActionPill("⋯", false, v -> showMultiMoreMenu());
        multiMoreBtn.setTextSize(15f);
        multiMoreBtn.setContentDescription("선택한 앱에 다른 작업");
        LinearLayout.LayoutParams multiMoreLp = new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT);
        multiMoreLp.leftMargin = dp(6);
        multiRow2.addView(multiMoreBtn, multiMoreLp);
        multiBar.addView(multiRow2, row2Lp);

        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mbLp.topMargin = dp(6);
        root.addView(multiBar, mbLp);
        styleMultiBar();

        // Main Body: Grid (left) + Ergonomic vertical category rail (right)
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bodyLp.topMargin = dp(8);
        root.addView(body, bodyLp);

        gridFrame = new FrameLayout(this);
        gridFrame.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12f));
            }
        });

        ClearGridView clearGrid = new ClearGridView(this);
        clearGrid.bindRoot(root);
        grid = clearGrid;
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setScrollingCacheEnabled(false);
        grid.setCacheColorHint(Color.TRANSPARENT);
        grid.setFadingEdgeLength(0);
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setPersistentDrawingCache(ViewGroup.PERSISTENT_NO_CACHE);
        grid.setAlwaysDrawnWithCacheEnabled(false);
        grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        grid.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(android.widget.AbsListView view, int scrollState) {
                gridScrollState = scrollState;
                if (scrollState == SCROLL_STATE_IDLE && pendingScannedApps != null) {
                    List<AppItem> list = pendingScannedApps;
                    String fp = pendingScannedFp;
                    pendingScannedApps = null;
                    pendingScannedFp = null;
                    applyScannedApps(list, fp, false);
                }
            }
            @Override
            public void onScroll(android.widget.AbsListView view, int first, int visible, int total) {}
        });
        grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = r - l;
            if (w > 0 && w != lastGridWidthPx) {
                lastGridWidthPx = w;
                updateGridColumns(w);
            }
        });
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= shown.size()) return;
            AppItem item = shown.get(position);
            if (multiSelectMode) {
                if (!selectedPkgs.add(item.pkg)) selectedPkgs.remove(item.pkg);
                updateMultiBarState();
                adapter.notifyDataSetChanged();
            } else {
                launchApp(item);
            }
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= shown.size()) return true;
            AppItem item = shown.get(position);
            if (multiSelectMode) {
                if (!selectedPkgs.add(item.pkg)) selectedPkgs.remove(item.pkg);
                updateMultiBarState();
                adapter.notifyDataSetChanged();
            } else {
                showAppMenu(item);
            }
            return true;
        });
        gridFrame.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(gridFrame, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        railScroll = new ScrollView(this);
        railScroll.setVerticalScrollBarEnabled(false);
        railScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        railScroll.setClipToPadding(false);
        chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.VERTICAL);
        chipRow.setPadding(dp(6), dp(2), 0, dp(12));
        railScroll.addView(chipRow);
        body.addView(railScroll, new LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    private TextView multiActionPill(String text, boolean primary, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(12), dp(7), dp(12), dp(7));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(listener);
        return tv;
    }

    private void styleMultiBar() {
        if (multiBar == null) return;
        boolean glass = prefs.isGlassOn();
        int frost = prefs.getFrost();
        multiBar.setBackground(theme.cardDrawable(this, glass, frost, 16f, false));
        multiCountView.setTextColor(theme.colorText);
        for (TextView b : new TextView[]{multiAllBtn, multiCancelBtn, multiMoreBtn}) {
            if (b == null) continue;
            b.setBackground(theme.cardDrawable(this, glass, frost, 999f, true));
            b.setTextColor(theme.colorText);
        }
        if (multiMoveBtn != null) {
            multiMoveBtn.setBackground(theme.accentGradientPillDrawable(this, 999f, glass));
            multiMoveBtn.setTextColor(Color.WHITE);
        }
        if (selectChip != null) {
            selectChip.setTextColor(theme.colorText);
            selectChip.setBackground(theme.cardDrawable(this, glass, frost, 999f, true));
        }
    }

    private void updateMultiBarState() {
        if (multiCountView == null) return;
        multiCountView.setText(selectedPkgs.size() + "개 선택");
        boolean allShownSelected = !shown.isEmpty();
        for (AppItem a : shown) {
            if (!selectedPkgs.contains(a.pkg)) { allShownSelected = false; break; }
        }
        if (multiAllBtn != null) multiAllBtn.setText(allShownSelected ? "전체 해제" : "전체 선택");
    }

    private void showMultiMoreMenu() {
        final List<AppItem> list = selectedItems();
        if (list.isEmpty()) { toast("먼저 앱을 선택하세요"); return; }
        final boolean inHiddenTab = RuleEngine.TAB_HIDDEN.equals(currentTab);
        String[] items = {
                "복수 분류 직접 편집(체크박스)",
                "자동 분류로 되돌리기",
                inHiddenTab ? "숨김 해제(표시 복원)" : "선택한 앱 숨기기"
        };
        new AlertDialog.Builder(this, theme.dialogThemeRes())
                .setTitle("선택한 " + list.size() + "개 앱")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        dialogs.showTagEditor(list, this::exitMultiSelect);
                    } else if (which == 1) {
                        for (AppItem a : list) prefs.clearManualLock(a.pkg);
                        repo.reResolveAllCategories(allApps);
                        exitMultiSelect();
                        onDataChanged(true);
                        toast("앱 " + list.size() + "개를 자동 분류로 되돌렸어요");
                    } else {
                        boolean hide = !inHiddenTab;
                        for (AppItem a : list) prefs.setHidden(a.pkg, hide);
                        repo.reResolveAllCategories(allApps);
                        exitMultiSelect();
                        onDataChanged(true);
                        toast((hide ? "숨김 " : "표시 복원 ") + list.size() + "개 앱");
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    private void syncWindowStyle(boolean force) {
        boolean glass = prefs.isGlassOn();
        int bgAlpha = prefs.getBgAlpha();
        boolean wall = prefs.isWallpaperBg();
        int blur = prefs.getBlurRadius();
        Bitmap activeWall = (prefs.isCustomWallpaperEnabled()
                && customWallpaperBmp != null && !customWallpaperBmp.isRecycled())
                ? customWallpaperBmp : null;
        int effBlurKey = (activeWall != null) ? customWallpaperBlurPx : blur;
        String key = (theme.night ? "1" : "0") + "|" + (glass ? "1" : "0") + "|"
                + bgAlpha + "|" + (wall ? "1" : "0") + "|" + effBlurKey + "|"
                + (crossWindowBlurActive ? "1" : "0") + "|"
                + (activeWall != null ? ("CW@" + System.identityHashCode(activeWall)) : "CW0");
        if (!force && key.equals(lastWindowStyleKey)) {
            return;
        }
        lastWindowStyleKey = key;
        boolean translucent = (activeWall == null) && (wall || bgAlpha < 100);
        Drawable bg = theme.applyWindowStyle(this, root, glass, bgAlpha, wall, blur, crossWindowBlurActive, activeWall);
        root.setBackdrop(activeWall != null ? null : bg, translucent);
    }

    private void applyThemeAndStylesInPlace() {
        theme = new ThemeUtils(this, prefs.getThemeMode());
        boolean glass = prefs.isGlassOn();
        int frost = prefs.getFrost();
        syncWindowStyle(false);
        boolean pureWall = isPureWallpaperMode();
        float dens = getResources().getDisplayMetrics().density;
        if (pureWall) {
            titleView.setTextColor(Color.WHITE);
            titleView.setShadowLayer(4f * dens, 0f, 1.2f * dens, 0xDD000000);
            statusView.setTextColor(0xF2FFFFFF);
            statusView.setShadowLayer(3.5f * dens, 0f, 1f * dens, 0xCC000000);
        } else {
            titleView.setTextColor(theme.colorText);
            titleView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            statusView.setTextColor(theme.colorSub);
            statusView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
        }
        aiBtn.setBackground(theme.accentGradientPillDrawable(this, 999f, glass));
        moreBtn.setColorFilter(theme.colorText);
        moreBtn.setBackground(theme.glassCircleDrawable(this, glass, frost));
        gearBtn.setColorFilter(theme.colorText);
        gearBtn.setBackground(theme.glassCircleDrawable(this, glass, frost));
        sortChip.setTextColor(theme.colorText);
        sortChip.setBackground(theme.cardDrawable(this, glass, frost, 999f, true));
        searchWrap.setBackground(theme.cardDrawable(this, glass, frost, 24f, false));
        searchIcon.setColorFilter(theme.colorSub);
        searchBox.setTextColor(theme.colorText);
        searchBox.setHintTextColor(theme.colorSub);
        clearBtn.setColorFilter(theme.colorSub);
        clearBtn.setBackground(theme.borderlessRipple(17, this));
        styleMultiBar();

        gridFrame.setBackground(null);
        grid.setBackground(null);
        if (railScroll != null) railScroll.setBackground(null);
        if (chipRow != null) chipRow.setBackground(null);

        boolean smartisan = prefs.getAppCardStyle() == 0;
        if (pureWall) {
            grid.setHorizontalSpacing(smartisan ? 0 : dp(7));
            grid.setVerticalSpacing(smartisan ? 0 : dp(8));
            grid.setPadding(smartisan ? 0 : dp(1), smartisan ? 0 : dp(3), smartisan ? 0 : dp(1), dp(14));
            gridFrame.setClipToOutline(false);
            gridFrame.setForeground(null);
        } else if (smartisan) {
            grid.setHorizontalSpacing(0);
            grid.setVerticalSpacing(0);
            grid.setPadding(0, 0, 0, 0);
            gridFrame.setClipToOutline(true);
            gridFrame.setForeground(theme.smartisanGridOuterBorder(this, 12f));
        } else {
            grid.setHorizontalSpacing(dp(7));
            grid.setVerticalSpacing(dp(8));
            grid.setPadding(dp(1), dp(3), dp(1), dp(14));
            gridFrame.setClipToOutline(false);
            gridFrame.setForeground(null);
        }

        updateSortChip();
        if (adapter != null) adapter.invalidateDrawables();
        if (lastGridWidthPx > 0) updateGridColumns(lastGridWidthPx);
        buildChips();
        refreshList();
    }

    private void updateSortChip() {
        int m = prefs.getSortMode();
        sortChip.setText("정렬: " + SORT_LABELS[m] + " ▾");
    }

    private void updateGridColumns(int gridWidthPx) {
        int prefCols = prefs.getGridCols();
        int target;
        if (prefCols >= 3 && prefCols <= 6) {
            target = prefCols;
        } else {
            float density = getResources().getDisplayMetrics().density;
            float widthDp = gridWidthPx / density;
            boolean smartisan = prefs.getAppCardStyle() == 0;
            float cellDp = prefs.isHideNames() ? (smartisan ? 68f : 70f) : (smartisan ? 76f : 82f);
            int cols = (int) (widthDp / cellDp);
            target = Math.max(3, Math.min(8, cols));
        }
        if (grid.getNumColumns() != target) {
            grid.setNumColumns(target);
        }
    }

    // ---- Data Loading & Filtering ----
    private String buildAppsFingerprint(List<AppItem> list) {
        StringBuilder sb = new StringBuilder(list.size() * 24);
        sb.append(list.size()).append('|');
        for (AppItem a : list) {
            sb.append(a.pkg).append(',')
                    .append(a.label).append(',')
                    .append(a.hidden ? '1' : '0')
                    .append(a.pinned ? '1' : '0')
                    .append(a.primaryCategory).append(',')
                    .append(a.tags.size()).append(',')
                    .append(a.launchCount).append(',')
                    .append(a.lastLaunchMs).append(',')
                    .append(a.systemLastUsedMs).append(';');
        }
        return sb.toString();
    }

    private void applyScannedApps(List<AppItem> scanned, String fp, boolean firstLoad) {
        allApps.clear();
        allApps.addAll(scanned);
        lastAppsFingerprint = fp;
        initialLoadDone = true;
        buildChips();
        refreshList();
        Intent cur = getIntent();
        if (cur != null && "ai_classify_pending".equals(cur.getStringExtra("action"))) {
            cur.removeExtra("action");
            startAiClassify(prefs.isAiIncremental());
        } else if (firstLoad && !prefs.isOnboardingDone()) {
            dialogs.showOnboardingGuide(false);
        }
    }

    private void loadAppsAsync() {
        lastScanElapsedMs = android.os.SystemClock.elapsedRealtime();
        new Thread(() -> {
            List<AppItem> scanned = repo.scanApps();
            String fp = buildAppsFingerprint(scanned);
            runOnUiThread(() -> {
                if (!isAlive()) return;
                boolean firstLoad = !initialLoadDone;
                if (!firstLoad && fp.equals(lastAppsFingerprint)) {
                    // Nothing changed — skip buildChips()/notifyDataSetChanged() completely
                    return;
                }
                if (!firstLoad && gridScrollState != android.widget.AbsListView.OnScrollListener.SCROLL_STATE_IDLE) {
                    // Defer UI refresh until scroll stops to avoid mid-gesture relayout glitches
                    pendingScannedApps = scanned;
                    pendingScannedFp = fp;
                    return;
                }
                applyScannedApps(scanned, fp, firstLoad);
            });
        }, "scan-apps").start();
    }

    private void buildChips() {
        chipRow.removeAllViews();
        List<String> cats = prefs.getCategoryOrder(repo.getRuleEngine(), allApps);
        boolean hideEmpty = prefs.isHideEmptyCats();
        boolean hideCounts = prefs.isHideTabCounts();

        int hiddenCount = 0;
        for (AppItem a : allApps) if (a.hidden) hiddenCount++;

        List<String> tabs = new ArrayList<>();
        tabs.add(RuleEngine.TAB_COMMON);
        tabs.add(RuleEngine.TAB_RECENT);
        tabs.add(RuleEngine.TAB_ALL);
        for (String c : cats) {
            if (!hideEmpty || countForTab(c) > 0 || c.equals(currentTab)) {
                tabs.add(c);
            }
        }
        if (hiddenCount > 0 || RuleEngine.TAB_HIDDEN.equals(currentTab)) {
            tabs.add(RuleEngine.TAB_HIDDEN);
        }

        if (!tabs.contains(currentTab)) currentTab = RuleEngine.TAB_ALL;

        int displayMode = prefs.getTabDisplayMode();
        if (railScroll != null && railScroll.getLayoutParams() != null) {
            int targetW = displayMode == 2 ? dp(56) : (displayMode == 1 ? dp(82) : dp(78));
            if (railScroll.getLayoutParams().width != targetW) {
                railScroll.getLayoutParams().width = targetW;
                railScroll.requestLayout();
            }
        }

        for (String tab : tabs) {
            int count = countForTab(tab);
            boolean active = tab.equals(currentTab);
            View chipView;

            if (displayMode == 0) {
                TextView chip = new TextView(this);
                if (hideCounts) {
                    chip.setText(tab);
                } else {
                    String full = tab + "\n" + count;
                    SpannableString ss = new SpannableString(full);
                    int numStart = tab.length() + 1;
                    ss.setSpan(new AbsoluteSizeSpan(10, true), numStart, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ss.setSpan(new ForegroundColorSpan(active ? Color.argb(215, 255, 255, 255) : theme.colorSub),
                            numStart, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    chip.setText(ss);
                }
                chip.setTextSize(12);
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                chip.setLineSpacing(dp(1), 1.05f);
                chip.setGravity(Gravity.CENTER);
                chip.setMaxLines(3);
                chip.setEllipsize(TextUtils.TruncateAt.END);
                chip.setPadding(dp(4), dp(8), dp(4), dp(8));
                chip.setTextColor(active ? Color.WHITE : theme.colorText);
                chipView = chip;
            } else {
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER);
                box.setPadding(dp(4), dp(displayMode == 2 ? 10 : 7), dp(4), dp(displayMode == 2 ? 10 : 7));

                String iconSpec = prefs.getCategoryIconSpec(tab);
                int iconSize = dp(displayMode == 2 ? 23 : 19);
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setImageDrawable(CategoryIcons.loadDrawable(this, iconSpec, tab,
                        active ? Color.WHITE : theme.colorText));
                box.addView(iv, new LinearLayout.LayoutParams(iconSize, iconSize));

                if (displayMode == 1) {
                    TextView lbl = new TextView(this);
                    if (hideCounts) {
                        lbl.setText(tab);
                    } else {
                        String full = tab + " " + count;
                        SpannableString ss = new SpannableString(full);
                        int numStart = tab.length() + 1;
                        ss.setSpan(new AbsoluteSizeSpan(9, true), numStart, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        ss.setSpan(new ForegroundColorSpan(active ? Color.argb(215, 255, 255, 255) : theme.colorSub),
                                numStart, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        lbl.setText(ss);
                    }
                    lbl.setTextSize(10.5f);
                    lbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    lbl.setGravity(Gravity.CENTER);
                    lbl.setMaxLines(2);
                    lbl.setEllipsize(TextUtils.TruncateAt.END);
                    lbl.setTextColor(active ? Color.WHITE : theme.colorText);
                    LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lLp.topMargin = dp(3);
                    box.addView(lbl, lLp);
                } else if (!hideCounts) {
                    TextView num = new TextView(this);
                    num.setText(String.valueOf(count));
                    num.setTextSize(9.5f);
                    num.setGravity(Gravity.CENTER);
                    num.setTextColor(active ? Color.argb(225, 255, 255, 255) : theme.colorSub);
                    LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    nLp.topMargin = dp(2);
                    box.addView(num, nLp);
                }
                chipView = box;
            }

            chipView.setContentDescription(tab + ", 앱 " + count + "개");
            if (Build.VERSION.SDK_INT >= 26) {
                chipView.setTooltipText(tab);
            }
            if (active) {
                chipView.setElevation(dp(2));
                chipView.setBackground(theme.accentGradientPillDrawable(this, 16f, prefs.isGlassOn()));
            } else {
                chipView.setElevation(0);
                chipView.setBackground(theme.cardDrawable(this, prefs.isGlassOn(), prefs.getFrost(), 16f, true));
            }
            chipView.setOnClickListener(v -> {
                currentTab = tab;
                buildChips();
                refreshList();
            });
            chipView.setOnLongClickListener(v -> {
                if (isVirtualTab(tab)) {
                    dialogs.showCategoryIconPicker(tab);
                } else {
                    dialogs.showSingleCategoryActionsByName(tab);
                }
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(7);
            chipRow.addView(chipView, lp);
        }
    }

    static boolean isVirtualTab(String tab) {
        return RuleEngine.TAB_ALL.equals(tab)
                || RuleEngine.TAB_COMMON.equals(tab)
                || RuleEngine.TAB_RECENT.equals(tab)
                || RuleEngine.TAB_HIDDEN.equals(tab);
    }

    private int countForTab(String tab) {
        int c = 0;
        for (AppItem a : allApps) {
            if (matchesTab(a, tab)) c++;
        }
        return c;
    }

    private boolean matchesTab(AppItem a, String tab) {
        if (RuleEngine.TAB_HIDDEN.equals(tab)) return a.hidden;
        if (a.hidden) return false;
        if (RuleEngine.TAB_ALL.equals(tab)) return true;
        if (RuleEngine.TAB_COMMON.equals(tab)) {
            return a.pinned || a.launchCount > 0 || a.smartScore > 0.05;
        }
        if (RuleEngine.TAB_RECENT.equals(tab)) {
            return Math.max(a.lastLaunchMs, a.systemLastUsedMs) > 0;
        }
        return a.hasCategory(tab);
    }

    private void refreshList() {
        shown.clear();
        final boolean isSearching = !queryLower.isEmpty();
        final boolean searchHidden = RuleEngine.TAB_HIDDEN.equals(currentTab);
        final String effectiveTab = (isSearching && !searchHidden) ? RuleEngine.TAB_ALL : currentTab;
        for (AppItem a : allApps) {
            if (!matchesTab(a, effectiveTab)) continue;
            if (isSearching && !PinyinHelper.matches(a, queryLower)) continue;
            shown.add(a);
        }

        final Collator koCollator = Collator.getInstance(Locale.KOREAN);
        final int sortMode = prefs.getSortMode();
        Collections.sort(shown, (a, b) -> {
            // Pinned apps always float to the top inside visible tabs
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;

            if ((!isSearching && RuleEngine.TAB_COMMON.equals(currentTab)) || sortMode == PrefsStore.SORT_SMART) {
                int sc = Double.compare(b.smartScore, a.smartScore);
                if (sc != 0) return sc;
            } else if ((!isSearching && RuleEngine.TAB_RECENT.equals(currentTab)) || sortMode == PrefsStore.SORT_RECENT) {
                long la = Math.max(a.lastLaunchMs, a.systemLastUsedMs);
                long lb = Math.max(b.lastLaunchMs, b.systemLastUsedMs);
                int rc = Long.compare(lb, la);
                if (rc != 0) return rc;
            } else if (sortMode == PrefsStore.SORT_INSTALL) {
                int ic = Long.compare(b.installTimeMs, a.installTimeMs);
                if (ic != 0) return ic;
            }
            int nameCmp = koCollator.compare(a.label, b.label);
            return nameCmp != 0 ? nameCmp : a.pkg.compareTo(b.pkg);
        });

        if (!initialLoadDone) {
            statusView.setText("앱 스캔 중…");
        } else if (multiSelectMode) {
            statusView.setText("여러 앱 선택 중 · 앱을 눌러 체크 (" + shown.size() + "개 표시)");
        } else if (RuleEngine.TAB_COMMON.equals(currentTab) && shown.isEmpty() && !isSearching) {
            statusView.setText("자주 쓰는 앱이 비어 있습니다. 앱을 몇 번 열거나 사용 정보 접근을 허용해 주세요");
        } else if (isSearching) {
            String scopeLabel = searchHidden ? RuleEngine.TAB_HIDDEN : "전체 검색";
            statusView.setText(scopeLabel + " · " + shown.size() + "개 · Enter로 바로 열기");
        } else {
            statusView.setText(currentTab + " · " + shown.size() + "개 · 길게 눌러 관리");
        }
        if (multiSelectMode) updateMultiBarState();
        adapter.notifyDataSetChanged();
    }

    private void launchApp(AppItem item) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(item.pkg);
        if (launch == null) {
            toast("열 수 없습니다: " + item.label);
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(launch);
            // Only record launch AFTER startActivity succeeds!
            prefs.recordLaunch(item.pkg);
            item.launchCount = prefs.getLaunchCount(item.pkg);
            item.lastLaunchMs = prefs.getLastLaunchMs(item.pkg);
            item.smartScore = UsageHelper.computeSmartScore(item, System.currentTimeMillis());
            CategoryWidgetProvider.refreshAll(this);
        } catch (Exception e) {
            toast("열기 실패: " + item.label);
        }
    }

    // ---- Long-press App Context Menu (incl. App Shortcuts, Multi-tag, Reset, Pin, Hide, Uninstall) ----
    private void showAppMenu(AppItem app) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add("열기");
        actions.add(() -> launchApp(app));

        // Android 7.1+ App Shortcuts when launcher host permission is available
        List<ShortcutInfo> shortcuts = queryAppShortcuts(app.pkg);
        if (!shortcuts.isEmpty()) {
            labels.add("앱 바로가기(" + shortcuts.size() + ")");
            actions.add(() -> showShortcutsDialog(app, shortcuts));
        }

        if (!isVirtualTab(currentTab) && app.hasCategory(currentTab)
                && (app.tags.size() > 1 || app.manualLocked)) {
            final String tabToDrop = currentTab;
            labels.add(app.tags.size() > 1
                    ? "「" + tabToDrop + "」에서 제거(나머지 분류 유지)"
                    : "분류 고정 해제(자동 분류로 되돌리기)");
            actions.add(() -> {
                if (app.tags.size() > 1) {
                    prefs.removeTagFromApp(app, tabToDrop);
                } else {
                    prefs.clearManualLock(app.pkg);
                }
                repo.reResolveAllCategories(allApps);
                onDataChanged(true);
                toast("「" + tabToDrop + "」에서 제외: " + app.label);
            });
        }

        labels.add("분류 편집(현재: " + app.formattedTags() + ")");
        actions.add(() -> dialogs.showTagEditor(Collections.singletonList(app), null));

        if (app.manualLocked) {
            labels.add("자동 / AI 분류로 초기화");
            actions.add(() -> {
                prefs.clearManualLock(app.pkg);
                repo.reResolveAllCategories(allApps);
                onDataChanged(true);
                toast("자동 분류로 복원: " + app.label);
            });
        }

        labels.add(app.pinned ? "고정 해제" : "이 앱 고정");
        actions.add(() -> {
            prefs.setPinned(app.pkg, !app.pinned);
            app.pinned = !app.pinned;
            onDataChanged(true);
            toast(app.pinned ? "고정했습니다" : "고정을 해제했습니다");
        });

        labels.add(app.hidden ? "표시 복원" : "이 앱 숨기기");
        actions.add(() -> {
            prefs.setHidden(app.pkg, !app.hidden);
            app.hidden = !app.hidden;
            onDataChanged(true);
            toast(app.hidden ? "「숨긴 앱」으로 이동" : "표시를 복원했습니다");
        });

        labels.add("여러 앱 선택(분류 한꺼번에 바꾸기)");
        actions.add(() -> enterMultiSelect(app));

        labels.add("앱 정보");
        actions.add(() -> {
            Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + app.pkg));
            info.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(info); } catch (Throwable ignored) {}
        });

        labels.add("앱 삭제");
        actions.add(() -> {
            Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg));
            try { startActivity(del); } catch (Throwable e) { toast("삭제를 시작할 수 없습니다"); }
        });

        new AlertDialog.Builder(this, theme.dialogThemeRes())
                .setTitle(app.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private List<ShortcutInfo> queryAppShortcuts(String pkg) {
        try {
            LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la == null || !la.hasShortcutHostPermission()) return Collections.emptyList();
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setPackage(pkg);
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> list = la.getShortcuts(q, Process.myUserHandle());
            return list != null ? list : Collections.emptyList();
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private void showShortcutsDialog(AppItem app, List<ShortcutInfo> shortcuts) {
        String[] names = new String[shortcuts.size()];
        for (int i = 0; i < shortcuts.size(); i++) {
            CharSequence l = shortcuts.get(i).getShortLabel();
            names[i] = l != null ? l.toString() : shortcuts.get(i).getId();
        }
        new AlertDialog.Builder(this, theme.dialogThemeRes())
                .setTitle(app.label + " · 바로가기")
                .setItems(names, (d, which) -> {
                    try {
                        LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
                        if (la != null) {
                            la.startShortcut(shortcuts.get(which), null, null);
                            prefs.recordLaunch(app.pkg);
                        }
                    } catch (Throwable e) {
                        toast("바로가기를 실행할 수 없습니다");
                    }
                })
                .show();
    }

    // ---- AI Mode Picker & Concurrent Streaming Classification ----
    private void showAiModePicker() {
        String base = prefs.getAiBase();
        String model = prefs.getAiModel();
        if (base.isEmpty() || model.isEmpty()) {
            toast("설정에서 인터페이스 주소와 모델을 먼저 입력하세요");
            dialogs.showSettings();
            return;
        }
        if (allApps.isEmpty()) {
            toast("아직 앱 스캔 중입니다. 잠시만 기다려 주세요");
            return;
        }
        int onlyOther = countAiCandidates(AI_MODE_ONLY_OTHER, null);
        int noAi = countAiCandidates(AI_MODE_NO_AI, null);
        int all = countAiCandidates(AI_MODE_ALL, null);
        String provName = AiClient.PROVIDER_NAMES[prefs.getAiProvider()];

        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!isVirtualTab(currentTab)) {
            int curCount = countAiCandidates(AI_MODE_CURRENT_TAB, currentTab);
            if (curCount > 0) {
                final String tabTarget = currentTab;
                labels.add("현재 분류 「" + tabTarget + "」 세분화 재정렬(" + curCount + "개) — 추천");
                actions.add(() -> startAiClassifyForCategory(tabTarget));
            }
        }
        labels.add("기본 분류(도구·시스템) 앱만 빠르게 다듬기(" + onlyOther + "개)");
        actions.add(() -> startAiClassifyMode(AI_MODE_ONLY_OTHER, null));
        labels.add("전체 정밀 재정렬(" + all + "개, 중복 허용, 3개 동시 처리)");
        actions.add(() -> startAiClassifyMode(AI_MODE_ALL, null));
        labels.add("AI를 거치지 않은 앱만(" + noAi + "개, 3개 동시 처리)");
        actions.add(() -> startAiClassifyMode(AI_MODE_NO_AI, null));

        new AlertDialog.Builder(this, theme.dialogThemeRes())
                .setTitle("AI 분류 범위 선택(" + provName + ")")
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .setNeutralButton("설정/연결 테스트", (d, w) -> dialogs.showSettings())
                .setNegativeButton("취소", null)
                .show();
    }

    private int countAiCandidates(int mode, String targetTab) {
        int c = 0;
        for (AppItem a : allApps) {
            if (a.hidden || a.manualLocked) continue;
            if (mode == AI_MODE_ONLY_OTHER) {
                if (!prefs.hasAiCategory(a.pkg) && (RuleEngine.CAT_FALLBACK.equals(a.primaryCategory)
                        || RuleEngine.CAT_SYSTEM_FALLBACK.equals(a.primaryCategory))) c++;
            } else if (mode == AI_MODE_NO_AI) {
                if (!prefs.hasAiCategory(a.pkg)) c++;
            } else if (mode == AI_MODE_CURRENT_TAB) {
                if (targetTab != null && a.hasCategory(targetTab)) c++;
            } else {
                c++;
            }
        }
        return c;
    }

    void startAiClassify(boolean incremental) {
        startAiClassifyMode(incremental ? AI_MODE_ONLY_OTHER : AI_MODE_ALL, null);
    }

    void startAiClassifyForCategory(String category) {
        startAiClassifyMode(AI_MODE_CURRENT_TAB, category);
    }

    void startAiClassifyMode(int mode, String targetTab) {
        String base = prefs.getAiBase();
        String model = prefs.getAiModel();
        String key = prefs.getApiKey();
        if (base.isEmpty() || model.isEmpty()) {
            toast("설정에서 인터페이스 주소와 모델을 먼저 입력하세요");
            dialogs.showSettings();
            return;
        }
        String lowerBase = base.toLowerCase(Locale.ROOT);
        boolean isLocal = lowerBase.contains("127.0.0.1") || lowerBase.contains("localhost");
        if (key.isEmpty() && !isLocal) {
            dialogs.showNoApiKeyGuide();
            return;
        }
        if (allApps.isEmpty()) {
            toast("아직 앱 스캔 중입니다. 잠시만 기다려 주세요");
            return;
        }

        List<AppItem> candidates = new ArrayList<>();
        Map<String, AppItem> appByPkg = new HashMap<>();
        for (AppItem a : allApps) {
            appByPkg.put(a.pkg, a);
            if (a.hidden || a.manualLocked) continue;
            if (mode == AI_MODE_ONLY_OTHER) {
                if (!prefs.hasAiCategory(a.pkg) && (RuleEngine.CAT_FALLBACK.equals(a.primaryCategory)
                        || RuleEngine.CAT_SYSTEM_FALLBACK.equals(a.primaryCategory))) candidates.add(a);
            } else if (mode == AI_MODE_NO_AI) {
                if (!prefs.hasAiCategory(a.pkg)) candidates.add(a);
            } else if (mode == AI_MODE_CURRENT_TAB) {
                if (targetTab != null && a.hasCategory(targetTab)) candidates.add(a);
            } else {
                candidates.add(a);
            }
        }
        if (candidates.isEmpty()) {
            new AlertDialog.Builder(this, theme.dialogThemeRes())
                    .setTitle("현재 범위에는 분류할 앱이 없습니다")
                    .setMessage(mode == AI_MODE_ONLY_OTHER
                            ? "기본 분류(도구·시스템)로만 잡힌 앱 중 아직 AI로 다듬지 않은 앱이 없습니다. 전체 앱에 대해 AI 정밀 다중 태그 재정렬을 실행할까요?"
                            : "처리할 앱이 없습니다(수동 고정 앱은 AI가 덮어쓰지 않음). 전체를 다시 분류할까요?")
                    .setPositiveButton("전체 동시 재정렬", (d, w) -> startAiClassifyMode(AI_MODE_ALL, null))
                    .setNegativeButton("취소", null)
                    .show();
            return;
        }

        final List<List<AppItem>> batches = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i += AI_BATCH_SIZE) {
            batches.add(new ArrayList<>(candidates.subList(i, Math.min(candidates.size(), i + AI_BATCH_SIZE))));
        }
        final int totalBatches = batches.size();
        final List<String> runningCats = new CopyOnWriteArrayList<>(
                prefs.getCategoryOrder(repo.getRuleEngine(), allApps));
        final String instruction = prefs.getAiInstruction();
        final boolean jsonMode = prefs.isAiJsonMode();

        aiClient.resetCancel();

        // Rich live progress view: ProgressBar + live status + elapsed timer
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(16), dp(22), dp(10));

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(totalBatches * 100);
        bar.setProgress(5);
        box.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView progressTv = new TextView(this);
        progressTv.setText("준비 중… 대상 앱 " + candidates.size() + "개, " + totalBatches + "배치"
                + (totalBatches > 1 ? " (첫 배치 분류 후 동시 처리)" : ""));
        progressTv.setTextColor(theme.colorText);
        progressTv.setTextSize(14);
        progressTv.setPadding(0, dp(10), 0, dp(4));
        box.addView(progressTv);

        TextView detailTv = new TextView(this);
        detailTv.setText("모델: " + model + " · 경과 0s");
        detailTv.setTextColor(theme.colorSub);
        detailTv.setTextSize(12);
        box.addView(detailTv);

        AlertDialog progress = new AlertDialog.Builder(this, theme.dialogThemeRes())
                .setTitle("AI 정밀 분류 중")
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("취소", (d, w) -> aiClient.cancelAsync())
                .create();
        progress.show();

        final long startMs = System.currentTimeMillis();
        final AtomicInteger doneBatches = new AtomicInteger(0);
        final AtomicInteger receivedChars = new AtomicInteger(0);
        final AtomicReference<String> lastStatus = new AtomicReference<>("인터페이스 연결 중…");
        final Handler timerHandler = new Handler(Looper.getMainLooper());
        final boolean[] finished = {false};

        final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (finished[0] || !isAlive()) return;
                long secs = (System.currentTimeMillis() - startMs) / 1000L;
                int db = doneBatches.get();
                int rc = receivedChars.get();
                progressTv.setText("완료 " + db + " / " + totalBatches + " 배치 · " + lastStatus.get());
                String extra = rc > 0 ? (" · 수신 " + rc + "자") : "";
                detailTv.setText("모델: " + model + extra + " · 경과 " + secs + "s");
                int pct = Math.min(totalBatches * 100, db * 100 + (rc > 0 ? Math.min(85, rc / 12) : 12));
                bar.setProgress(Math.max(bar.getProgress(), pct));
                timerHandler.postDelayed(this, 800);
            }
        };
        timerHandler.postDelayed(tickRunnable, 400);

        new Thread(() -> {
            Map<String, List<String>> allProposed = new ConcurrentHashMap<>();
            AtomicReference<String> errRef = new AtomicReference<>(null);
            ExecutorService pool = Executors.newFixedThreadPool(Math.min(AI_CONCURRENCY, totalBatches));
            try {
                // Always run Batch 1 first when multiple batches exist so newly coined
                // fine-grained category names propagate cleanly to concurrent batches 2..N.
                int parallelStart = 0;
                if (totalBatches > 1 && !aiClient.isCancelled()) {
                    parallelStart = 1;
                    runSingleAiBatch(0, batches.get(0), base, model, key, runningCats, instruction,
                            jsonMode, allProposed, doneBatches, receivedChars, lastStatus, errRef);
                }

                if (errRef.get() == null && !aiClient.isCancelled() && parallelStart < totalBatches) {
                    List<Future<?>> futures = new ArrayList<>();
                    for (int b = parallelStart; b < totalBatches; b++) {
                        final int idx = b;
                        final List<AppItem> sub = batches.get(b);
                        futures.add(pool.submit(() -> {
                            if (aiClient.isCancelled() || errRef.get() != null) return;
                            runSingleAiBatch(idx, sub, base, model, key, runningCats, instruction,
                                    jsonMode, allProposed, doneBatches, receivedChars, lastStatus, errRef);
                        }));
                    }
                    for (Future<?> f : futures) {
                        try { f.get(); } catch (Exception ignored) {}
                    }
                }
            } finally {
                pool.shutdownNow();
            }

            final String finalErr = errRef.get();
            final boolean wasCancelled = aiClient.isCancelled();
            final Map<String, List<String>> orderedResult = new LinkedHashMap<>();
            for (AppItem a : candidates) {
                List<String> c = allProposed.get(a.pkg);
                if (c != null && !c.isEmpty()) orderedResult.put(a.pkg, c);
            }
            final long elapsed = (System.currentTimeMillis() - startMs) / 1000L;

            runOnUiThread(() -> {
                finished[0] = true;
                timerHandler.removeCallbacksAndMessages(null);
                if (!isAlive()) return;
                try { progress.dismiss(); } catch (Throwable ignored) {}
                if (wasCancelled) {
                    if (!orderedResult.isEmpty()) {
                        dialogs.showAiDiffPreview(orderedResult, appByPkg);
                    } else {
                        toast("취소되었습니다(경과 " + elapsed + "s)");
                    }
                } else if (finalErr != null) {
                    AlertDialog.Builder ab = new AlertDialog.Builder(MainActivity.this, theme.dialogThemeRes())
                            .setTitle("AI 분류가 모두 완료되지 않았습니다(" + elapsed + "s)")
                            .setMessage(finalErr + (orderedResult.isEmpty() ? ""
                                    : "\n\n제안 결과 " + orderedResult.size() + "건이 이미 있습니다. 먼저 미리 볼 수 있습니다."))
                            .setNegativeButton("확인", null);
                    if (!orderedResult.isEmpty()) {
                        ab.setPositiveButton("받은 결과 미리보기", (d, w) -> dialogs.showAiDiffPreview(orderedResult, appByPkg));
                    }
                    ab.show();
                } else {
                    toast("AI 분석 완료, 경과 " + elapsed + "s");
                    dialogs.showAiDiffPreview(orderedResult, appByPkg);
                }
            });
        }, "ai-coordinator").start();
    }

    private void runSingleAiBatch(
            int idx, List<AppItem> sub, String base, String model, String key,
            List<String> runningCats, String instruction, boolean jsonMode,
            Map<String, List<String>> allProposed, AtomicInteger doneBatches,
            AtomicInteger receivedChars, AtomicReference<String> lastStatus,
            AtomicReference<String> errRef
    ) {
        final int[] lastReported = {0};
        try {
            Map<String, List<String>> ruleHints = new HashMap<>();
            RuleEngine re = repo.getRuleEngine();
            for (AppItem a : sub) {
                RuleEngine.ExceptionRule ex = re.matchException(a.label, a.pkg);
                if (ex != null && ex.tags != null && !ex.tags.isEmpty()) {
                    ruleHints.put(a.pkg, ex.tags);
                }
            }
            Map<String, List<String>> map = aiClient.classifyBatch(
                    base, model, key, new ArrayList<>(runningCats), instruction, jsonMode, sub, ruleHints,
                    new AiClient.ProgressListener() {
                        @Override public void onStatus(String status) {
                            lastStatus.set((idx + 1) + "번째 배치: " + status);
                        }
                        @Override public void onCharsReceived(int totalChars) {
                            int delta = totalChars - lastReported[0];
                            if (delta > 0) {
                                lastReported[0] = totalChars;
                                receivedChars.addAndGet(delta);
                                lastStatus.set("분류 결과를 스트리밍으로 수신 중…");
                            }
                        }
                    });
            for (AppItem a : sub) {
                List<String> cats = map.get(a.pkg);
                if (cats != null && !cats.isEmpty()) {
                    List<String> valid = new ArrayList<>();
                    for (String c : cats) {
                        if (RuleEngine.isValidCategory(c) && !valid.contains(c)) {
                            valid.add(c);
                            if (!runningCats.contains(c)) {
                                runningCats.add(c);
                            }
                        }
                    }
                    if (!valid.isEmpty()) {
                        allProposed.put(a.pkg, valid);
                    }
                }
            }
            doneBatches.incrementAndGet();
            lastStatus.set("결과 " + allProposed.size() + "건 수신");
        } catch (Exception e) {
            if (!aiClient.isCancelled()) {
                errRef.compareAndSet(null, e.getMessage());
            }
        }
    }

    // ---- Multi-select Helpers ----
    @Override
    public void enterMultiSelect(AppItem initial) {
        multiSelectMode = true;
        selectedPkgs.clear();
        if (initial != null) selectedPkgs.add(initial.pkg);
        if (selectChip != null) selectChip.setVisibility(View.GONE);
        multiBar.setVisibility(View.VISIBLE);
        refreshList();
    }

    private void exitMultiSelect() {
        if (!multiSelectMode) return;
        multiSelectMode = false;
        selectedPkgs.clear();
        multiBar.setVisibility(View.GONE);
        if (selectChip != null) selectChip.setVisibility(View.VISIBLE);
        refreshList();
    }

    @Override
    public void onBackPressed() {
        if (multiSelectMode) {
            exitMultiSelect();
            return;
        }
        super.onBackPressed();
    }

    private List<AppItem> selectedItems() {
        List<AppItem> out = new ArrayList<>();
        for (AppItem a : allApps) if (selectedPkgs.contains(a.pkg)) out.add(a);
        return out;
    }

    // ---- DialogsController.Host ----
    @Override public ThemeUtils getThemeUtils() { return theme; }
    @Override public PrefsStore getPrefs() { return prefs; }
    @Override public AppRepository getRepo() { return repo; }
    @Override public AiClient getAiClient() { return aiClient; }
    @Override public List<AppItem> getAllApps() { return allApps; }
    @Override public boolean isAlive() { return !isFinishing() && !isDestroyed(); }

    @Override
    public void clearIconCache() {
        repo.clearIconCache();
        if (adapter != null) adapter.invalidateDrawables();
    }

    @Override
    public void onAppearanceChanged() {
        if (prefs.isCustomWallpaperEnabled() && WallpaperBlurHelper.exists(this)) {
            int blurPx = prefs.getBlurRadius();
            if (customWallpaperBmp == null || customWallpaperBlurPx != blurPx) {
                Bitmap cached = WallpaperBlurHelper.loadCachedOnly(this, blurPx);
                if (cached != null) {
                    customWallpaperBmp = cached;
                    customWallpaperBlurPx = blurPx;
                } else {
                    reloadCustomWallpaperAsync(blurPx);
                }
            }
        }
        applyThemeAndStylesInPlace();
        CategoryWidgetProvider.refreshAll(this);
    }

    @Override
    public void onDataChanged(boolean refreshWidgets) {
        buildChips();
        refreshList();
        if (refreshWidgets) CategoryWidgetProvider.refreshAll(this);
    }

    @Override
    public void requestExportDocument() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "SmartAppDrawer-KO-settings-v2.json");
        try { startActivityForResult(intent, REQ_EXPORT_JSON); } catch (Throwable e) { toast("파일 선택기를 열 수 없습니다"); }
    }

    @Override
    public void requestImportDocument() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try { startActivityForResult(intent, REQ_IMPORT_JSON); } catch (Throwable e) { toast("파일 선택기를 열 수 없습니다"); }
    }

    @Override
    public void toggleEdgeService(boolean enable) {
        Intent svc = new Intent(this, EdgeSidebarService.class);
        if (enable && Settings.canDrawOverlays(this)) {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
        } else {
            stopService(svc);
        }
    }

    @Override
    public void triggerAiClassify() {
        startAiClassify(prefs.isAiIncremental());
    }

    @Override
    public void runLocalRuleReclassify() {
        repo.reResolveAllCategories(allApps);
        int matched = 0;
        for (AppItem a : allApps) {
            if (!a.hidden) matched++;
        }
        onDataChanged(true);
        toast("로컬 규칙으로 재분류: " + matched + "개 앱 분류 완료");
    }

    @Override
    public void requestPickCategoryIcon(String catName) {
        pendingIconCatName = catName;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PICK_CAT_ICON);
        } catch (Throwable e) {
            pendingIconCatName = null;
            toast("시스템 갤러리를 열 수 없습니다");
        }
    }

    @Override
    public void requestPickCustomWallpaper() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PICK_WALLPAPER);
        } catch (Throwable e) {
            toast("시스템 갤러리를 열 수 없습니다");
        }
    }

    @Override
    public void clearCustomWallpaper() {
        wallpaperReqGen++;
        prefs.setCustomWallpaperEnabled(false);
        customWallpaperBmp = null;
        customWallpaperBlurPx = -1;
        new Thread(() -> WallpaperBlurHelper.clear(this), "clear-wallpaper").start();
        onAppearanceChanged();
        toast("로컬 흐린 배경 이미지를 지웠습니다");
    }

    private void reloadCustomWallpaperAsync(final int blurPx) {
        final int gen = ++wallpaperReqGen;
        new Thread(() -> {
            Bitmap bmp = WallpaperBlurHelper.loadOrRender(this, blurPx);
            runOnUiThread(() -> {
                if (!isAlive() || gen != wallpaperReqGen || !prefs.isCustomWallpaperEnabled()) return;
                if (bmp != null) {
                    customWallpaperBmp = bmp;
                    customWallpaperBlurPx = blurPx;
                    syncWindowStyle(false);
                } else {
                    prefs.setCustomWallpaperEnabled(false);
                    customWallpaperBmp = null;
                    customWallpaperBlurPx = -1;
                    syncWindowStyle(false);
                }
            });
        }, "render-wallpaper").start();
    }

    private int dp(float v) { return theme.dp(this, v); }
    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }

    // ---- Adapter with ViewHolder, Smartisan tile & exact-px Drawables (zero density scaling bug) ----
    private final class AppAdapter extends BaseAdapter {
        private int themeGen = 1;

        void invalidateDrawables() {
            themeGen++;
        }

        private Drawable createCardBg(boolean selected) {
            boolean smartisan = prefs.getAppCardStyle() == 0;
            int cardAlpha = prefs.getAppCardAlpha();
            boolean glass = prefs.isGlassOn();
            if (isPureWallpaperMode() && !selected) {
                return theme.borderlessRipple(smartisan ? 0f : 10f, MainActivity.this);
            }
            if (smartisan) {
                return theme.smartisanTileDrawable(MainActivity.this, selected, cardAlpha, glass);
            }
            if (selected) {
                return theme.pillDrawable(MainActivity.this,
                        Color.argb(135, Color.red(theme.colorAccentLight),
                                Color.green(theme.colorAccentLight), Color.blue(theme.colorAccentLight)),
                        10f);
            }
            return theme.appCardDrawable(MainActivity.this, glass, cardAlpha, 10f);
        }

        private Drawable createBadgeBg(int mode) {
            return theme.miniBadgeDrawable(MainActivity.this, mode == 3, mode == 2);
        }

        private final class Holder {
            FrameLayout cellRoot;
            LinearLayout content;
            ImageView icon;
            TextView label;
            TextView badge;
            String boundPkg;
            int boundThemeGen = -1;
            boolean boundSelected;
            int boundBadgeMode = -1;
        }

        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder h;
            boolean smartisan = prefs.getAppCardStyle() == 0;
            boolean hideNames = prefs.isHideNames();
            int iconSize = dp(hideNames ? (smartisan ? 50 : 56) : (smartisan ? 44 : 46));
            int padH = dp(smartisan ? 3 : 4);
            int padTop = dp(smartisan ? (hideNames ? 16 : 13) : 10);
            int padBot = dp(smartisan ? (hideNames ? 16 : 11) : 9);

            if (convertView != null && convertView.getTag() instanceof Holder) {
                h = (Holder) convertView.getTag();
            } else {
                h = new Holder();
                FrameLayout cellRoot = new FrameLayout(MainActivity.this);

                LinearLayout content = new LinearLayout(MainActivity.this);
                content.setOrientation(LinearLayout.VERTICAL);
                content.setGravity(Gravity.CENTER);
                content.setPadding(padH, padTop, padH, padBot);

                ImageView iv = new ImageView(MainActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(iconSize, iconSize);
                ivLp.gravity = Gravity.CENTER_HORIZONTAL;
                content.addView(iv, ivLp);

                TextView label = new TextView(MainActivity.this);
                label.setTextSize(smartisan ? 11.2f : 11.5f);
                label.setLetterSpacing(0.01f);
                label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                label.setGravity(Gravity.CENTER);
                label.setSingleLine(true);
                label.setMaxLines(1);
                label.setIncludeFontPadding(false);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setPadding(dp(2), dp(6), dp(2), 0);
                content.addView(label, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                cellRoot.addView(content, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

                // Corner indicator tucked cleanly inside the tile top-right (Smartisan aesthetic)
                TextView badge = new TextView(MainActivity.this);
                badge.setTextSize(8f);
                badge.setGravity(Gravity.CENTER);
                badge.setIncludeFontPadding(false);
                badge.setPadding(dp(3.5f), dp(1.5f), dp(3.5f), dp(1.5f));
                FrameLayout.LayoutParams bFlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.END);
                bFlp.topMargin = dp(4);
                bFlp.rightMargin = dp(4);
                cellRoot.addView(badge, bFlp);

                h.cellRoot = cellRoot;
                h.content = content;
                h.icon = iv;
                h.label = label;
                h.badge = badge;
                cellRoot.setTag(h);
                convertView = cellRoot;
            }

            AppItem item = shown.get(position);
            boolean selected = multiSelectMode && selectedPkgs.contains(item.pkg);

            if (h.boundThemeGen != themeGen || h.boundSelected != selected) {
                h.cellRoot.setBackground(createCardBg(selected));
                h.content.setPadding(padH, padTop, padH, padBot);
                h.cellRoot.setMinimumHeight(dp(hideNames ? (smartisan ? 82 : 76) : (smartisan ? 90 : 86)));
                h.boundSelected = selected;
            }

            ViewGroup.LayoutParams ivLp = h.icon.getLayoutParams();
            if (ivLp.width != iconSize) {
                ivLp.width = iconSize;
                ivLp.height = iconSize;
                h.icon.setLayoutParams(ivLp);
            }

            h.label.setText(item.label);
            if (h.boundThemeGen != themeGen) {
                h.label.setTextSize(smartisan ? 11.2f : 11.5f);
                if (isPureWallpaperMode()) {
                    float dens = getResources().getDisplayMetrics().density;
                    h.label.setTextColor(Color.WHITE);
                    h.label.setShadowLayer(3.8f * dens, 0f, 1.2f * dens, 0xE6000000);
                } else {
                    h.label.setTextColor(theme.colorText);
                    if (prefs.getAppCardAlpha() < 55 && (prefs.isCustomWallpaperEnabled() || prefs.isWallpaperBg() || prefs.getBgAlpha() < 90)) {
                        h.label.setShadowLayer(2.2f, 0f, 1f, theme.night ? 0xAA000000 : 0x66FFFFFF);
                    } else {
                        h.label.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
                    }
                }
            }
            int labelVis = hideNames ? View.GONE : View.VISIBLE;
            if (h.label.getVisibility() != labelVis) {
                h.label.setVisibility(labelVis);
            }
            h.icon.setContentDescription(item.label + ", " + item.formattedTags());

            int badgeMode = selected ? 3 : (item.pinned ? 2 : (item.tags.size() > 1 ? 1 : 0));
            if (badgeMode == 0) {
                if (h.badge.getVisibility() != View.GONE) h.badge.setVisibility(View.GONE);
            } else {
                if (h.badge.getVisibility() != View.VISIBLE) h.badge.setVisibility(View.VISIBLE);
                if (h.boundBadgeMode != badgeMode || h.boundThemeGen != themeGen) {
                    h.badge.setText(badgeMode == 3 ? "✓" : (badgeMode == 2 ? "★" : "••"));
                    h.badge.setTextSize(badgeMode == 3 ? 11f : 8f);
                    h.badge.setPadding(badgeMode == 3 ? dp(4.5f) : dp(3.5f),
                            badgeMode == 3 ? dp(2.5f) : dp(1.5f),
                            badgeMode == 3 ? dp(4.5f) : dp(3.5f),
                            badgeMode == 3 ? dp(2.5f) : dp(1.5f));
                    h.badge.setBackground(createBadgeBg(badgeMode));
                    h.badge.setTextColor(badgeMode == 3 ? Color.WHITE
                            : (badgeMode == 2 ? theme.colorStar : theme.colorAccent));
                }
            }
            boolean themeChanged = (h.boundThemeGen != themeGen);
            h.boundBadgeMode = badgeMode;
            h.boundThemeGen = themeGen;

            // Pure memory check on UI thread; offload Binder IPC + Bitmap decode to background pool
            boolean samePkg = item.pkg.equals(h.boundPkg);
            h.boundPkg = item.pkg;
            Bitmap cached = repo.getCachedIconBitmap(item.pkg);
            if (cached != null) {
                if (!samePkg || themeChanged || h.icon.getDrawable() == null) {
                    h.icon.setImageBitmap(cached);
                }
            } else {
                if (!samePkg || themeChanged) h.icon.setImageDrawable(null);
                final String targetPkg = item.pkg;
                final String targetAct = item.activityName;
                iconExecutor.execute(() -> {
                    final Bitmap bmp = repo.getIconBitmap(targetPkg, targetAct);
                    if (bmp != null) {
                        runOnUiThread(() -> {
                            if (targetPkg.equals(h.boundPkg)) {
                                h.icon.setImageBitmap(bmp);
                            }
                        });
                    }
                });
            }
            return convertView;
        }
    }

    /**
     * Root LinearLayout that guarantees a clean RGBA buffer reset before drawing children
     * in translucent / wallpaper-blur modes. Eliminates OEM/ColorOS triple-buffer scroll ghosting
     * where SRC_OVER translucent tints blend onto previous scroll frames' icons.
     */
    private static final class ClearRootLayout extends LinearLayout {
        private Drawable backdrop;
        private boolean translucentMode;

        ClearRootLayout(android.content.Context ctx) {
            super(ctx);
            setWillNotDraw(false);
        }

        boolean isTranslucentMode() {
            return translucentMode;
        }

        void setBackdrop(Drawable d, boolean translucent) {
            this.backdrop = d;
            this.translucentMode = translucent;
            invalidate();
        }

        private final int[] rootLoc = new int[2];
        private final int[] childLoc = new int[2];

        void paintBackdropInChild(android.graphics.Canvas canvas, View child) {
            if (!translucentMode) return;
            int cw = child.getWidth();
            int ch = child.getHeight();
            if (cw <= 0 || ch <= 0) return;
            // Explicit CLEAR first so Skia/Adreno never culls an alpha=0 drawRect.
            canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR);
            if (backdrop instanceof android.graphics.drawable.ColorDrawable) {
                int c = ((android.graphics.drawable.ColorDrawable) backdrop).getColor();
                if (Color.alpha(c) > 0) {
                    canvas.drawColor(c);
                }
            } else if (backdrop != null) {
                int rw = getWidth();
                int rh = getHeight();
                if (rw > 0 && rh > 0) {
                    getLocationInWindow(rootLoc);
                    child.getLocationInWindow(childLoc);
                    int dx = rootLoc[0] - childLoc[0];
                    int dy = rootLoc[1] - childLoc[1];
                    int save = canvas.save();
                    canvas.translate(dx, dy);
                    backdrop.setBounds(0, 0, rw, rh);
                    backdrop.draw(canvas);
                    canvas.restoreToCount(save);
                }
            }
        }

        @Override
        protected void dispatchDraw(android.graphics.Canvas canvas) {
            if (translucentMode) {
                canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR);
                if (backdrop instanceof android.graphics.drawable.ColorDrawable) {
                    int c = ((android.graphics.drawable.ColorDrawable) backdrop).getColor();
                    if (Color.alpha(c) > 0) {
                        canvas.drawColor(c);
                    }
                } else if (backdrop != null) {
                    backdrop.setBounds(0, 0, getWidth(), getHeight());
                    backdrop.draw(canvas);
                }
            }
            super.dispatchDraw(canvas);
        }
    }

    /**
     * GridView subclass that guarantees its own RenderNode overwrites stale pixels
     * before drawing children in translucent / system-wallpaper modes.
     */
    private static final class ClearGridView extends GridView {
        private ClearRootLayout root;

        ClearGridView(android.content.Context ctx) {
            super(ctx);
        }

        void bindRoot(ClearRootLayout root) {
            this.root = root;
        }

        @Override
        protected void dispatchDraw(android.graphics.Canvas canvas) {
            if (root != null && root.isTranslucentMode()) {
                root.paintBackdropInChild(canvas, this);
            }
            super.dispatchDraw(canvas);
        }
    }
}
