package com.zhao.appdrawer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Self-contained offline rule ecosystem helpers (zero third-party dependencies):
 * 1) Manual-only HTTPS sync of assets/default_rules.json with jsDelivr -> GitHub Raw fallback,
 *    SHA-256 comparison, strict JSON/regex validation, atomic save, and hot reload.
 * 2) Zero-threshold user rule contribution via pre-filled GitHub Issue or JSON snippet copy
 *    (strictly opt-in: only includes apps the user explicitly checks).
 */
final class RuleEcoHelper {

    private static final String[] MIRROR_LABELS = {"jsDelivr 미러", "GitHub Raw"};
    private static final String[] MIRROR_URLS = {
            "https://cdn.jsdelivr.net/gh/junkunp/SmartAppDrawer-Ko@probe/assets/default_rules.json",
            "https://raw.githubusercontent.com/junkunp/SmartAppDrawer-Ko/probe/assets/default_rules.json"
    };

    private RuleEcoHelper() {}

    static void showRuleSyncDialog(Activity activity, DialogsController.Host host) {
        AppRepository repo = host.getRepo();
        PrefsStore prefs = host.getPrefs();
        RuleEngine eng = repo.getRuleEngine();
        boolean remote = repo.isUsingRemoteRules();

        StringBuilder msg = new StringBuilder();
        if (remote) {
            long ts = prefs.getRemoteRulesSyncMs();
            String dateStr = ts > 0
                    ? new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(ts))
                    : "알 수 없는 시각";
            String sha = prefs.getRemoteRulesSha();
            String shortSha = sha.length() >= 8 ? sha.substring(0, 8) : sha;
            String src = prefs.getRemoteRulesSource();
            msg.append("현재 사전: 클라우드 동기화본(").append(src.isEmpty() ? "원격" : src).append(")\n")
                    .append("동기화 시각: ").append(dateStr).append("\n");
            if (!shortSha.isEmpty()) {
                msg.append("지문 확인: ").append(shortSha).append("\n");
            }
        } else {
            msg.append("현재 사전: 앱 내장 버전\n");
        }
        msg.append("규칙 규모: ").append(eng.getCategoryCount()).append("개 분류 · ")
                .append(eng.getExceptionCount()).append("개 예외 · ")
                .append(eng.getTokenCount()).append("개 키워드/정규식\n\n")
                .append("개인정보 안내: 사용자가 「지금 동기화」를 직접 누를 때만 공개 사전을 내려받습니다(jsDelivr 우선, 실패 시 GitHub Raw 자동 전환). 백그라운드 트래픽은 없으며 기기의 앱 목록을 절대 업로드하지 않습니다.");

        AlertDialog.Builder b = new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                .setTitle("오프라인 규칙 사전 동기화")
                .setMessage(msg.toString())
                .setPositiveButton("지금 동기화", (d, w) -> fetchAndApplyRules(activity, host))
                .setNegativeButton("닫기", null);

        if (remote) {
            b.setNeutralButton("내장 버전 복원", (d, w) -> {
                repo.resetToBuiltinRules();
                repo.reResolveAllCategories(host.getAllApps());
                host.onDataChanged(true);
                RuleEngine builtin = repo.getRuleEngine();
                toast(activity, "내장 사전 복원 완료(" + builtin.getCategoryCount() + "개 분류 / "
                        + builtin.getExceptionCount() + "개 예외 / " + builtin.getTokenCount() + "개 키워드)");
            });
        }
        b.show();
    }

    private static void fetchAndApplyRules(Activity activity, DialogsController.Host host) {
        AlertDialog loading = new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                .setTitle("규칙 사전 동기화 중")
                .setMessage("미러 서버에 연결해 최신 default_rules.json을 내려받는 중…")
                .setNegativeButton("취소", null)
                .show();

        new Thread(() -> {
            String fetchedJson = null;
            String usedSource = null;
            StringBuilder errLog = new StringBuilder();

            for (int i = 0; i < MIRROR_URLS.length; i++) {
                String urlStr = MIRROR_URLS[i];
                String label = MIRROR_LABELS[i];
                try {
                    String body = httpGetHttps(urlStr, 10000);
                    if (RuleEngine.isValidRulesJson(body)) {
                        fetchedJson = body;
                        usedSource = label;
                        break;
                    } else {
                        errLog.append(label).append(": 내용 검증 실패\n");
                    }
                } catch (Throwable e) {
                    errLog.append(label).append(": ").append(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()).append("\n");
                }
            }

            final String finalJson = fetchedJson;
            final String finalSource = usedSource;
            final String finalErr = errLog.toString().trim();

            activity.runOnUiThread(() -> {
                if (!host.isAlive()) return;
                try { loading.dismiss(); } catch (Throwable ignored) {}
                if (finalJson == null) {
                    new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                            .setTitle("동기화 실패")
                            .setMessage("유효한 클라우드 규칙 사전을 받지 못했습니다:\n\n" + finalErr
                                    + "\n\n현재 로컬 사전은 변경되지 않았습니다.")
                            .setPositiveButton("확인", null)
                            .show();
                    return;
                }

                AppRepository repo = host.getRepo();
                String newSha = AppRepository.sha256Hex(finalJson);
                String curSha = repo.getActiveRulesSha256();
                if (!newSha.isEmpty() && newSha.equals(curSha)) {
                    toast(activity, "이미 최신 사전입니다(" + finalSource + " 지문 일치)");
                    return;
                }

                boolean ok = repo.applyRemoteRulesJson(finalJson, newSha, finalSource);
                if (!ok) {
                    toast(activity, "클라우드 사전 저장 실패, 기존 사전을 유지합니다");
                    return;
                }
                repo.reResolveAllCategories(host.getAllApps());
                host.onDataChanged(true);
                RuleEngine eng = repo.getRuleEngine();
                new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                        .setTitle("사전이 업데이트되었습니다")
                        .setMessage("출처: " + finalSource + "\n"
                                + "규모: " + eng.getCategoryCount() + "개 분류 · "
                                + eng.getExceptionCount() + "개 예외 · "
                                + eng.getTokenCount() + "개 키워드/정규식\n"
                                + "지문: " + (newSha.length() >= 8 ? newSha.substring(0, 8) : newSha) + "\n\n"
                                + "수동 고정되지 않은 앱은 최신 규칙으로 자동 재분류되었습니다.")
                        .setPositiveButton("확인", null)
                        .show();
            });
        }, "rule-sync").start();
    }

    private static String httpGetHttps(String urlStr, int timeoutMs) throws Exception {
        URL url = new URL(urlStr);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new SecurityException("HTTPS만 허용됩니다");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("Accept", "application/json, text/plain");
        conn.setRequestProperty("User-Agent", "SmartAppDrawer-RuleSync");
        try {
            int code = conn.getResponseCode();
            if (code != 200) {
                throw new IllegalStateException("HTTP " + code);
            }
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > 512 * 1024) {
                        throw new IllegalStateException("응답이 512KB를 초과했습니다");
                    }
                    bos.write(buf, 0, n);
                }
                return new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            conn.disconnect();
        }
    }

    static void showContributeRulesDialog(Activity activity, DialogsController.Host host) {
        List<AppItem> manual = new ArrayList<>();
        for (AppItem item : host.getAllApps()) {
            if (item.manualLocked && !item.hidden && !item.tags.isEmpty()) {
                manual.add(item);
            }
        }
        String repoUrl = activity.getString(R.string.github_repo_url).trim();
        if (repoUrl.isEmpty()) repoUrl = "https://github.com/junkunp/SmartAppDrawer-Ko";
        final String baseRepo = repoUrl;

        if (manual.isEmpty()) {
            new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                    .setTitle("커뮤니티 사전에 규칙 제보")
                    .setMessage("아직 직접 수정한 앱 분류가 없습니다.\n\n아무 앱 아이콘이나 길게 눌러 「분류 편집」으로 고치면, 여기서 앱 이름·패키지명·분류를 한 번에 커뮤니티 사전에 제보할 수 있습니다.\n\nGitHub에서 추가할 앱을 직접 적어도 됩니다.")
                    .setPositiveButton("GitHub에 제보", (d, w) ->
                            openUrl(activity, baseRepo + "/issues/new?template=rule_request.md"))
                    .setNegativeButton("닫기", null)
                    .show();
            return;
        }

        String[] items = new String[manual.size()];
        boolean[] checked = new boolean[manual.size()];
        for (int i = 0; i < manual.size(); i++) {
            AppItem it = manual.get(i);
            items[i] = it.label + " → " + it.formattedTags();
            checked[i] = (i < 10); // pre-select up to 10 for quick two-tap sharing
        }

        new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                .setTitle("제보할 규칙 선택(선택한 항목만 공개)")
                .setMultiChoiceItems(items, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("GitHub에 제출", (d, w) -> {
                    List<AppItem> picked = collectPicked(manual, checked);
                    if (picked.isEmpty()) {
                        toast(activity, "앱을 1개 이상 선택하세요");
                        return;
                    }
                    openPrefilledIssue(activity, baseRepo, picked);
                })
                .setNeutralButton("JSON 조각 복사", (d, w) -> {
                    List<AppItem> picked = collectPicked(manual, checked);
                    if (picked.isEmpty()) {
                        toast(activity, "앱을 1개 이상 선택하세요");
                        return;
                    }
                    copyRulesJsonSnippet(activity, picked);
                })
                .setNegativeButton("취소", null)
                .show();
    }

    private static List<AppItem> collectPicked(List<AppItem> all, boolean[] checked) {
        List<AppItem> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            if (checked[i]) out.add(all.get(i));
        }
        return out;
    }

    private static void openPrefilledIssue(Activity activity, String baseRepo, List<AppItem> picked) {
        try {
            String title = picked.size() == 1
                    ? "[규칙 제보] " + picked.get(0).label + " → " + picked.get(0).formattedTags()
                    : "[규칙 제보] 오프라인 분류 " + picked.size() + "개 추가";
            StringBuilder body = new StringBuilder();
            body.append("SmartAppDrawer 앱 내 「규칙 제보」로 생성(직접 선택한 앱만 포함):\n\n");
            body.append("| 앱 이름 | 패키지명 | 추천 분류 |\n| :--- | :--- | :--- |\n");
            for (AppItem it : picked) {
                body.append("| ").append(it.label.replace("|", " "))
                        .append(" | `").append(it.pkg).append("` | ")
                        .append(it.formattedTags()).append(" |\n");
            }
            body.append("\n### JSON 참고 조각(`exceptions`)\n```json\n");
            body.append(buildExceptionSnippet(picked));
            body.append("\n```\n");

            String url = baseRepo + "/issues/new?template=rule_request.md"
                    + "&title=" + URLEncoder.encode(title, "UTF-8")
                    + "&body=" + URLEncoder.encode(body.toString(), "UTF-8");
            openUrl(activity, url);
        } catch (Throwable e) {
            toast(activity, "브라우저를 열 수 없습니다: " + e.getMessage());
        }
    }

    private static void copyRulesJsonSnippet(Activity activity, List<AppItem> picked) {
        String snippet = buildExceptionSnippet(picked);
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("SmartAppDrawer Rules", snippet));
            toast(activity, "규칙 JSON 조각 " + picked.size() + "건을 복사했습니다");
        }
    }

    private static String buildExceptionSnippet(List<AppItem> picked) {
        JSONArray arr = new JSONArray();
        for (AppItem it : picked) {
            try {
                JSONObject o = new JSONObject();
                o.put("match", it.pkg.toLowerCase(Locale.ROOT));
                JSONArray tags = new JSONArray();
                for (String t : it.tags) {
                    tags.put(t);
                }
                o.put("tags", tags);
                arr.put(o);
            } catch (Throwable ignored) {}
        }
        try {
            return arr.toString(2);
        } catch (Throwable e) {
            return arr.toString();
        }
    }

    private static void openUrl(Activity activity, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            activity.startActivity(i);
        } catch (Throwable e) {
            toast(activity, "사용할 수 있는 브라우저가 없습니다");
        }
    }

    private static void toast(Activity activity, String msg) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }
}
