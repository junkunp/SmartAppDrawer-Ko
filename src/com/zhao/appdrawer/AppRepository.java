package com.zhao.appdrawer;

import android.app.usage.UsageStats;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Process;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe app scanner & downscaled icon cache (LruCache + ConcurrentHashMap).
 * Loads rules from assets/default_rules.json, computes Pinyin, resolves multi-tags,
 * and integrates optional UsageStatsManager metrics + third-party/launcher icon loading.
 */
public class AppRepository {
    private static final int ICON_PX = 144; // crisp on xxxhdpi yet compact in RAM
    private static final String REMOTE_RULES_FILE = "remote_rules.json";

    private final Context ctx;
    private volatile RuleEngine ruleEngine;
    private final PrefsStore prefs;
    private final IconPackHelper iconPackHelper;
    private final LruCache<String, Bitmap> iconLru;
    private final ConcurrentHashMap<String, Boolean> missingIcons = new ConcurrentHashMap<>();

    public AppRepository(Context ctx, PrefsStore prefs) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = prefs;
        this.iconPackHelper = new IconPackHelper(this.ctx);
        this.ruleEngine = loadBestRuleEngine();
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheKb = Math.min(16 * 1024, Math.max(4 * 1024, maxKb / 10));
        this.iconLru = new LruCache<String, Bitmap>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public RuleEngine getRuleEngine() { return ruleEngine; }

    public boolean isUsingRemoteRules() {
        java.io.File f = new java.io.File(ctx.getFilesDir(), REMOTE_RULES_FILE);
        return f.exists() && f.length() >= 1024;
    }

    private RuleEngine loadBestRuleEngine() {
        java.io.File remoteFile = new java.io.File(ctx.getFilesDir(), REMOTE_RULES_FILE);
        if (remoteFile.exists() && remoteFile.length() >= 1024 && remoteFile.length() <= 512 * 1024) {
            String remoteJson = readFileUtf8(remoteFile);
            if (RuleEngine.isValidRulesJson(remoteJson)) {
                return RuleEngine.fromJson(remoteJson);
            }
        }
        return RuleEngine.fromJson(readAsset("default_rules.json"));
    }

    public synchronized boolean applyRemoteRulesJson(String jsonText, String sha256, String sourceLabel) {
        if (!RuleEngine.isValidRulesJson(jsonText)) return false;
        java.io.File dir = ctx.getFilesDir();
        java.io.File tmp = new java.io.File(dir, REMOTE_RULES_FILE + ".tmp");
        java.io.File target = new java.io.File(dir, REMOTE_RULES_FILE);
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp)) {
            fos.write(jsonText.getBytes(StandardCharsets.UTF_8));
            fos.flush();
            fos.getFD().sync();
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
        if (target.exists() && !target.delete()) {
            tmp.delete();
            return false;
        }
        if (!tmp.renameTo(target)) {
            tmp.delete();
            return false;
        }
        this.ruleEngine = RuleEngine.fromJson(jsonText);
        prefs.saveRemoteRulesMeta(System.currentTimeMillis(), sha256, sourceLabel);
        return true;
    }

    public synchronized void resetToBuiltinRules() {
        java.io.File remoteFile = new java.io.File(ctx.getFilesDir(), REMOTE_RULES_FILE);
        if (remoteFile.exists()) {
            remoteFile.delete();
        }
        prefs.clearRemoteRulesMeta();
        this.ruleEngine = RuleEngine.fromJson(readAsset("default_rules.json"));
    }

    public String getActiveRulesSha256() {
        if (isUsingRemoteRules()) {
            String saved = prefs.getRemoteRulesSha();
            if (!saved.isEmpty()) return saved;
        }
        return sha256Hex(readAsset("default_rules.json"));
    }

    public static String sha256Hex(String text) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(dig.length * 2);
            for (byte b : dig) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String readFileUtf8(java.io.File file) {
        try (java.io.FileInputStream fis = new java.io.FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public List<AppItem> scanApps() {
        PackageManager pm = ctx.getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
        Map<String, UsageStats> usageMap = UsageHelper.queryRecentStats(ctx);
        Map<String, String> customRules = prefs.getCustomRules();
        Set<String> seen = new HashSet<>();
        List<AppItem> out = new ArrayList<>();
        String selfPkg = ctx.getPackageName();
        long now = System.currentTimeMillis();
        boolean runV211Fix = !prefs.isV211FixDone();

        for (ResolveInfo ri : resolved) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(selfPkg)) continue;
            // Deduplicate by package (keeps primary launcher entry)
            if (!seen.add(pkg)) continue;

            CharSequence rawLabel = ri.loadLabel(pm);
            String label = rawLabel == null ? pkg : rawLabel.toString();
            AppItem item = new AppItem(pkg, ri.activityInfo.name, label);
            ApplicationInfo appInfo = ri.activityInfo.applicationInfo;
            if (appInfo != null) {
                item.appCategory = appInfo.category;
                item.systemApp = (appInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            }

            PinyinHelper.Result py = PinyinHelper.convert(label);
            item.pinyinFull = py.full;
            item.pinyinInitials = py.initials;

            item.manualLocked = prefs.isManual(pkg);
            item.pinned = prefs.isPinned(pkg);
            item.hidden = prefs.isHidden(pkg);
            item.launchCount = prefs.getLaunchCount(pkg);
            item.lastLaunchMs = prefs.getLastLaunchMs(pkg);

            if (runV211Fix && !item.manualLocked) {
                RuleEngine.ExceptionRule ex = ruleEngine.matchException(label, pkg);
                if (ex != null && isV211FixTarget(ex.matchLower)) {
                    prefs.clearAiCategory(pkg);
                    for (String t : ex.tags) prefs.unDismissCategory(t);
                }
            }
            item.setTags(prefs.resolveTags(label, pkg, ruleEngine, customRules, item.appCategory, item.systemApp));

            UsageStats us = usageMap.get(pkg);
            if (us != null) {
                item.systemLastUsedMs = us.getLastTimeUsed();
                item.systemForegroundMs = us.getTotalTimeInForeground();
            }
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                item.installTimeMs = pi.firstInstallTime;
            } catch (Exception ignored) {}
            item.smartScore = UsageHelper.computeSmartScore(item, now);

            out.add(item);
        }

        if (runV211Fix) {
            prefs.markV211FixDone();
        }

        Collator collator = Collator.getInstance(Locale.KOREAN);
        Collections.sort(out, (a, b) -> {
            int c = collator.compare(a.label, b.label);
            return c != 0 ? c : a.pkg.compareTo(b.pkg);
        });
        return out;
    }

    private static boolean isV211FixTarget(String matchLower) {
        return "kromite".equals(matchLower)
                || "cromite".equals(matchLower)
                || "bromite".equals(matchLower)
                || "lindo".equals(matchLower)
                || "eta flat".equals(matchLower)
                || "etaflat".equals(matchLower)
                || "eta_flat".equals(matchLower)
                || "抖音商城".equals(matchLower)
                || "douyin.mall".equals(matchLower);
    }

    public void reResolveAllCategories(List<AppItem> apps) {
        Map<String, String> customRules = prefs.getCustomRules();
        for (AppItem item : apps) {
            item.manualLocked = prefs.isManual(item.pkg);
            item.pinned = prefs.isPinned(item.pkg);
            item.hidden = prefs.isHidden(item.pkg);
            item.setTags(prefs.resolveTags(item.label, item.pkg, ruleEngine, customRules, item.appCategory, item.systemApp));
        }
    }

    /**
     * Pure memory lookup for UI-thread getView() — zero Binder IPC or Bitmap allocation.
     */
    public Bitmap getCachedIconBitmap(String pkg) {
        return pkg == null ? null : iconLru.get(pkg);
    }

    public Bitmap getIconBitmap(String pkg) {
        return getIconBitmap(pkg, null);
    }

    public Bitmap getIconBitmap(String pkg, String activityName) {
        if (pkg == null) return null;
        Bitmap cached = iconLru.get(pkg);
        if (cached != null) return cached;
        if (missingIcons.containsKey(pkg)) return null;
        try {
            String packPkg = prefs.getAppIconPack();
            Drawable d = null;
            boolean fromPack = false;
            if (!packPkg.isEmpty()) {
                d = iconPackHelper.loadIcon(packPkg, pkg, activityName);
                fromPack = (d != null);
            }
            if (d == null) {
                try {
                    LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                    if (la != null) {
                        List<LauncherActivityInfo> acts = la.getActivityList(pkg, Process.myUserHandle());
                        if (acts != null && !acts.isEmpty()) {
                            LauncherActivityInfo chosen = acts.get(0);
                            if (activityName != null && !activityName.isEmpty()) {
                                for (LauncherActivityInfo info : acts) {
                                    if (info.getComponentName() != null
                                            && activityName.equals(info.getComponentName().getClassName())) {
                                        chosen = info;
                                        break;
                                    }
                                }
                            }
                            d = chosen.getIcon(0);
                        }
                    }
                } catch (Throwable ignored) {}
            }
            PackageManager pm = ctx.getPackageManager();
            if (d == null && activityName != null && !activityName.isEmpty()) {
                try {
                    d = pm.getActivityIcon(new android.content.ComponentName(pkg, activityName));
                } catch (Throwable ignored) {}
            }
            if (d == null) {
                d = pm.getApplicationIcon(pkg);
            }
            Bitmap bmp = drawableToBitmap(d, ICON_PX);
            if (bmp != null) {
                if (!packPkg.isEmpty() && !fromPack) {
                    bmp = iconPackHelper.applyFallbackMask(packPkg, pkg, bmp, ICON_PX);
                }
                iconLru.put(pkg, bmp);
                return bmp;
            }
        } catch (Throwable ignored) {
            missingIcons.put(pkg, Boolean.TRUE);
        }
        return null;
    }

    public void evictIcon(String pkg) {
        if (pkg != null) {
            iconLru.remove(pkg);
            missingIcons.remove(pkg);
        }
    }

    public void clearIconCache() {
        iconLru.evictAll();
        missingIcons.clear();
    }

    public static Bitmap applyIconShape(Bitmap src, int shape) {
        if (src == null || shape <= 0) return src;
        int w = src.getWidth();
        int h = src.getHeight();
        int size = Math.min(w, h);
        if (size <= 0) return src;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF rect = new RectF(0, 0, size, size);
        if (shape == 2) {
            c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        } else if (shape == 3) {
            // Squircle / superellipse approximation
            float r = size * 0.34f;
            Path path = new Path();
            path.addRoundRect(rect, r, r, Path.Direction.CW);
            c.drawPath(path, p);
        } else {
            // Standard desktop rounded rectangle (~22% corner radius)
            float r = size * 0.22f;
            c.drawRoundRect(rect, r, r, p);
        }
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        int sx = (w - size) / 2;
        int sy = (h - size) / 2;
        c.drawBitmap(src, new android.graphics.Rect(sx, sy, sx + size, sy + size), rect, p);
        return out;
    }

    public static Bitmap drawableToBitmap(Drawable d, int maxPx) {
        if (d == null) return null;
        int w = d.getIntrinsicWidth() > 0 ? Math.min(d.getIntrinsicWidth(), maxPx) : maxPx;
        int h = d.getIntrinsicHeight() > 0 ? Math.min(d.getIntrinsicHeight(), maxPx) : maxPx;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(canvas);
        return bmp;
    }

    private String readAsset(String name) {
        try (InputStream is = ctx.getAssets().open(name);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "{}";
        }
    }
}
