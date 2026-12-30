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

    private static final String[] MIRROR_LABELS = {"jsDelivr 加速源", "GitHub Raw"};
    private static final String[] MIRROR_URLS = {
            "https://cdn.jsdelivr.net/gh/feiflyfly/SmartAppDrawer@main/assets/default_rules.json",
            "https://raw.githubusercontent.com/feiflyfly/SmartAppDrawer/main/assets/default_rules.json"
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
                    : "未知时间";
            String sha = prefs.getRemoteRulesSha();
            String shortSha = sha.length() >= 8 ? sha.substring(0, 8) : sha;
            String src = prefs.getRemoteRulesSource();
            msg.append("当前词典：云端同步版（").append(src.isEmpty() ? "远端" : src).append("）\n")
                    .append("同步时间：").append(dateStr).append("\n");
            if (!shortSha.isEmpty()) {
                msg.append("指纹校验：").append(shortSha).append("\n");
            }
        } else {
            msg.append("当前词典：安装包内置版\n");
        }
        msg.append("规则规模：").append(eng.getCategoryCount()).append(" 个分类 · ")
                .append(eng.getExceptionCount()).append(" 条精准特例 · ")
                .append(eng.getTokenCount()).append(" 条关键词/正则\n\n")
                .append("隐私说明：仅在你手动点击「立即同步」时拉取公开词典（jsDelivr 优先，失败自动切换 GitHub Raw），零后台流量，不会上传任何本机应用列表。");

        AlertDialog.Builder b = new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                .setTitle("离线规则词典同步")
                .setMessage(msg.toString())
                .setPositiveButton("立即同步", (d, w) -> fetchAndApplyRules(activity, host))
                .setNegativeButton("关闭", null);

        if (remote) {
            b.setNeutralButton("恢复内置", (d, w) -> {
                repo.resetToBuiltinRules();
                repo.reResolveAllCategories(host.getAllApps());
                host.onDataChanged(true);
                RuleEngine builtin = repo.getRuleEngine();
                toast(activity, "已恢复内置词典（" + builtin.getCategoryCount() + " 类 / "
                        + builtin.getExceptionCount() + " 特例 / " + builtin.getTokenCount() + " 关键词）");
            });
        }
        b.show();
    }

    private static void fetchAndApplyRules(Activity activity, DialogsController.Host host) {
        AlertDialog loading = new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                .setTitle("正在同步规则词典")
                .setMessage("正在连接加速源下载最新 default_rules.json…")
                .setNegativeButton("取消", null)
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
                        errLog.append(label).append("：内容校验未通过\n");
                    }
                } catch (Throwable e) {
                    errLog.append(label).append("：").append(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()).append("\n");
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
                            .setTitle("同步失败")
                            .setMessage("未能获取有效的云端规则词典：\n\n" + finalErr
                                    + "\n\n当前本地词典未受影响。")
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }

                AppRepository repo = host.getRepo();
                String newSha = AppRepository.sha256Hex(finalJson);
                String curSha = repo.getActiveRulesSha256();
                if (!newSha.isEmpty() && newSha.equals(curSha)) {
                    toast(activity, "已是最新词典（" + finalSource + " 校验一致）");
                    return;
                }

                boolean ok = repo.applyRemoteRulesJson(finalJson, newSha, finalSource);
                if (!ok) {
                    toast(activity, "保存云端词典失败，已保留原词典");
                    return;
                }
                repo.reResolveAllCategories(host.getAllApps());
                host.onDataChanged(true);
                RuleEngine eng = repo.getRuleEngine();
                new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                        .setTitle("词典已更新")
                        .setMessage("来源：" + finalSource + "\n"
                                + "规模：" + eng.getCategoryCount() + " 个分类 · "
                                + eng.getExceptionCount() + " 条精准特例 · "
                                + eng.getTokenCount() + " 条关键词/正则\n"
                                + "指纹：" + (newSha.length() >= 8 ? newSha.substring(0, 8) : newSha) + "\n\n"
                                + "未手动锁定的应用已自动按最新规则重新归类。")
                        .setPositiveButton("太棒了", null)
                        .show();
            });
        }, "rule-sync").start();
    }

    private static String httpGetHttps(String urlStr, int timeoutMs) throws Exception {
        URL url = new URL(urlStr);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new SecurityException("仅允许 HTTPS");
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
                        throw new IllegalStateException("响应超过 512KB");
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
        if (repoUrl.isEmpty()) repoUrl = "https://github.com/feiflyfly/SmartAppDrawer";
        final String baseRepo = repoUrl;

        if (manual.isEmpty()) {
            new AlertDialog.Builder(activity, host.getThemeUtils().dialogThemeRes())
                    .setTitle("贡献规则到官方词典")
                    .setMessage("你还没有手动修改过应用分类。\n\n长按任意应用图标 →「编辑分类」即可修正；之后点这里就能一键把应用名、包名与分类提交给社区词典。\n\n也可以直接去 GitHub 填写你想补充的应用。")
                    .setPositiveButton("去 GitHub 反馈", (d, w) ->
                            openUrl(activity, baseRepo + "/issues/new?template=rule_request.md"))
                    .setNegativeButton("关闭", null)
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
                .setTitle("勾选要投稿的规则（仅公开所选项）")
                .setMultiChoiceItems(items, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("去 GitHub 投稿", (d, w) -> {
                    List<AppItem> picked = collectPicked(manual, checked);
                    if (picked.isEmpty()) {
                        toast(activity, "请至少勾选 1 个应用");
                        return;
                    }
                    openPrefilledIssue(activity, baseRepo, picked);
                })
                .setNeutralButton("复制 JSON 片段", (d, w) -> {
                    List<AppItem> picked = collectPicked(manual, checked);
                    if (picked.isEmpty()) {
                        toast(activity, "请至少勾选 1 个应用");
                        return;
                    }
                    copyRulesJsonSnippet(activity, picked);
                })
                .setNegativeButton("取消", null)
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
                    ? "[规则补充] " + picked.get(0).label + " → " + picked.get(0).formattedTags()
                    : "[规则补充] 补充 " + picked.size() + " 个应用离线分类";
            StringBuilder body = new StringBuilder();
            body.append("由 SmartAppDrawer 应用内「贡献规则」生成（仅含我主动勾选的应用）：\n\n");
            body.append("| 应用名 | 包名 | 建议分类 |\n| :--- | :--- | :--- |\n");
            for (AppItem it : picked) {
                body.append("| ").append(it.label.replace("|", " "))
                        .append(" | `").append(it.pkg).append("` | ")
                        .append(it.formattedTags()).append(" |\n");
            }
            body.append("\n### JSON 参考片段（`exceptions`）\n```json\n");
            body.append(buildExceptionSnippet(picked));
            body.append("\n```\n");

            String url = baseRepo + "/issues/new?template=rule_request.md"
                    + "&title=" + URLEncoder.encode(title, "UTF-8")
                    + "&body=" + URLEncoder.encode(body.toString(), "UTF-8");
            openUrl(activity, url);
        } catch (Throwable e) {
            toast(activity, "无法打开浏览器：" + e.getMessage());
        }
    }

    private static void copyRulesJsonSnippet(Activity activity, List<AppItem> picked) {
        String snippet = buildExceptionSnippet(picked);
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("SmartAppDrawer Rules", snippet));
            toast(activity, "已复制 " + picked.size() + " 条规则 JSON 片段");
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
            toast(activity, "未找到可用浏览器");
        }
    }

    private static void toast(Activity activity, String msg) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }
}
