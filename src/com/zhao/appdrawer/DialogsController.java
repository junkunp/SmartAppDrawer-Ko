package com.zhao.appdrawer;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cleanly encapsulates Settings, Category Manager, Custom Rules, AI Diff Preview,
 * Backup/Restore, and App Multi-Tag dialogs using theme-aware AlertDialogs.
 */
final class DialogsController {
    interface Host {
        ThemeUtils getThemeUtils();
        PrefsStore getPrefs();
        AppRepository getRepo();
        AiClient getAiClient();
        List<AppItem> getAllApps();
        boolean isAlive();
        void onAppearanceChanged();
        void onDataChanged(boolean refreshWidgets);
        void requestExportDocument();
        void requestImportDocument();
        void toggleEdgeService(boolean enable);
        void enterMultiSelect(AppItem initial);
        void triggerAiClassify();
        void runLocalRuleReclassify();
        void requestPickCategoryIcon(String catName);
        void requestPickCustomWallpaper();
        void clearCustomWallpaper();
        void clearIconCache();
    }

    private final MainActivity activity;
    private final Host host;

    DialogsController(MainActivity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    private AlertDialog.Builder builder() {
        return new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes());
    }

    private TextView sectionLabel(String text) {
        ThemeUtils th = host.getThemeUtils();
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(th.colorAccent);
        tv.setPadding(0, th.dp(activity, 14), 0, th.dp(activity, 4));
        return tv;
    }

    private TextView subLabel(String text) {
        ThemeUtils th = host.getThemeUtils();
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(th.colorSub);
        tv.setPadding(0, th.dp(activity, 8), 0, th.dp(activity, 2));
        return tv;
    }

    private EditText field(String hint, String value, boolean secret) {
        ThemeUtils th = host.getThemeUtils();
        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setText(value == null ? "" : value);
        et.setSingleLine(true);
        et.setTextSize(14);
        et.setTextColor(th.colorText);
        et.setHintTextColor(th.colorSub);
        if (secret) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        return et;
    }

    private LinearLayout dialogContainer() {
        ThemeUtils th = host.getThemeUtils();
        LinearLayout ll = new LinearLayout(activity);
        ll.setOrientation(LinearLayout.VERTICAL);
        int h = th.dp(activity, 20);
        int v = th.dp(activity, 10);
        ll.setPadding(h, v, h, v);
        return ll;
    }

    // ---- 1. Settings Sheet (delegated to modular SettingsSheetHelper) ----
    void showSettings() {
        SettingsSheetHelper.showSettingsSheet(activity, host, this);
    }

    // ---- 2. Overflow / More Tools Sheet (delegated to modular SettingsSheetHelper) ----
    void showMoreMenu() {
        SettingsSheetHelper.showMoreMenuSheet(activity, host, this);
    }

    // ---- 2b. Optional Sponsor / Donation Dialog ----
    void showSponsorDialog() {
        ThemeUtils th = host.getThemeUtils();
        LinearLayout box = dialogContainer();

        TextView note = new TextView(activity);
        note.setText(activity.getString(R.string.sponsor_note));
        note.setTextSize(13.5f);
        note.setTextColor(th.colorText);
        note.setLineSpacing(th.dp(activity, 2), 1.15f);
        note.setPadding(0, 0, 0, th.dp(activity, 12));
        box.addView(note);

        int count = 0;
        int wechatQr = activity.getResources().getIdentifier("qr_wechat", "drawable", activity.getPackageName());
        if (wechatQr != 0) {
            box.addView(actionButton("원작자 위챗 후원 QR 열기", v -> showQrDialog("위챗 후원(원작자)", wechatQr)));
            count++;
        }
        int alipayQr = activity.getResources().getIdentifier("qr_alipay", "drawable", activity.getPackageName());
        if (alipayQr != 0) {
            box.addView(actionButton("원작자 알리페이 후원 QR 열기", v -> showQrDialog("알리페이 후원(원작자)", alipayQr)));
            count++;
        }
        String sponsorGithub = activity.getString(R.string.sponsor_github_url);
        String sponsorLabel = sponsorGithub.contains("github.com/sponsors") ? "GitHub Sponsors" : "원작자 GitHub 후원 페이지";
        count += addSponsorLinkButton(box, sponsorLabel, sponsorGithub);
        count += addSponsorLinkButton(box, "Afdian 후원", activity.getString(R.string.sponsor_afdian_url));
        count += addSponsorLinkButton(box, "Buy Me a Coffee", activity.getString(R.string.sponsor_coffee_url));
        count += addSponsorLinkButton(box, "GitHub 저장소에서 Star 누르기", activity.getString(R.string.github_repo_url));

        if (count == 0) {
            TextView hint = new TextView(activity);
            hint.setText("후원 링크가 설정되지 않은 빌드입니다.\n\nres/values/strings.xml에 GitHub / Afdian / Buy Me a Coffee 링크를 채우면 이 화면에 후원 버튼이 표시됩니다.\n(비워 두면 잘못된 링크는 표시되지 않습니다.)");
            hint.setTextSize(12.5f);
            hint.setTextColor(th.colorSub);
            hint.setLineSpacing(th.dp(activity, 2), 1.12f);
            box.addView(hint);
        }

        ScrollView sv = new ScrollView(activity);
        sv.addView(box);
        builder().setTitle("원작자 후원하기")
                .setView(sv)
                .setPositiveButton("확인", null)
                .show();
    }

    private TextView presetChip(String text) {
        ThemeUtils th = host.getThemeUtils();
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(th.dp(activity, 8), th.dp(activity, 8), th.dp(activity, 8), th.dp(activity, 8));
        return tv;
    }

    private LinearLayout.LayoutParams presetChipLp(ThemeUtils th, boolean trailingGap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (trailingGap) lp.rightMargin = th.dp(activity, 6);
        return lp;
    }

    private void stylePresetChip(TextView chip, boolean active, ThemeUtils th) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(th.dp(activity, 999f));
        if (active) {
            bg.setColor(Color.argb(th.night ? 70 : 28, 26, 115, 232));
            bg.setStroke(Math.max(1, th.dp(activity, 1.4f)), th.colorAccent);
            chip.setTextColor(th.night ? Color.parseColor("#93C5FD") : th.colorAccent);
        } else {
            bg.setColor(th.night ? Color.argb(30, 255, 255, 255) : Color.argb(14, 15, 23, 42));
            bg.setStroke(Math.max(1, th.dp(activity, 0.8f)), th.night ? 0x26FFFFFF : 0x1A0F172A);
            chip.setTextColor(th.colorSub);
        }
        chip.setBackground(bg);
    }

    private Button actionButton(String text, View.OnClickListener listener) {
        ThemeUtils th = host.getThemeUtils();
        Button b = new Button(activity);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(th.colorText);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = th.dp(activity, 8);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private int addSponsorLinkButton(LinearLayout box, String label, String rawUrl) {
        String url = rawUrl == null ? "" : rawUrl.trim();
        if (!url.startsWith("https://") && !url.startsWith("http://")) return 0;
        box.addView(actionButton(label, v -> openExternalUrl(url)));
        return 1;
    }

    private void showQrDialog(String title, int drawableResId) {
        ThemeUtils th = host.getThemeUtils();
        LinearLayout box = dialogContainer();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        android.widget.ImageView iv = new android.widget.ImageView(activity);
        iv.setImageResource(drawableResId);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        int width = th.dp(activity, 250);
        box.addView(iv, new LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView tip = subLabel("스크린샷을 찍어 해당 앱에서 스캔해 주세요. 감사합니다!");
        tip.setGravity(Gravity.CENTER);
        box.addView(tip);
        ScrollView sv = new ScrollView(activity);
        sv.addView(box);
        builder().setTitle(title)
                .setView(sv)
                .setPositiveButton("닫기", null)
                .show();
    }

    void openExternalUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Throwable e) {
            toast("링크를 열 수 없습니다: " + url);
        }
    }

    // ---- 2.5 No-Key Friendly Fallback & Free Key Guide ----
    void showNoApiKeyGuide() {
        builder().setTitle("API Key 없이도 무료로 사용 가능")
                .setMessage("앱에 내장된 오프라인 규칙(흔한 앱 500개 이상 커버)이 있어 Key를 넣지 않아도 대부분 자동 분류됩니다.\n\n"
                        + "남은 앱까지 AI로 세밀한 다중 태그 분류를 원하면:\n"
                        + "• 무료 API Key를 바로 발급받으세요(SiliconFlow / ModelScope / Gemini, 1분이면 충분)\n"
                        + "• 또는 「로컬 규칙으로 재분류」를 눌러 바로 갱신")
                .setPositiveButton("무료 Key 받기", (d, w) -> showFreeKeyProvidersDialog())
                .setNeutralButton("로컬 규칙으로 재분류", (d, w) -> host.runLocalRuleReclassify())
                .setNegativeButton("Key 입력하러 가기", (d, w) -> showSettings())
                .show();
    }

    void showFreeKeyProvidersDialog() {
        ThemeUtils th = host.getThemeUtils();
        LinearLayout box = dialogContainer();

        TextView intro = new TextView(activity);
        intro.setText("아래 서비스는 모두 무료 한도를 제공합니다. 공식 사이트에서 Key를 발급받거나, 원클릭으로 프리셋을 적용하세요:");
        intro.setTextSize(13f);
        intro.setTextColor(th.colorText);
        intro.setPadding(0, 0, 0, th.dp(activity, 10));
        box.addView(intro);

        addFreeProviderCard(box,
                "1. SiliconFlow(실리콘플로우)",
                "가입 시 무료 체험 한도 제공, 7B/8B 모델 상시 무료, 응답이 빠릅니다.",
                3, "https://cloud.siliconflow.cn/");
        addFreeProviderCard(box,
                "2. ModelScope(모델스코프)",
                "계정 연동 시 매일 무료 API 호출 한도 제공, 별도 네트워크 없이 연결됩니다.",
                4, "https://modelscope.cn/my/myaccesstoken");
        addFreeProviderCard(box,
                "3. Google Gemini(AI Studio)",
                "공식 무료 한도 티어(gemini-3.1-flash-lite) 제공.",
                0, "https://aistudio.google.com/apikey");
        addFreeProviderCard(box,
                "4. 로컬 Ollama(Key 불필요)",
                "같은 네트워크의 PC에서 로컬 모델을 호출. 비용 0원, 데이터 외부 전송 없음.",
                5, "https://ollama.com/");

        ScrollView sv = new ScrollView(activity);
        sv.addView(box);
        builder().setTitle("1분 만에 무료 API Key 받기")
                .setView(sv)
                .setPositiveButton("닫기", null)
                .show();
    }

    private void addFreeProviderCard(LinearLayout parent, String title, String desc, int providerIdx, String url) {
        ThemeUtils th = host.getThemeUtils();
        PrefsStore prefs = host.getPrefs();
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(th.dp(activity, 12), th.dp(activity, 10), th.dp(activity, 12), th.dp(activity, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(th.dp(activity, 12f));
        bg.setColor(th.night ? Color.argb(36, 255, 255, 255) : Color.argb(14, 15, 23, 42));
        bg.setStroke(Math.max(1, th.dp(activity, 0.8f)), th.night ? 0x26FFFFFF : 0x1A0F172A);
        card.setBackground(bg);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTextColor(th.colorText);
        card.addView(tvTitle);

        TextView tvDesc = new TextView(activity);
        tvDesc.setText(desc);
        tvDesc.setTextSize(12f);
        tvDesc.setTextColor(th.colorSub);
        tvDesc.setPadding(0, th.dp(activity, 3), 0, th.dp(activity, 8));
        card.addView(tvDesc);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button openBtn = new Button(activity);
        openBtn.setText("공식 사이트에서 Key 받기");
        openBtn.setAllCaps(false);
        openBtn.setOnClickListener(v -> openExternalUrl(url));
        row.addView(openBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button pickBtn = new Button(activity);
        pickBtn.setText("이 프리셋 사용");
        pickBtn.setAllCaps(false);
        pickBtn.setTextColor(th.colorAccent);
        pickBtn.setOnClickListener(v -> {
            prefs.saveAiConfig(
                    providerIdx,
                    AiClient.PROVIDER_BASES[providerIdx],
                    AiClient.PROVIDER_MODELS[providerIdx],
                    prefs.getApiKey(),
                    prefs.getAiInstruction(),
                    prefs.isAiJsonMode(),
                    prefs.isAiIncremental());
            toast("전환됨: " + AiClient.PROVIDER_NAMES[providerIdx]);
            showSettings();
        });
        row.addView(pickBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = th.dp(activity, 8);
        parent.addView(card, lp);
    }

    // ---- 2.6 Onboarding, Illustrated Guide & Update Checker ----
    void showGuideChooser() {
        String[] items = {
                "4단계 새내기 안내 보기(앱 내 요약)",
                "온라인 사용 안내 보기(README)"
        };
        builder().setTitle("사용 안내")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        showOnboardingGuide(true);
                    } else {
                        String repo = activity.getString(R.string.github_repo_url).trim();
                        if (repo.isEmpty()) repo = "https://github.com/junkunp/SmartAppDrawer-KO";
                        openExternalUrl(repo + "/blob/main/README.md");
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    void showOnboardingGuide(boolean replay) {
        OnboardingSheetHelper.show(activity, host, this, replay);
    }

    void checkForUpdates() {
        String repo = activity.getString(R.string.github_repo_url).trim();
        if (repo.isEmpty()) repo = "https://github.com/junkunp/SmartAppDrawer-KO";
        final String releasesPage = repo + "/releases";
        final String currentVer = getAppVersionName();

        AlertDialog loading = builder().setTitle("업데이트 확인")
                .setMessage("GitHub에 연결해 최신 버전을 확인하는 중…")
                .setNegativeButton("취소", null)
                .show();

        new Thread(() -> {
            String apiUrl = "https://api.github.com/repos/junkunp/SmartAppDrawer-KO/releases/latest";
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "SmartAppDrawer/" + currentVer);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new RuntimeException("HTTP " + code);
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONObject obj = new JSONObject(sb.toString());
                String tag = obj.optString("tag_name", "").trim();
                String htmlUrl = obj.optString("html_url", releasesPage);
                String body = obj.optString("body", "").trim();
                String apkUrl = "";
                JSONArray assets = obj.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a != null && a.optString("name", "").endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                final String finalTag = tag;
                final String finalDownload = apkUrl.isEmpty() ? htmlUrl : apkUrl;
                final String finalPage = htmlUrl;
                final String shortNotes = body.length() > 360 ? body.substring(0, 360) + "…" : body;
                final boolean newer = isNewerVersion(tag, currentVer);

                activity.runOnUiThread(() -> {
                    if (!host.isAlive() || !loading.isShowing()) return;
                    loading.dismiss();
                    if (newer) {
                        builder().setTitle("새 버전 발견: " + finalTag)
                                .setMessage("현재 버전: v" + currentVer + "\n최신 버전: " + finalTag
                                        + (shortNotes.isEmpty() ? "" : "\n\n업데이트 내용:\n" + shortNotes))
                                .setPositiveButton("다운로드하러 가기", (d, w) -> openExternalUrl(finalDownload))
                                .setNeutralButton("릴리스 페이지 보기", (d, w) -> openExternalUrl(finalPage))
                                .setNegativeButton("나중에", null)
                                .show();
                    } else {
                        builder().setTitle("최신 버전입니다")
                                .setMessage("현재 버전 v" + currentVer + "이(가) 최신입니다(GitHub 최신: " + finalTag + ").")
                                .setNeutralButton("Releases 페이지 열기", (d, w) -> openExternalUrl(finalPage))
                                .setPositiveButton("확인", null)
                                .show();
                    }
                });
            } catch (Throwable e) {
                activity.runOnUiThread(() -> {
                    if (!host.isAlive() || !loading.isShowing()) return;
                    loading.dismiss();
                    builder().setTitle("업데이트 확인 실패")
                            .setMessage("GitHub에 연결할 수 없습니다(" + e.getMessage() + ").\n브라우저에서 Releases 페이지를 직접 열어 최신 설치 파일을 확인할 수 있습니다.")
                            .setPositiveButton("Releases 페이지 열기", (d, w) -> openExternalUrl(releasesPage))
                            .setNegativeButton("닫기", null)
                            .show();
                });
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Throwable ignored) {}
                }
            }
        }, "check-update").start();
    }

    private static boolean isNewerVersion(String remoteTag, String localVer) {
        String r = remoteTag == null ? "" : remoteTag.replaceFirst("^[vV]", "").trim();
        String l = localVer == null ? "" : localVer.replaceFirst("^[vV]", "").trim();
        if (r.isEmpty()) return false;
        String[] rp = r.split("\\.");
        String[] lp = l.split("\\.");
        int len = Math.max(rp.length, lp.length);
        for (int i = 0; i < len; i++) {
            int rv = i < rp.length ? parseIntSafe(rp[i]) : 0;
            int lv = i < lp.length ? parseIntSafe(lp[i]) : 0;
            if (rv != lv) return rv > lv;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
        } catch (Throwable e) {
            return 0;
        }
    }

    private String getAppVersionName() {
        try {
            return activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (Throwable e) {
            return "2.1.6";
        }
    }

    // ---- 3. App Multi-Tag Picker ----
    void showTagEditor(List<AppItem> targets, Runnable onDone) {
        if (targets == null || targets.isEmpty()) return;
        PrefsStore prefs = host.getPrefs();
        List<String> allCats = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());
        allCats.remove(RuleEngine.TAB_ALL);
        allCats.remove(RuleEngine.TAB_COMMON);
        allCats.remove(RuleEngine.TAB_RECENT);
        allCats.remove(RuleEngine.TAB_HIDDEN);

        boolean[] checked = new boolean[allCats.size()];
        if (targets.size() == 1) {
            AppItem single = targets.get(0);
            for (int i = 0; i < allCats.size(); i++) {
                checked[i] = single.hasCategory(allCats.get(i));
            }
        }
        String title = targets.size() == 1
                ? "「" + targets.get(0).label + "」 분류 편집(복수 선택 가능)"
                : "선택한 앱 " + targets.size() + "개의 분류 지정";

        builder().setTitle(title)
                .setMultiChoiceItems(allCats.toArray(new String[0]), checked, (d, which, isC) -> checked[which] = isC)
                .setNeutralButton("＋ 새 분류", (d, w) -> promptNewCategory(name -> {
                    prefs.unDismissCategory(name);
                    List<String> order = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());
                    if (!order.contains(name)) {
                        order.add(name);
                        prefs.saveCategoryOrder(order);
                    }
                    for (AppItem a : targets) {
                        Set<String> next = new LinkedHashSet<>(a.tags);
                        if (next.size() == 1 && next.contains(RuleEngine.CAT_FALLBACK)) next.clear();
                        next.add(name);
                        prefs.setManualTags(a.pkg, new ArrayList<>(next));
                    }
                    host.getRepo().reResolveAllCategories(host.getAllApps());
                    host.onDataChanged(true);
                    toast("「" + name + "」에 추가했습니다");
                    if (onDone != null) onDone.run();
                }))
                .setPositiveButton("저장", (d, w) -> {
                    List<String> chosen = new ArrayList<>();
                    for (int i = 0; i < allCats.size(); i++) {
                        if (checked[i]) chosen.add(allCats.get(i));
                    }
                    if (chosen.isEmpty()) chosen.add(RuleEngine.CAT_FALLBACK);
                    for (AppItem a : targets) {
                        prefs.setManualTags(a.pkg, chosen);
                    }
                    host.getRepo().reResolveAllCategories(host.getAllApps());
                    host.onDataChanged(true);
                    toast(targets.size() == 1
                            ? targets.get(0).label + " → " + String.join(" · ", chosen)
                            : "앱 " + targets.size() + "개를 업데이트했습니다");
                    if (onDone != null) onDone.run();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    // ---- 3b. Single-tap Category Picker for batch move (multi-select) ----
    void showBatchCategoryPicker(List<AppItem> targets, Runnable onDone) {
        if (targets == null || targets.isEmpty()) return;
        PrefsStore prefs = host.getPrefs();
        List<String> allCats = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());
        allCats.remove(RuleEngine.TAB_ALL);
        allCats.remove(RuleEngine.TAB_COMMON);
        allCats.remove(RuleEngine.TAB_RECENT);
        allCats.remove(RuleEngine.TAB_HIDDEN);
        if (allCats.isEmpty()) allCats.add(RuleEngine.CAT_FALLBACK);

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String c : allCats) counts.put(c, 0);
        for (AppItem a : host.getAllApps()) {
            if (a.hidden) continue;
            for (String t : a.tags) {
                Integer cur = counts.get(t);
                if (cur != null) counts.put(t, cur + 1);
            }
        }
        String[] items = new String[allCats.size()];
        for (int i = 0; i < allCats.size(); i++) {
            String c = allCats.get(i);
            items[i] = c + "  (" + counts.get(c) + "개)";
        }
        String title = targets.size() + "개 앱을 어디로 이동할까요?";
        builder().setTitle(title)
                .setItems(items, (d, which) -> applyBatchCategoryMove(targets, allCats.get(which), onDone))
                .setNeutralButton("＋ 새 분류", (d, w) -> promptNewCategory(name -> {
                    prefs.unDismissCategory(name);
                    List<String> order = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());
                    if (!order.contains(name)) {
                        order.add(name);
                        prefs.saveCategoryOrder(order);
                    }
                    applyBatchCategoryMove(targets, name, onDone);
                }))
                .setNegativeButton("취소", null)
                .show();
    }

    private void applyBatchCategoryMove(List<AppItem> targets, String category, Runnable onDone) {
        PrefsStore prefs = host.getPrefs();
        String norm = RuleEngine.normalizeCategory(category);
        if (norm == null || !RuleEngine.isValidCategory(norm)) {
            toast("옮길 수 없는 분류입니다");
            return;
        }
        List<String> pkgs = new ArrayList<>();
        for (AppItem a : targets) pkgs.add(a.pkg);
        Map<String, List<String>> assignments = RuleEngine.buildBatchCategoryAssignments(pkgs, norm);
        if (assignments.isEmpty()) {
            toast("옮길 앱이 없습니다");
            return;
        }
        prefs.unDismissCategory(norm);
        for (Map.Entry<String, List<String>> e : assignments.entrySet()) {
            prefs.setManualTags(e.getKey(), e.getValue());
        }
        host.getRepo().reResolveAllCategories(host.getAllApps());
        host.onDataChanged(true);
        toast(RuleEngine.formatBatchCategoryMoveToast(assignments.size(), norm));
        if (onDone != null) onDone.run();
    }

    // ---- 4. Category Manager ----
    void showCategoryManager() {
        PrefsStore prefs = host.getPrefs();
        List<String> order = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());
        String[] items = new String[order.size() + 1];
        for (int i = 0; i < order.size(); i++) {
            String cat = order.get(i);
            int count = 0;
            for (AppItem a : host.getAllApps()) {
                if (!a.hidden && a.hasCategory(cat)) count++;
            }
            items[i] = cat + "（" + count + "）";
        }
        items[order.size()] = "＋ 새 분류…";

        builder().setTitle("분류 관리")
                .setItems(items, (d, which) -> {
                    if (which == order.size()) {
                        promptNewCategory(name -> {
                            prefs.unDismissCategory(name);
                            if (!order.contains(name)) order.add(name);
                            prefs.saveCategoryOrder(order);
                            host.onDataChanged(true);
                            toast("새 분류를 만들었습니다: " + name);
                            showCategoryManager();
                        });
                    } else {
                        showSingleCategoryActions(order, which);
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    void showSingleCategoryActionsByName(String cat) {
        if (cat == null) return;
        PrefsStore prefs = host.getPrefs();
        List<String> order = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());
        int idx = order.indexOf(cat);
        if (idx < 0) {
            order.add(cat);
            idx = order.size() - 1;
        }
        showSingleCategoryActions(order, idx);
    }

    private void showSingleCategoryActions(List<String> order, int index) {
        String cat = order.get(index);
        PrefsStore prefs = host.getPrefs();
        int count = 0;
        for (AppItem a : host.getAllApps()) {
            if (!a.hidden && a.hasCategory(cat)) count++;
        }
        List<String> opts = new ArrayList<>();
        boolean fixedFallback = RuleEngine.CAT_FALLBACK.equals(cat)
                || RuleEngine.CAT_SYSTEM_FALLBACK.equals(cat);
        opts.add("분류 아이콘 설정(내장 / 갤러리 이미지)");
        if (count > 0 && !fixedFallback) opts.add("AI로 이 분류 세분화 재정렬(" + count + "개)");
        if (!fixedFallback) {
            opts.add("분류 삭제(중복 항목은 태그만 제거, 나머지는 「도구」로)");
            opts.add("이름 변경");
            opts.add("다른 분류로 병합…");
        }
        if (index > 0) opts.add("위로 한 칸");
        if (index < order.size() - 1) opts.add("아래로 한 칸");

        builder().setTitle("「" + cat + "」 관리(" + count + ")")
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String pick = opts.get(which);
                    if (pick.startsWith("분류 아이콘 설정")) {
                        showCategoryIconPicker(cat);
                    } else if (pick.startsWith("AI로 이 분류 세분화")) {
                        activity.startAiClassifyForCategory(cat);
                    } else if (pick.startsWith("분류 삭제")) {
                        int n = prefs.dissolveCategory(cat, host.getRepo().getRuleEngine(), host.getAllApps());
                        host.getRepo().reResolveAllCategories(host.getAllApps());
                        host.onDataChanged(true);
                        toast("「" + cat + "」 삭제됨(앱 " + n + "개 관련, 중복 항목은 원래 분류 유지)");
                    } else if ("이름 변경".equals(pick)) {
                        EditText et = field("새 이름(1~12글자)", cat, false);
                        builder().setTitle("「" + cat + "」 이름 변경")
                                .setView(et)
                                .setPositiveButton("저장", (d2, w2) -> {
                                    String nn = et.getText().toString().trim();
                                    if (!RuleEngine.isValidCategory(nn)) {
                                        toast("이름은 1~12글자여야 하며 예약된 이름은 쓸 수 없습니다");
                                        return;
                                    }
                                    prefs.renameCategory(cat, nn, host.getRepo().getRuleEngine(), host.getAllApps());
                                    host.getRepo().reResolveAllCategories(host.getAllApps());
                                    host.onDataChanged(true);
                                    toast("이름을 변경했습니다: " + nn);
                                })
                                .setNegativeButton("취소", null)
                                .show();
                    } else if ("다른 분류로 병합…".equals(pick)) {
                        List<String> targets = new ArrayList<>(order);
                        targets.remove(cat);
                        if (targets.isEmpty()) targets.add(RuleEngine.CAT_FALLBACK);
                        builder().setTitle("「" + cat + "」의 앱을 이동할 분류:")
                                .setItems(targets.toArray(new String[0]), (d2, w2) -> {
                                    String target = targets.get(w2);
                                    prefs.deleteOrMergeCategory(cat, target, host.getRepo().getRuleEngine(), host.getAllApps());
                                    host.getRepo().reResolveAllCategories(host.getAllApps());
                                    host.onDataChanged(true);
                                    toast("병합 완료: " + target);
                                })
                                .setNegativeButton("취소", null)
                                .show();
                    } else if ("위로 한 칸".equals(pick)) {
                        Collections.swap(order, index, index - 1);
                        prefs.saveCategoryOrder(order);
                        host.onDataChanged(false);
                        showCategoryManager();
                    } else if ("아래로 한 칸".equals(pick)) {
                        Collections.swap(order, index, index + 1);
                        prefs.saveCategoryOrder(order);
                        host.onDataChanged(false);
                        showCategoryManager();
                    }
                })
                .setNegativeButton("뒤로", (d, w) -> showCategoryManager())
                .show();
    }

    void showCategoryIconPicker(String catName) {
        ThemeUtils th = host.getThemeUtils();
        PrefsStore prefs = host.getPrefs();
        LinearLayout box = dialogContainer();

        String curSpec = prefs.getCategoryIconSpec(catName);
        String activeVec = curSpec.startsWith(CategoryIcons.PREFIX_VEC)
                ? curSpec.substring(CategoryIcons.PREFIX_VEC.length())
                : (curSpec.isEmpty() ? CategoryIcons.defaultVecForCategory(catName) : "");

        // Current preview row
        LinearLayout prevRow = new LinearLayout(activity);
        prevRow.setOrientation(LinearLayout.HORIZONTAL);
        prevRow.setGravity(Gravity.CENTER_VERTICAL);
        prevRow.setPadding(0, 0, 0, th.dp(activity, 10));
        android.widget.ImageView prevIv = new android.widget.ImageView(activity);
        prevIv.setImageDrawable(CategoryIcons.loadDrawable(activity, curSpec, catName, th.colorAccent));
        prevRow.addView(prevIv, new LinearLayout.LayoutParams(th.dp(activity, 36), th.dp(activity, 36)));
        TextView prevTxt = new TextView(activity);
        prevTxt.setText("현재 「" + catName + "」 아이콘(아래 아이콘을 탭하면 변경)");
        prevTxt.setTextSize(13f);
        prevTxt.setTextColor(th.colorSub);
        prevTxt.setPadding(th.dp(activity, 12), 0, 0, 0);
        prevRow.addView(prevTxt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(prevRow);

        final AlertDialog[] dlgRef = new AlertDialog[1];

        // 4-column built-in vector icon grid
        int cols = 4;
        int total = CategoryIcons.BUILTIN_NAMES.length;
        for (int r = 0; r < total; r += cols) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = th.dp(activity, 6);

            for (int c = 0; c < cols; c++) {
                int idx = r + c;
                if (idx >= total) {
                    row.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));
                    continue;
                }
                final String vecName = CategoryIcons.BUILTIN_NAMES[idx];
                final String label = CategoryIcons.BUILTIN_LABELS[idx];
                boolean isSel = vecName.equals(activeVec);

                LinearLayout tile = new LinearLayout(activity);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setPadding(th.dp(activity, 4), th.dp(activity, 8), th.dp(activity, 4), th.dp(activity, 8));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(th.dp(activity, 12f));
                if (isSel) {
                    bg.setColor(Color.argb(th.night ? 70 : 28, 26, 115, 232));
                    bg.setStroke(Math.max(1, th.dp(activity, 1.5f)), th.colorAccent);
                } else {
                    bg.setColor(th.night ? Color.argb(26, 255, 255, 255) : Color.argb(12, 15, 23, 42));
                }
                tile.setBackground(bg);

                android.widget.ImageView iv = new android.widget.ImageView(activity);
                iv.setImageDrawable(CategoryIcons.loadDrawable(
                        activity, CategoryIcons.PREFIX_VEC + vecName, catName,
                        isSel ? th.colorAccent : th.colorText));
                tile.addView(iv, new LinearLayout.LayoutParams(th.dp(activity, 24), th.dp(activity, 24)));

                TextView tv = new TextView(activity);
                tv.setText(label);
                tv.setTextSize(10.5f);
                tv.setSingleLine(true);
                tv.setGravity(Gravity.CENTER);
                tv.setTextColor(isSel ? th.colorAccent : th.colorSub);
                LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                tvLp.topMargin = th.dp(activity, 4);
                tile.addView(tv, tvLp);

                tile.setOnClickListener(v -> {
                    prefs.setCategoryIconSpec(catName, CategoryIcons.PREFIX_VEC + vecName);
                    if (prefs.getTabDisplayMode() == 0) {
                        prefs.setTabDisplayMode(1);
                    }
                    host.onDataChanged(false);
                    toast("「" + catName + "」 아이콘을 " + label + "(으)로 설정했습니다");
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                });

                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (c < cols - 1) tLp.rightMargin = th.dp(activity, 6);
                row.addView(tile, tLp);
            }
            box.addView(row, rLp);
        }

        ScrollView sv = new ScrollView(activity);
        sv.addView(box);
        dlgRef[0] = builder().setTitle("「" + catName + "」 아이콘 설정")
                .setView(sv)
                .setPositiveButton("갤러리에서 이미지 선택", (d, w) -> {
                    if (prefs.getTabDisplayMode() == 0) {
                        prefs.setTabDisplayMode(1);
                    }
                    host.requestPickCategoryIcon(catName);
                })
                .setNeutralButton("기본값 복원", (d, w) -> {
                    prefs.setCategoryIconSpec(catName, "");
                    host.onDataChanged(false);
                    toast("「" + catName + "」 기본 아이콘으로 복원했습니다");
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    interface NameCallback { void onName(String name); }

    private void promptNewCategory(NameCallback cb) {
        EditText et = field("분류 이름(1~12글자)", "", false);
        builder().setTitle("새 분류 만들기")
                .setView(et)
                .setPositiveButton("저장", (d, w) -> {
                    String name = RuleEngine.normalizeCategory(et.getText().toString().trim());
                    if (!RuleEngine.isValidCategory(name)) {
                        toast("이름은 1~12글자여야 하며 전체/자주 쓰는 앱/최근/숨긴 앱은 쓸 수 없습니다");
                        return;
                    }
                    cb.onName(name);
                })
                .setNegativeButton("취소", null)
                .show();
    }

    // ---- 5. Custom Local Keyword Rules ----
    void showCustomRulesDialog() {
        PrefsStore prefs = host.getPrefs();
        Map<String, String> rules = new LinkedHashMap<>(prefs.getCustomRules());
        List<String> keys = new ArrayList<>(rules.keySet());
        String[] items = new String[keys.size() + 1];
        for (int i = 0; i < keys.size(); i++) {
            String k = keys.get(i);
            items[i] = "「" + k + "」 → " + rules.get(k);
        }
        items[keys.size()] = "＋ 새 키워드 규칙 추가…";

        builder().setTitle("사용자 지정 로컬 규칙(내장 규칙보다 우선)")
                .setItems(items, (d, which) -> {
                    if (which == keys.size()) {
                        LinearLayout box = dialogContainer();
                        box.addView(subLabel("앱 이름 또는 패키지명에 포함할 키워드"));
                        EditText kwEt = field("예: 카카오 / lab / bank", "", false);
                        box.addView(kwEt);
                        box.addView(subLabel("자동으로 넣을 분류"));
                        EditText catEt = field("예: 연구도구 / 금융·은행", "", false);
                        box.addView(catEt);
                        builder().setTitle("로컬 규칙 추가")
                                .setView(box)
                                .setPositiveButton("추가", (d2, w2) -> {
                                    String kw = kwEt.getText().toString().trim();
                                    String cat = RuleEngine.normalizeCategory(catEt.getText().toString().trim());
                                    if (kw.isEmpty() || !RuleEngine.isValidCategory(cat)) {
                                        toast("올바른 키워드와 1~12글자 분류명을 입력하세요");
                                        return;
                                    }
                                    rules.put(kw, cat);
                                    prefs.saveCustomRules(rules);
                                    host.getRepo().reResolveAllCategories(host.getAllApps());
                                    host.onDataChanged(true);
                                    toast("규칙을 추가했습니다");
                                })
                                .setNegativeButton("취소", null)
                                .show();
                    } else {
                        String rmKey = keys.get(which);
                        builder().setTitle("규칙 삭제")
                                .setMessage("「" + rmKey + " → " + rules.get(rmKey) + "」 규칙을 삭제할까요?")
                                .setPositiveButton("삭제", (d2, w2) -> {
                                    rules.remove(rmKey);
                                    prefs.saveCustomRules(rules);
                                    host.getRepo().reResolveAllCategories(host.getAllApps());
                                    host.onDataChanged(true);
                                    toast("삭제되었습니다");
                                })
                                .setNegativeButton("취소", null)
                                .show();
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    // ---- 6. AI Diff Preview & Selective Multi-Tag Apply ----
    void showAiDiffPreview(Map<String, List<String>> proposed, Map<String, AppItem> appByPkg) {
        if (!host.isAlive()) return;
        PrefsStore prefs = host.getPrefs();
        List<String> existingCats = prefs.getCategoryOrder(host.getRepo().getRuleEngine(), host.getAllApps());

        List<String> pkgs = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        Set<String> newCats = new LinkedHashSet<>();
        int multiCount = 0;

        for (Map.Entry<String, List<String>> e : proposed.entrySet()) {
            AppItem item = appByPkg.get(e.getKey());
            if (item == null || item.manualLocked) continue;
            List<String> nextTags = e.getValue();
            if (nextTags == null || nextTags.isEmpty()) continue;
            Set<String> nextSet = new LinkedHashSet<>(nextTags);
            if (item.tags.equals(nextSet) && item.primaryCategory.equals(nextTags.get(0))) continue;
            pkgs.add(e.getKey());
            if (nextSet.size() > 1) multiCount++;
            boolean hasNew = false;
            for (String t : nextSet) {
                if (!existingCats.contains(t)) {
                    newCats.add(t);
                    hasNew = true;
                }
            }
            lines.add(item.label + "：" + item.formattedTags() + " → " + String.join(" · ", nextSet)
                    + (hasNew ? " [신규]" : ""));
        }

        if (pkgs.isEmpty()) {
            builder().setTitle("AI 분류 완료")
                    .setMessage("AI가 판단하기에 분류할 앱이 모두 적절한 분류에 있어 변경할 내용이 없습니다.")
                    .setPositiveButton("확인", null)
                    .show();
            return;
        }

        ThemeUtils th = host.getThemeUtils();
        boolean[] selected = new boolean[pkgs.size()];
        for (int i = 0; i < selected.length; i++) selected[i] = true;

        LinearLayout container = dialogContainer();
        TextView summary = new TextView(activity);
        StringBuilder sb = new StringBuilder("제안 변경 ").append(pkgs.size()).append("건");
        if (multiCount > 0) sb.append("(여러 분류에 걸친 앱 ").append(multiCount).append("개 포함)");
        if (!newCats.isEmpty()) sb.append("\n새로 만들 세부 분류: ").append(String.join(", ", newCats));
        summary.setText(sb.toString());
        summary.setTextSize(13);
        summary.setTextColor(th.colorSub);
        summary.setPadding(0, 0, 0, th.dp(activity, 8));
        container.addView(summary);

        CheckBox[] boxes = new CheckBox[pkgs.size()];
        for (int i = 0; i < pkgs.size(); i++) {
            CheckBox cb = new CheckBox(activity);
            cb.setText(lines.get(i));
            cb.setTextColor(th.colorText);
            cb.setTextSize(13);
            cb.setChecked(true);
            final int idx = i;
            cb.setOnCheckedChangeListener((b, c) -> selected[idx] = c);
            boxes[i] = cb;
            container.addView(cb);
        }

        ScrollView sv = new ScrollView(activity);
        sv.addView(container);

        AlertDialog dialog = builder().setTitle("AI 정밀 분류 변경 미리보기")
                .setView(sv)
                .setNeutralButton("전체 선택/해제", null)
                .setPositiveButton("선택 항목 적용", (d, w) -> {
                    Map<String, List<String>> toApply = new LinkedHashMap<>();
                    for (int i = 0; i < pkgs.size(); i++) {
                        if (selected[i]) {
                            toApply.put(pkgs.get(i), proposed.get(pkgs.get(i)));
                        }
                    }
                    if (toApply.isEmpty()) {
                        toast("선택한 변경이 없습니다");
                        return;
                    }
                    prefs.saveAiSnapshot(toApply.keySet());
                    prefs.batchSetAiTags(toApply);
                    host.getRepo().reResolveAllCategories(host.getAllApps());
                    host.onDataChanged(true);
                    toast("변경 " + toApply.size() + "건을 적용했습니다(「더보기」에서 되돌리기 가능)");
                })
                .setNegativeButton("취소", null)
                .show();
        // Wire toggle-all without dismissing dialog
        Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutral != null) {
            neutral.setOnClickListener(v -> {
                boolean anyUnchecked = false;
                for (boolean b : selected) if (!b) anyUnchecked = true;
                for (int i = 0; i < boxes.length; i++) {
                    boxes[i].setChecked(anyUnchecked);
                }
            });
        }
    }

    // ---- 7. Backup / Restore ----
    void showBackupDialog() {
        String[] opts = {
                "설정을 JSON 파일로 내보내기(API Key 제외)",
                "설정 JSON을 클립보드에 복사",
                "JSON 파일에서 가져와 복원",
                "JSON 텍스트 붙여넣어 복원"
        };
        builder().setTitle("백업 및 복원")
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        host.requestExportDocument();
                    } else if (which == 1) {
                        String json = host.getPrefs().exportBackupJson();
                        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("appdrawer_backup", json));
                            toast("설정 JSON을 클립보드에 복사했습니다(API Key 제외)");
                        }
                    } else if (which == 2) {
                        host.requestImportDocument();
                    } else {
                        EditText et = field("내보낸 JSON을 여기에 붙여넣기", "", false);
                        et.setSingleLine(false);
                        et.setMinLines(4);
                        builder().setTitle("JSON 붙여넣기로 복원")
                                .setView(et)
                                .setPositiveButton("복원", (d2, w2) -> {
                                    if (host.getPrefs().importBackupJson(et.getText().toString())) {
                                        host.getRepo().reResolveAllCategories(host.getAllApps());
                                        host.onAppearanceChanged();
                                        toast("설정을 복원했습니다");
                                    } else {
                                        toast("JSON 형식이 올바르지 않습니다");
                                    }
                                })
                                .setNegativeButton("취소", null)
                                .show();
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    boolean isVpnActive() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            android.net.Network net = cm.getActiveNetwork();
            if (net == null) return false;
            android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void toast(String msg) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }
}
