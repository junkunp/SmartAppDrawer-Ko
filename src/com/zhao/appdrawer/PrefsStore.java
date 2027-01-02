package com.zhao.appdrawer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Centralized preferences & state repository with automatic migration from v1.3.
 * Stores API keys exclusively through SecretStore (Android Keystore AES-GCM).
 */
public class PrefsStore {
    public static final String PREF_NAME = "appdrawer";

    // Keys
    private static final String K_MIGRATED_V2 = "migrated_v2";
    private static final String K_MIGRATED_V211 = "migrated_v211_fixes";
    private static final String K_MANUAL_PKGS = "manual_pkgs";
    private static final String K_PINNED_PKGS = "pinned_pkgs";
    private static final String K_HIDDEN_PKGS = "hidden_pkgs";
    private static final String K_CAT_ORDER = "category_order_v2";
    private static final String K_DISMISSED_DEFAULT_CATS = "dismissed_default_cats";
    private static final String K_HIDE_EMPTY_CATS = "hide_empty_cats";
    private static final String K_CUSTOM_RULES = "custom_rules_json";
    private static final String K_AI_SNAPSHOT = "ai_undo_snapshot_json";
    private static final String K_WIDGET_PREFIX = "widget_cat_";

    // Visual & UX keys
    public static final String K_GLASS_ON = "glass_on";
    public static final String K_GLASS_FROST = "glass_frost";
    public static final String K_BG_ALPHA = "bg_alpha"; // 0..100
    public static final String K_WALLPAPER_BG = "wallpaper_bg";
    public static final String K_CUSTOM_WALLPAPER = "custom_wallpaper_enabled";
    public static final String K_BLUR_RADIUS = "blur_radius";
    public static final String K_HIDE_NAMES = "hide_names";
    public static final String K_HIDE_TAB_COUNTS = "hide_tab_counts";
    public static final String K_TAB_DISPLAY_MODE = "tab_display_mode"; // 0=text, 1=icon+text, 2=icon-only
    public static final String K_APP_CARD_STYLE = "app_card_style_v23"; // 0=Smartisan grid (default), 1=rounded micro-card
    public static final String K_APP_CARD_ALPHA = "app_card_alpha_v23"; // 0=transparent, 1..99=frosted pane, 100=solid tile
    public static final String K_APP_ICON_PACK = "app_icon_pack";       // ""=system/LauncherApps default
    public static final String K_THEME_MODE = "theme_mode"; // 0=system, 1=light, 2=dark
    public static final String K_GRID_COLS = "grid_cols"; // 0 = auto
    public static final String K_SORT_MODE = "sort_mode"; // 0=name, 1=smart/common, 2=recent, 3=install
    public static final String K_ONBOARDING_DONE = "onboarding_done";
    public static final String K_EDGE_ENABLED = "edge_enabled";
    public static final String K_EDGE_SIDE = "edge_side"; // 0=right, 1=left
    public static final String K_EDGE_Y_PCT = "edge_y_pct"; // 15..85
    public static final String K_EDGE_ALPHA_PCT = "edge_alpha_pct"; // 0..100
    public static final String K_EDGE_HEIGHT_DP = "edge_height_dp"; // 36..200
    public static final String K_EDGE_WIDTH_DP = "edge_width_dp"; // 2..20
    public static final String K_EDGE_COLOR = "edge_color_idx"; // 0..4

    // Optimal visual defaults ("锤子宫格 · 视觉最佳")
    public static final boolean DEFAULT_GLASS_ON = true;
    public static final int DEFAULT_GLASS_FROST = 68;
    public static final int DEFAULT_APP_CARD_STYLE = 0;   // 0=Smartisan seamless hairline grid
    public static final int DEFAULT_APP_CARD_ALPHA = 38;  // airy translucent pane like Smartisan OS
    public static final String DEFAULT_APP_ICON_PACK = "";
    public static final int DEFAULT_BG_ALPHA = 100;
    public static final boolean DEFAULT_WALLPAPER_BG = false;
    public static final boolean DEFAULT_CUSTOM_WALLPAPER = false;
    public static final int DEFAULT_BLUR_RADIUS = 48;
    public static final boolean DEFAULT_HIDE_NAMES = false;
    public static final boolean DEFAULT_HIDE_TAB_COUNTS = false;
    public static final int DEFAULT_TAB_DISPLAY_MODE = 0; // 0=text, 1=icon+text, 2=icon-only
    public static final int DEFAULT_THEME_MODE = 0; // 0=follow system
    public static final int DEFAULT_GRID_COLS = 0; // auto
    public static final boolean DEFAULT_HIDE_EMPTY_CATS = true;

    // Ergonomic one-handed edge handle defaults
    public static final int DEFAULT_EDGE_SIDE = 0;       // 0=right (natural right-thumb grip)
    public static final int DEFAULT_EDGE_Y_PCT = 64;     // lower-middle thumb arc
    public static final int DEFAULT_EDGE_ALPHA_PCT = 35; // subtle translucent bar
    public static final int DEFAULT_EDGE_HEIGHT_DP = 88; // sleek comfortable length
    public static final int DEFAULT_EDGE_WIDTH_DP = 5;   // slim pill (hit zone stays >=16dp)
    public static final int DEFAULT_EDGE_COLOR = 0;      // 0=Google Blue

    // AI keys
    public static final String K_AI_PROVIDER = "ai_provider";
    public static final String K_AI_BASE = "ai_base";
    public static final String K_AI_MODEL = "ai_model";
    public static final String K_AI_INSTRUCTION = "ai_instruction";
    public static final String K_AI_JSON_MODE = "ai_json_mode";
    public static final String K_AI_INCREMENTAL = "ai_incremental";
    public static final String K_AI_LEGACY_KEY = "ai_key";

    // Sort modes
    public static final int SORT_NAME = 0;
    public static final int SORT_SMART = 1;
    public static final int SORT_RECENT = 2;
    public static final int SORT_INSTALL = 3;

    private final SharedPreferences prefs;
    private final SecretStore secrets;

    public PrefsStore(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        this.secrets = new SecretStore(ctx);
        migrateFromV13();
    }

    private void migrateFromV13() {
        if (prefs.getBoolean(K_MIGRATED_V2, false)) return;
        SharedPreferences.Editor ed = prefs.edit();

        // 1. Move plaintext v1.3 API key into Android Keystore SecretStore and wipe it
        String legacyKey = prefs.getString(K_AI_LEGACY_KEY, "");
        if (legacyKey != null && !legacyKey.trim().isEmpty()) {
            if (secrets.saveApiKey(legacyKey.trim())) {
                ed.remove(K_AI_LEGACY_KEY);
            }
        } else {
            ed.remove(K_AI_LEGACY_KEY);
        }

        // 2. Migrate v1.3 "工具系统" -> "工具" and ensure manual_pkgs consistency
        Map<String, ?> all = prefs.getAll();
        Set<String> manual = new HashSet<>(prefs.getStringSet(K_MANUAL_PKGS, Collections.emptySet()));
        boolean legacyManualMigrated = prefs.getBoolean("manual_migrated", false);
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String key = e.getKey();
            if (key.startsWith("cat_") || key.startsWith("ai_cat_")) {
                String val = e.getValue() instanceof String ? (String) e.getValue() : null;
                String norm = RuleEngine.normalizeCategory(val);
                if (norm != null && !norm.equals(val)) {
                    ed.putString(key, norm);
                }
                if (!legacyManualMigrated && key.startsWith("cat_")) {
                    manual.add(key.substring(4));
                }
            }
        }
        ed.putStringSet(K_MANUAL_PKGS, manual);
        ed.putBoolean("manual_migrated", true);
        ed.putBoolean(K_MIGRATED_V2, true);
        ed.apply();
    }

    // ---- Secrets ----
    public String getApiKey() {
        String secure = secrets.loadApiKey();
        if (!secure.isEmpty()) return secure;
        return prefs.getString(K_AI_LEGACY_KEY, "").trim();
    }

    public boolean saveApiKey(String key) {
        boolean ok = secrets.saveApiKey(key);
        if (ok) {
            prefs.edit().remove(K_AI_LEGACY_KEY).apply();
        }
        return ok;
    }

    // ---- Visual & UX ----
    public boolean isGlassOn() { return prefs.getBoolean(K_GLASS_ON, DEFAULT_GLASS_ON); }
    public int getFrost() { return clamp(prefs.getInt(K_GLASS_FROST, DEFAULT_GLASS_FROST), 0, 100); }
    public int getBgAlpha() { return clamp(prefs.getInt(K_BG_ALPHA, DEFAULT_BG_ALPHA), 0, 100); }
    public boolean isWallpaperBg() { return prefs.getBoolean(K_WALLPAPER_BG, DEFAULT_WALLPAPER_BG); }
    public boolean isCustomWallpaperEnabled() { return prefs.getBoolean(K_CUSTOM_WALLPAPER, DEFAULT_CUSTOM_WALLPAPER); }
    public void setCustomWallpaperEnabled(boolean enabled) { prefs.edit().putBoolean(K_CUSTOM_WALLPAPER, enabled).apply(); }
    public void setBgAlpha(int alphaPct) { prefs.edit().putInt(K_BG_ALPHA, clamp(alphaPct, 0, 100)).apply(); }
    public int getBlurRadius() { return clamp(prefs.getInt(K_BLUR_RADIUS, DEFAULT_BLUR_RADIUS), 0, 120); }
    public boolean isHideNames() { return prefs.getBoolean(K_HIDE_NAMES, DEFAULT_HIDE_NAMES); }
    public boolean isHideTabCounts() { return prefs.getBoolean(K_HIDE_TAB_COUNTS, DEFAULT_HIDE_TAB_COUNTS); }
    public int getTabDisplayMode() { return clamp(prefs.getInt(K_TAB_DISPLAY_MODE, DEFAULT_TAB_DISPLAY_MODE), 0, 2); }
    public void setTabDisplayMode(int mode) { prefs.edit().putInt(K_TAB_DISPLAY_MODE, clamp(mode, 0, 2)).apply(); }
    public int getAppCardStyle() { return clamp(prefs.getInt(K_APP_CARD_STYLE, DEFAULT_APP_CARD_STYLE), 0, 1); }
    public int getAppCardAlpha() { return clamp(prefs.getInt(K_APP_CARD_ALPHA, DEFAULT_APP_CARD_ALPHA), 0, 100); }
    public String getAppIconPack() { return prefs.getString(K_APP_ICON_PACK, DEFAULT_APP_ICON_PACK).trim(); }
    public void setAppCardAlpha(int alphaPct) { prefs.edit().putInt(K_APP_CARD_ALPHA, clamp(alphaPct, 0, 100)).apply(); }
    public void setAppCardAndPack(int cardStyle, int alphaPct, String iconPack) {
        prefs.edit()
                .putInt(K_APP_CARD_STYLE, clamp(cardStyle, 0, 1))
                .putInt(K_APP_CARD_ALPHA, clamp(alphaPct, 0, 100))
                .putString(K_APP_ICON_PACK, iconPack == null ? "" : iconPack.trim())
                .apply();
    }
    public int getThemeMode() { return clamp(prefs.getInt(K_THEME_MODE, DEFAULT_THEME_MODE), 0, 2); }

    public String getCategoryIconSpec(String catName) {
        if (catName == null || catName.isEmpty()) return "";
        return prefs.getString("cat_icon_" + catName, "");
    }

    public void setCategoryIconSpec(String catName, String spec) {
        if (catName == null || catName.isEmpty()) return;
        SharedPreferences.Editor ed = prefs.edit();
        if (spec == null || spec.trim().isEmpty()) {
            ed.remove("cat_icon_" + catName);
        } else {
            ed.putString("cat_icon_" + catName, spec.trim());
        }
        ed.apply();
    }
    public int getGridCols() { return clamp(prefs.getInt(K_GRID_COLS, DEFAULT_GRID_COLS), 0, 6); }
    public int getSortMode() { return clamp(prefs.getInt(K_SORT_MODE, SORT_NAME), 0, 3); }
    public boolean isHideEmptyCats() { return prefs.getBoolean(K_HIDE_EMPTY_CATS, DEFAULT_HIDE_EMPTY_CATS); }
    public boolean isOnboardingDone() { return prefs.getBoolean(K_ONBOARDING_DONE, false); }
    public void setOnboardingDone(boolean done) { prefs.edit().putBoolean(K_ONBOARDING_DONE, done).apply(); }
    public boolean isEdgeEnabled() { return prefs.getBoolean(K_EDGE_ENABLED, false); }
    public int getEdgeSide() { return clamp(prefs.getInt(K_EDGE_SIDE, DEFAULT_EDGE_SIDE), 0, 1); }
    public int getEdgeYPct() { return clamp(prefs.getInt(K_EDGE_Y_PCT, DEFAULT_EDGE_Y_PCT), 15, 85); }
    public int getEdgeAlphaPct() { return clamp(prefs.getInt(K_EDGE_ALPHA_PCT, DEFAULT_EDGE_ALPHA_PCT), 0, 100); }
    public int getEdgeHeightDp() { return clamp(prefs.getInt(K_EDGE_HEIGHT_DP, DEFAULT_EDGE_HEIGHT_DP), 36, 200); }
    public int getEdgeWidthDp() { return clamp(prefs.getInt(K_EDGE_WIDTH_DP, DEFAULT_EDGE_WIDTH_DP), 2, 20); }
    public int getEdgeColorIdx() { return clamp(prefs.getInt(K_EDGE_COLOR, DEFAULT_EDGE_COLOR), 0, 4); }

    public void setSortMode(int mode) { prefs.edit().putInt(K_SORT_MODE, clamp(mode, 0, 3)).apply(); }
    public void setHideEmptyCats(boolean hide) { prefs.edit().putBoolean(K_HIDE_EMPTY_CATS, hide).apply(); }
    public void setEdgeConfig(boolean enabled, int side, int yPct) {
        setEdgeConfig(enabled, side, yPct, getEdgeAlphaPct(), getEdgeHeightDp(), getEdgeWidthDp(), getEdgeColorIdx());
    }

    public void setEdgeConfig(boolean enabled, int side, int yPct, int alphaPct,
                              int heightDp, int widthDp, int colorIdx) {
        prefs.edit()
                .putBoolean(K_EDGE_ENABLED, enabled)
                .putInt(K_EDGE_SIDE, clamp(side, 0, 1))
                .putInt(K_EDGE_Y_PCT, clamp(yPct, 15, 85))
                .putInt(K_EDGE_ALPHA_PCT, clamp(alphaPct, 0, 100))
                .putInt(K_EDGE_HEIGHT_DP, clamp(heightDp, 36, 200))
                .putInt(K_EDGE_WIDTH_DP, clamp(widthDp, 2, 20))
                .putInt(K_EDGE_COLOR, clamp(colorIdx, 0, 4))
                .apply();
    }

    public void saveAppearance(boolean glassOn, int frost, int bgAlpha, boolean wallpaperBg, int blurRadius,
                               boolean hideNames, boolean hideTabCounts, int tabDisplayMode, int themeMode,
                               int gridCols, boolean hideEmptyCats) {
        prefs.edit()
                .putBoolean(K_GLASS_ON, glassOn)
                .putInt(K_GLASS_FROST, clamp(frost, 0, 100))
                .putInt(K_BG_ALPHA, clamp(bgAlpha, 0, 100))
                .putBoolean(K_WALLPAPER_BG, wallpaperBg)
                .putInt(K_BLUR_RADIUS, clamp(blurRadius, 0, 120))
                .putBoolean(K_HIDE_NAMES, hideNames)
                .putBoolean(K_HIDE_TAB_COUNTS, hideTabCounts)
                .putInt(K_TAB_DISPLAY_MODE, clamp(tabDisplayMode, 0, 2))
                .putInt(K_THEME_MODE, clamp(themeMode, 0, 2))
                .putInt(K_GRID_COLS, clamp(gridCols, 0, 6))
                .putBoolean(K_HIDE_EMPTY_CATS, hideEmptyCats)
                .apply();
    }

    public void resetAppearanceToDefault() {
        saveAppearance(DEFAULT_GLASS_ON, DEFAULT_GLASS_FROST, DEFAULT_BG_ALPHA,
                DEFAULT_WALLPAPER_BG, DEFAULT_BLUR_RADIUS, DEFAULT_HIDE_NAMES,
                DEFAULT_HIDE_TAB_COUNTS, DEFAULT_TAB_DISPLAY_MODE, DEFAULT_THEME_MODE,
                DEFAULT_GRID_COLS, DEFAULT_HIDE_EMPTY_CATS);
        setAppCardAndPack(DEFAULT_APP_CARD_STYLE, DEFAULT_APP_CARD_ALPHA, DEFAULT_APP_ICON_PACK);
        setCustomWallpaperEnabled(DEFAULT_CUSTOM_WALLPAPER);
    }

    // Remote rules sync metadata (manual-only, zero background network)
    private static final String K_REMOTE_RULES_TIME = "remote_rules_sync_ms";
    private static final String K_REMOTE_RULES_SHA = "remote_rules_sha";
    private static final String K_REMOTE_RULES_SRC = "remote_rules_src";

    public long getRemoteRulesSyncMs() { return prefs.getLong(K_REMOTE_RULES_TIME, 0L); }
    public String getRemoteRulesSha() { return prefs.getString(K_REMOTE_RULES_SHA, ""); }
    public String getRemoteRulesSource() { return prefs.getString(K_REMOTE_RULES_SRC, ""); }
    public void saveRemoteRulesMeta(long syncMs, String sha256, String source) {
        prefs.edit()
                .putLong(K_REMOTE_RULES_TIME, syncMs)
                .putString(K_REMOTE_RULES_SHA, sha256 == null ? "" : sha256)
                .putString(K_REMOTE_RULES_SRC, source == null ? "" : source)
                .apply();
    }
    public void clearRemoteRulesMeta() {
        prefs.edit()
                .remove(K_REMOTE_RULES_TIME)
                .remove(K_REMOTE_RULES_SHA)
                .remove(K_REMOTE_RULES_SRC)
                .apply();
    }

    // ---- AI Config ----
    public int getAiProvider() { return clamp(prefs.getInt(K_AI_PROVIDER, 0), 0, AiClient.PROVIDER_NAMES.length - 1); }
    public String getAiBase() {
        int p = getAiProvider();
        return prefs.getString(K_AI_BASE, AiClient.PROVIDER_BASES[p]).trim();
    }
    public String getAiModel() {
        int p = getAiProvider();
        return prefs.getString(K_AI_MODEL, AiClient.PROVIDER_MODELS[p]).trim();
    }
    public String getAiInstruction() { return prefs.getString(K_AI_INSTRUCTION, "").trim(); }
    public boolean isAiJsonMode() { return prefs.getBoolean(K_AI_JSON_MODE, true); }
    public boolean isAiIncremental() { return prefs.getBoolean(K_AI_INCREMENTAL, true); }

    public void saveAiConfig(int provider, String base, String model, String key,
                             String instruction, boolean jsonMode, boolean incremental) {
        prefs.edit()
                .putInt(K_AI_PROVIDER, provider)
                .putString(K_AI_BASE, base == null ? "" : base.trim())
                .putString(K_AI_MODEL, model == null ? "" : model.trim())
                .putString(K_AI_INSTRUCTION, instruction == null ? "" : instruction.trim())
                .putBoolean(K_AI_JSON_MODE, jsonMode)
                .putBoolean(K_AI_INCREMENTAL, incremental)
                .apply();
        saveApiKey(key);
    }

    // ---- Per-app metadata ----
    public Set<String> getManualPkgs() {
        return new HashSet<>(prefs.getStringSet(K_MANUAL_PKGS, Collections.emptySet()));
    }

    public boolean isManual(String pkg) {
        return prefs.getStringSet(K_MANUAL_PKGS, Collections.emptySet()).contains(pkg);
    }

    public boolean isPinned(String pkg) {
        return prefs.getStringSet(K_PINNED_PKGS, Collections.emptySet()).contains(pkg);
    }

    public void setPinned(String pkg, boolean pinned) {
        Set<String> set = new HashSet<>(prefs.getStringSet(K_PINNED_PKGS, Collections.emptySet()));
        if (pinned) set.add(pkg); else set.remove(pkg);
        prefs.edit().putStringSet(K_PINNED_PKGS, set).apply();
    }

    public boolean isHidden(String pkg) {
        return prefs.getStringSet(K_HIDDEN_PKGS, Collections.emptySet()).contains(pkg);
    }

    public void setHidden(String pkg, boolean hidden) {
        Set<String> set = new HashSet<>(prefs.getStringSet(K_HIDDEN_PKGS, Collections.emptySet()));
        if (hidden) set.add(pkg); else set.remove(pkg);
        prefs.edit().putStringSet(K_HIDDEN_PKGS, set).apply();
    }

    public int getLaunchCount(String pkg) { return prefs.getInt("cnt_" + pkg, 0); }
    public long getLastLaunchMs(String pkg) { return prefs.getLong("last_" + pkg, 0L); }

    public void recordLaunch(String pkg) {
        int next = getLaunchCount(pkg) + 1;
        prefs.edit()
                .putInt("cnt_" + pkg, next)
                .putLong("last_" + pkg, System.currentTimeMillis())
                .apply();
    }

    /**
     * Resolves effective multi-tags for an app:
     * manual tags ("tags_<pkg>" or legacy "cat_<pkg>") -> AI category ("ai_cat_<pkg>") -> RuleEngine
     */
    public List<String> resolveTags(String label, String pkg, RuleEngine engine) {
        return resolveTags(label, pkg, engine, getCustomRules());
    }

    public List<String> resolveTags(String label, String pkg, RuleEngine engine, Map<String, String> customRules) {
        return resolveTags(label, pkg, engine, customRules, RuleEngine.APP_CATEGORY_UNDEFINED, false);
    }

    public List<String> resolveTags(String label, String pkg, RuleEngine engine, Map<String, String> customRules,
                                    int appCategory, boolean isSystemApp) {
        if (isManual(pkg)) {
            List<String> tags = readTagList("tags_" + pkg);
            if (!tags.isEmpty()) return tags;
            String legacy = RuleEngine.normalizeCategory(prefs.getString("cat_" + pkg, null));
            if (legacy != null && !legacy.isEmpty()) return Collections.singletonList(legacy);
        }
        String aiCat = RuleEngine.normalizeCategory(prefs.getString("ai_cat_" + pkg, null));
        if (aiCat != null && !aiCat.isEmpty()) {
            List<String> aiTags = readTagList("ai_tags_" + pkg);
            if (!aiTags.isEmpty()) return aiTags;
            return Collections.singletonList(aiCat);
        }
        return engine.categorizeTags(label, pkg, customRules, appCategory, isSystemApp);
    }

    public boolean hasAiCategory(String pkg) {
        return prefs.contains("ai_cat_" + pkg) || prefs.contains("ai_tags_" + pkg);
    }

    public void setManualTags(String pkg, List<String> tags) {
        Set<String> clean = new LinkedHashSet<>();
        if (tags != null) {
            for (String t : tags) {
                String n = RuleEngine.normalizeCategory(t);
                if (RuleEngine.isValidCategory(n)) clean.add(n);
            }
        }
        if (clean.isEmpty()) clean.add(RuleEngine.CAT_FALLBACK);
        Set<String> manual = getManualPkgs();
        manual.add(pkg);
        prefs.edit()
                .putString("tags_" + pkg, joinTags(clean))
                .putString("cat_" + pkg, clean.iterator().next())
                .putStringSet(K_MANUAL_PKGS, manual)
                .apply();
    }

    public void clearManualLock(String pkg) {
        Set<String> manual = getManualPkgs();
        manual.remove(pkg);
        prefs.edit()
                .remove("tags_" + pkg)
                .remove("cat_" + pkg)
                .putStringSet(K_MANUAL_PKGS, manual)
                .apply();
    }

    public void setAiCategory(String pkg, String category) {
        String norm = RuleEngine.normalizeCategory(category);
        if (!RuleEngine.isValidCategory(norm)) return;
        batchSetAiTags(Collections.singletonMap(pkg, Collections.singletonList(norm)));
    }

    public void batchSetAiCategories(Map<String, String> updates) {
        Map<String, List<String>> multi = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : updates.entrySet()) {
            String norm = RuleEngine.normalizeCategory(e.getValue());
            if (RuleEngine.isValidCategory(norm)) {
                multi.put(e.getKey(), Collections.singletonList(norm));
            }
        }
        batchSetAiTags(multi);
    }

    public void batchSetAiTags(Map<String, List<String>> updates) {
        SharedPreferences.Editor ed = prefs.edit();
        Set<String> dismissed = new HashSet<>(prefs.getStringSet(K_DISMISSED_DEFAULT_CATS, Collections.emptySet()));
        boolean dismissedChanged = false;
        for (Map.Entry<String, List<String>> e : updates.entrySet()) {
            Set<String> clean = new LinkedHashSet<>();
            if (e.getValue() != null) {
                for (String t : e.getValue()) {
                    String norm = RuleEngine.normalizeCategory(t);
                    if (RuleEngine.isValidCategory(norm)) clean.add(norm);
                }
            }
            if (clean.size() > 1) clean.remove(RuleEngine.CAT_FALLBACK);
            if (clean.isEmpty()) continue;
            for (String t : clean) {
                if (dismissed.remove(t)) dismissedChanged = true;
            }
            ed.putString("ai_cat_" + e.getKey(), clean.iterator().next());
            ed.putString("ai_tags_" + e.getKey(), joinTags(clean));
        }
        if (dismissedChanged) {
            ed.putStringSet(K_DISMISSED_DEFAULT_CATS, dismissed);
        }
        ed.apply();
    }

    public void removeTagFromApp(AppItem app, String tagToRemove) {
        if (app == null || tagToRemove == null) return;
        List<String> next = new ArrayList<>();
        for (String t : app.tags) {
            if (!tagToRemove.equals(t)) next.add(t);
        }
        if (next.isEmpty()) next.add(RuleEngine.CAT_FALLBACK);
        setManualTags(app.pkg, next);
    }

    public void unDismissCategory(String name) {
        if (name == null) return;
        Set<String> dismissed = new HashSet<>(prefs.getStringSet(K_DISMISSED_DEFAULT_CATS, Collections.emptySet()));
        if (dismissed.remove(name)) {
            prefs.edit().putStringSet(K_DISMISSED_DEFAULT_CATS, dismissed).apply();
        }
    }

    public boolean isV211FixDone() { return prefs.getBoolean(K_MIGRATED_V211, false); }
    public void markV211FixDone() { prefs.edit().putBoolean(K_MIGRATED_V211, true).apply(); }

    public void clearAiCategory(String pkg) {
        prefs.edit().remove("ai_cat_" + pkg).remove("ai_tags_" + pkg).apply();
    }

    public int clearAllAiCache() {
        int cleared = 0;
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : prefs.getAll().keySet()) {
            if (k.startsWith("ai_cat_") || k.startsWith("ai_tags_")) {
                ed.remove(k);
                if (k.startsWith("ai_cat_")) cleared++;
            }
        }
        ed.remove(K_AI_SNAPSHOT).apply();
        return cleared;
    }

    /**
     * Resets every classification-related setting back to built-in rules:
     * manual locks/tags, AI categories, custom keyword rules, category order/dismissed
     * categories and category icons. Appearance & AI connection settings are untouched.
     */
    public void resetClassificationState() {
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : new ArrayList<>(prefs.getAll().keySet())) {
            if (k.startsWith("tags_") || k.startsWith("cat_") || k.startsWith("ai_cat_")
                    || k.startsWith("ai_tags_")) {
                ed.remove(k);
            }
        }
        ed.remove(K_MANUAL_PKGS);
        ed.remove(K_CUSTOM_RULES);
        ed.remove(K_CAT_ORDER);
        ed.remove(K_DISMISSED_DEFAULT_CATS);
        ed.remove(K_AI_SNAPSHOT);
        ed.apply();
    }

    // ---- AI Snapshots (Undo / Rollback) ----
    public void saveAiSnapshot(Set<String> pkgsToTouch) {
        try {
            JSONObject snap = new JSONObject();
            for (String pkg : pkgsToTouch) {
                JSONObject entry = new JSONObject();
                String prevAi = prefs.getString("ai_cat_" + pkg, null);
                String prevTags = prefs.getString("ai_tags_" + pkg, null);
                entry.put("had", prevAi != null || prevTags != null);
                if (prevAi != null) entry.put("cat", prevAi);
                if (prevTags != null) entry.put("tags", prevTags);
                snap.put(pkg, entry);
            }
            prefs.edit().putString(K_AI_SNAPSHOT, snap.toString()).apply();
        } catch (Exception ignored) {}
    }

    public boolean hasAiSnapshot() {
        String s = prefs.getString(K_AI_SNAPSHOT, "");
        return s != null && !s.isEmpty();
    }

    public int undoLastAiSnapshot() {
        String raw = prefs.getString(K_AI_SNAPSHOT, "");
        if (raw == null || raw.isEmpty()) return 0;
        int restored = 0;
        try {
            JSONObject snap = new JSONObject(raw);
            JSONArray keys = snap.names();
            SharedPreferences.Editor ed = prefs.edit();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String pkg = keys.getString(i);
                    JSONObject entry = snap.optJSONObject(pkg);
                    if (entry == null) continue;
                    if (entry.optBoolean("had", false)) {
                        if (entry.has("cat")) {
                            ed.putString("ai_cat_" + pkg, entry.optString("cat", RuleEngine.CAT_FALLBACK));
                        } else {
                            ed.remove("ai_cat_" + pkg);
                        }
                        if (entry.has("tags")) {
                            ed.putString("ai_tags_" + pkg, entry.optString("tags", ""));
                        } else {
                            ed.remove("ai_tags_" + pkg);
                        }
                    } else {
                        ed.remove("ai_cat_" + pkg);
                        ed.remove("ai_tags_" + pkg);
                    }
                    restored++;
                }
            }
            ed.remove(K_AI_SNAPSHOT).apply();
        } catch (Exception ignored) {}
        return restored;
    }

    // ---- Category Order & Management ----
    public List<String> getCategoryOrder(RuleEngine engine, List<AppItem> apps) {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        Set<String> dismissed = prefs.getStringSet(K_DISMISSED_DEFAULT_CATS, Collections.emptySet());
        String saved = prefs.getString(K_CAT_ORDER, "");
        if (saved != null && !saved.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(saved);
                for (int i = 0; i < arr.length(); i++) {
                    String c = arr.optString(i, "").trim();
                    if (RuleEngine.isValidCategory(c)) ordered.add(c);
                }
            } catch (Exception ignored) {}
        }
        for (String c : engine.getDefaultCategories()) {
            if (!dismissed.contains(c)) ordered.add(c);
        }
        if (apps != null) {
            for (AppItem a : apps) {
                for (String t : a.tags) {
                    if (RuleEngine.isValidCategory(t)) ordered.add(t);
                }
            }
        }
        return new ArrayList<>(ordered);
    }

    public void saveCategoryOrder(List<String> order) {
        JSONArray arr = new JSONArray();
        for (String c : order) {
            if (RuleEngine.isValidCategory(c)) arr.put(c);
        }
        prefs.edit().putString(K_CAT_ORDER, arr.toString()).apply();
    }

    public void renameCategory(String oldName, String newName, RuleEngine engine, List<AppItem> apps) {
        String target = RuleEngine.normalizeCategory(newName);
        if (oldName == null || !RuleEngine.isValidCategory(target) || oldName.equals(target)) return;
        // Built-in fallback categories stay fixed so automatic classification always has a home.
        if (RuleEngine.CAT_FALLBACK.equals(oldName) || RuleEngine.CAT_SYSTEM_FALLBACK.equals(oldName)) return;
        SharedPreferences.Editor ed = prefs.edit();
        Map<String, ?> all = prefs.getAll();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            if (!(e.getValue() instanceof String)) continue;
            String v = (String) e.getValue();
            if (k.startsWith("cat_") || k.startsWith("ai_cat_")) {
                if (oldName.equals(v)) ed.putString(k, target);
            } else if (k.startsWith("tags_") || k.startsWith("ai_tags_")) {
                List<String> list = splitTags(v);
                boolean changed = false;
                LinkedHashSet<String> updated = new LinkedHashSet<>();
                for (String t : list) {
                    if (oldName.equals(t)) {
                        updated.add(target);
                        changed = true;
                    } else {
                        updated.add(t);
                    }
                }
                if (changed) ed.putString(k, joinTags(updated));
            }
        }
        // Update manual rules & order
        Map<String, String> cr = getCustomRules();
        boolean crChanged = false;
        for (Map.Entry<String, String> e : cr.entrySet()) {
            if (oldName.equals(e.getValue())) {
                e.setValue(target);
                crChanged = true;
            }
        }
        if (crChanged) ed.putString(K_CUSTOM_RULES, mapToJson(cr));

        List<String> order = getCategoryOrder(engine, apps);
        LinkedHashSet<String> nextOrder = new LinkedHashSet<>();
        for (String c : order) {
            nextOrder.add(oldName.equals(c) ? target : c);
        }
        JSONArray arr = new JSONArray();
        for (String c : nextOrder) arr.put(c);
        ed.putString(K_CAT_ORDER, arr.toString());

        Set<String> dismissed = new HashSet<>(prefs.getStringSet(K_DISMISSED_DEFAULT_CATS, Collections.emptySet()));
        if (engine.getDefaultCategories().contains(oldName)) dismissed.add(oldName);
        dismissed.remove(target);
        ed.putStringSet(K_DISMISSED_DEFAULT_CATS, dismissed);

        // Lock affected apps that came from built-in rule engine so rename sticks
        if (apps != null) {
            Set<String> manual = getManualPkgs();
            for (AppItem a : apps) {
                if (a.hasCategory(oldName)) {
                    LinkedHashSet<String> nextTags = new LinkedHashSet<>();
                    for (String t : a.tags) {
                        nextTags.add(oldName.equals(t) ? target : t);
                    }
                    if (nextTags.size() > 1) nextTags.remove(RuleEngine.CAT_FALLBACK);
                    a.setTags(nextTags);
                    if (manual.contains(a.pkg) || !hasAiCategory(a.pkg)) {
                        manual.add(a.pkg);
                        ed.putString("tags_" + a.pkg, joinTags(nextTags));
                        ed.putString("cat_" + a.pkg, nextTags.iterator().next());
                    } else {
                        ed.putString("ai_tags_" + a.pkg, joinTags(nextTags));
                        ed.putString("ai_cat_" + a.pkg, nextTags.iterator().next());
                    }
                }
            }
            ed.putStringSet(K_MANUAL_PKGS, manual);
        }
        ed.apply();
    }

    /**
     * One-tap low-friction delete for small/unwanted categories:
     * - Apps that also belong to other categories simply lose this tag (no forced re-bucket).
     * - Apps whose only tag is oldName move to "도구".
     * - AI-only apps stay unlocked (ai_tags_/ai_cat_ updated) so future AI runs can still refine them.
     */
    public int dissolveCategory(String oldName, RuleEngine engine, List<AppItem> apps) {
        if (oldName == null || RuleEngine.CAT_FALLBACK.equals(oldName)
                || RuleEngine.CAT_SYSTEM_FALLBACK.equals(oldName)) return 0;
        SharedPreferences.Editor ed = prefs.edit();
        Map<String, ?> all = prefs.getAll();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            if (!(e.getValue() instanceof String)) continue;
            String v = (String) e.getValue();
            if (k.startsWith("cat_") && !all.containsKey("tags_" + k.substring(4))) {
                if (oldName.equals(v)) ed.putString(k, RuleEngine.CAT_FALLBACK);
            } else if (k.startsWith("ai_cat_") && !all.containsKey("ai_tags_" + k.substring(7))) {
                if (oldName.equals(v)) ed.putString(k, RuleEngine.CAT_FALLBACK);
            } else if (k.startsWith("tags_") || k.startsWith("ai_tags_")) {
                List<String> list = splitTags(v);
                if (list.remove(oldName)) {
                    if (list.isEmpty()) list.add(RuleEngine.CAT_FALLBACK);
                    ed.putString(k, joinTags(list));
                    String primaryKey = (k.startsWith("tags_") ? "cat_" : "ai_cat_") + k.substring(k.startsWith("tags_") ? 5 : 8);
                    ed.putString(primaryKey, list.get(0));
                }
            }
        }
        Map<String, String> cr = getCustomRules();
        boolean crChanged = cr.entrySet().removeIf(en -> oldName.equals(en.getValue()));
        if (crChanged) ed.putString(K_CUSTOM_RULES, mapToJson(cr));

        int touched = 0;
        if (apps != null) {
            Set<String> manual = getManualPkgs();
            for (AppItem a : apps) {
                if (!a.hasCategory(oldName)) continue;
                touched++;
                LinkedHashSet<String> nextTags = new LinkedHashSet<>();
                for (String t : a.tags) {
                    if (!oldName.equals(t)) nextTags.add(t);
                }
                if (nextTags.isEmpty()) nextTags.add(RuleEngine.CAT_FALLBACK);
                a.setTags(nextTags);
                if (manual.contains(a.pkg) || !hasAiCategory(a.pkg)) {
                    manual.add(a.pkg);
                    ed.putString("tags_" + a.pkg, joinTags(nextTags));
                    ed.putString("cat_" + a.pkg, nextTags.iterator().next());
                } else {
                    ed.putString("ai_tags_" + a.pkg, joinTags(nextTags));
                    ed.putString("ai_cat_" + a.pkg, nextTags.iterator().next());
                }
            }
            ed.putStringSet(K_MANUAL_PKGS, manual);
        }

        List<String> order = getCategoryOrder(engine, apps);
        order.remove(oldName);
        JSONArray arr = new JSONArray();
        for (String c : order) {
            if (RuleEngine.isValidCategory(c)) arr.put(c);
        }
        ed.putString(K_CAT_ORDER, arr.toString());

        Set<String> dismissed = new HashSet<>(prefs.getStringSet(K_DISMISSED_DEFAULT_CATS, Collections.emptySet()));
        if (engine.getDefaultCategories().contains(oldName)) dismissed.add(oldName);
        ed.putStringSet(K_DISMISSED_DEFAULT_CATS, dismissed);
        ed.apply();
        return touched;
    }

    public void deleteOrMergeCategory(String oldName, String fallbackTarget, RuleEngine engine, List<AppItem> apps) {
        String target = (fallbackTarget == null || !RuleEngine.isValidCategory(fallbackTarget))
                ? RuleEngine.CAT_FALLBACK : fallbackTarget;
        renameCategory(oldName, target, engine, apps);
        List<String> order = getCategoryOrder(engine, apps);
        order.remove(oldName);
        saveCategoryOrder(order);
    }

    // ---- Custom Keyword Rules ----
    public Map<String, String> getCustomRules() {
        Map<String, String> map = new LinkedHashMap<>();
        String raw = prefs.getString(K_CUSTOM_RULES, "");
        if (raw == null || raw.isEmpty()) return map;
        try {
            JSONObject obj = new JSONObject(raw);
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i);
                    String v = obj.optString(k, "");
                    if (!k.trim().isEmpty() && RuleEngine.isValidCategory(v)) {
                        map.put(k.trim(), v.trim());
                    }
                }
            }
        } catch (Exception ignored) {}
        return map;
    }

    public void saveCustomRules(Map<String, String> rules) {
        prefs.edit().putString(K_CUSTOM_RULES, mapToJson(rules)).apply();
    }

    // ---- Widget Config ----
    public String getWidgetCategory(int widgetId) {
        return prefs.getString(K_WIDGET_PREFIX + widgetId, RuleEngine.TAB_COMMON);
    }

    public void setWidgetCategory(int widgetId, String category) {
        prefs.edit().putString(K_WIDGET_PREFIX + widgetId, category).apply();
    }

    public void removeWidgetCategory(int widgetId) {
        prefs.edit().remove(K_WIDGET_PREFIX + widgetId).apply();
    }

    // ---- JSON Backup / Restore (Never exports API key!) ----
    public String exportBackupJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("version", 2);
            root.put("exported_at", System.currentTimeMillis());

            JSONObject settings = new JSONObject();
            settings.put(K_GLASS_ON, isGlassOn());
            settings.put(K_GLASS_FROST, getFrost());
            settings.put(K_BG_ALPHA, getBgAlpha());
            settings.put(K_WALLPAPER_BG, isWallpaperBg());
            settings.put(K_BLUR_RADIUS, getBlurRadius());
            settings.put(K_HIDE_NAMES, isHideNames());
            settings.put(K_HIDE_TAB_COUNTS, isHideTabCounts());
            settings.put(K_TAB_DISPLAY_MODE, getTabDisplayMode());
            settings.put(K_APP_CARD_STYLE, getAppCardStyle());
            settings.put(K_APP_CARD_ALPHA, getAppCardAlpha());
            settings.put(K_APP_ICON_PACK, getAppIconPack());
            settings.put(K_THEME_MODE, getThemeMode());
            settings.put(K_GRID_COLS, getGridCols());
            settings.put(K_SORT_MODE, getSortMode());
            settings.put(K_HIDE_EMPTY_CATS, isHideEmptyCats());
            settings.put(K_EDGE_SIDE, getEdgeSide());
            settings.put(K_EDGE_Y_PCT, getEdgeYPct());
            settings.put(K_EDGE_ALPHA_PCT, getEdgeAlphaPct());
            settings.put(K_EDGE_HEIGHT_DP, getEdgeHeightDp());
            settings.put(K_EDGE_WIDTH_DP, getEdgeWidthDp());
            settings.put(K_EDGE_COLOR, getEdgeColorIdx());
            settings.put(K_AI_PROVIDER, getAiProvider());
            settings.put(K_AI_BASE, getAiBase());
            settings.put(K_AI_MODEL, getAiModel());
            settings.put(K_AI_INSTRUCTION, getAiInstruction());
            settings.put(K_AI_JSON_MODE, isAiJsonMode());
            settings.put(K_AI_INCREMENTAL, isAiIncremental());
            root.put("settings", settings);

            root.put("category_order", new JSONArray(prefs.getString(K_CAT_ORDER, "[]")));
            root.put("dismissed_default_cats", new JSONArray(prefs.getStringSet(K_DISMISSED_DEFAULT_CATS, Collections.emptySet())));
            root.put("custom_rules", new JSONObject(prefs.getString(K_CUSTOM_RULES, "{}")));
            root.put("manual_pkgs", new JSONArray(getManualPkgs()));
            root.put("pinned_pkgs", new JSONArray(prefs.getStringSet(K_PINNED_PKGS, Collections.emptySet())));
            root.put("hidden_pkgs", new JSONArray(prefs.getStringSet(K_HIDDEN_PKGS, Collections.emptySet())));

            JSONObject cats = new JSONObject();
            JSONObject aiCats = new JSONObject();
            JSONObject catIcons = new JSONObject();
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                if (!(e.getValue() instanceof String)) continue;
                String v = (String) e.getValue();
                if (k.startsWith("tags_") || k.startsWith("cat_")) {
                    if (k.startsWith("cat_icon_")) {
                        if (v.startsWith(CategoryIcons.PREFIX_VEC)) catIcons.put(k, v);
                    } else {
                        cats.put(k, v);
                    }
                } else if (k.startsWith("ai_cat_") || k.startsWith("ai_tags_")) {
                    aiCats.put(k, v);
                }
            }
            root.put("manual_tags", cats);
            root.put("ai_cats", aiCats);
            root.put("cat_icons", catIcons);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    public boolean importBackupJson(String jsonText) {
        try {
            JSONObject root = new JSONObject(jsonText);
            SharedPreferences.Editor ed = prefs.edit();
            JSONObject s = root.optJSONObject("settings");
            if (s != null) {
                if (s.has(K_GLASS_ON)) ed.putBoolean(K_GLASS_ON, s.optBoolean(K_GLASS_ON));
                if (s.has(K_GLASS_FROST)) ed.putInt(K_GLASS_FROST, clamp(s.optInt(K_GLASS_FROST), 0, 100));
                if (s.has(K_BG_ALPHA)) ed.putInt(K_BG_ALPHA, clamp(s.optInt(K_BG_ALPHA), 0, 100));
                if (s.has(K_WALLPAPER_BG)) ed.putBoolean(K_WALLPAPER_BG, s.optBoolean(K_WALLPAPER_BG));
                if (s.has(K_BLUR_RADIUS)) ed.putInt(K_BLUR_RADIUS, clamp(s.optInt(K_BLUR_RADIUS), 0, 120));
                if (s.has(K_HIDE_NAMES)) ed.putBoolean(K_HIDE_NAMES, s.optBoolean(K_HIDE_NAMES));
                if (s.has(K_HIDE_TAB_COUNTS)) ed.putBoolean(K_HIDE_TAB_COUNTS, s.optBoolean(K_HIDE_TAB_COUNTS));
                if (s.has(K_TAB_DISPLAY_MODE)) ed.putInt(K_TAB_DISPLAY_MODE, clamp(s.optInt(K_TAB_DISPLAY_MODE), 0, 2));
                if (s.has(K_APP_CARD_STYLE)) ed.putInt(K_APP_CARD_STYLE, clamp(s.optInt(K_APP_CARD_STYLE), 0, 1));
                if (s.has(K_APP_CARD_ALPHA)) ed.putInt(K_APP_CARD_ALPHA, clamp(s.optInt(K_APP_CARD_ALPHA), 0, 100));
                if (s.has(K_APP_ICON_PACK)) ed.putString(K_APP_ICON_PACK, s.optString(K_APP_ICON_PACK, ""));
                if (s.has(K_THEME_MODE)) ed.putInt(K_THEME_MODE, clamp(s.optInt(K_THEME_MODE), 0, 2));
                if (s.has(K_GRID_COLS)) ed.putInt(K_GRID_COLS, clamp(s.optInt(K_GRID_COLS), 0, 6));
                if (s.has(K_SORT_MODE)) ed.putInt(K_SORT_MODE, clamp(s.optInt(K_SORT_MODE), 0, 3));
                if (s.has(K_HIDE_EMPTY_CATS)) ed.putBoolean(K_HIDE_EMPTY_CATS, s.optBoolean(K_HIDE_EMPTY_CATS));
                if (s.has(K_EDGE_SIDE)) ed.putInt(K_EDGE_SIDE, clamp(s.optInt(K_EDGE_SIDE), 0, 1));
                if (s.has(K_EDGE_Y_PCT)) ed.putInt(K_EDGE_Y_PCT, clamp(s.optInt(K_EDGE_Y_PCT), 15, 85));
                if (s.has(K_EDGE_ALPHA_PCT)) ed.putInt(K_EDGE_ALPHA_PCT, clamp(s.optInt(K_EDGE_ALPHA_PCT), 0, 100));
                if (s.has(K_EDGE_HEIGHT_DP)) ed.putInt(K_EDGE_HEIGHT_DP, clamp(s.optInt(K_EDGE_HEIGHT_DP), 36, 200));
                if (s.has(K_EDGE_WIDTH_DP)) ed.putInt(K_EDGE_WIDTH_DP, clamp(s.optInt(K_EDGE_WIDTH_DP), 2, 20));
                if (s.has(K_EDGE_COLOR)) ed.putInt(K_EDGE_COLOR, clamp(s.optInt(K_EDGE_COLOR), 0, 4));
                if (s.has(K_AI_PROVIDER)) ed.putInt(K_AI_PROVIDER, s.optInt(K_AI_PROVIDER));
                if (s.has(K_AI_BASE)) ed.putString(K_AI_BASE, s.optString(K_AI_BASE));
                if (s.has(K_AI_MODEL)) ed.putString(K_AI_MODEL, s.optString(K_AI_MODEL));
                if (s.has(K_AI_INSTRUCTION)) ed.putString(K_AI_INSTRUCTION, s.optString(K_AI_INSTRUCTION));
                if (s.has(K_AI_JSON_MODE)) ed.putBoolean(K_AI_JSON_MODE, s.optBoolean(K_AI_JSON_MODE));
                if (s.has(K_AI_INCREMENTAL)) ed.putBoolean(K_AI_INCREMENTAL, s.optBoolean(K_AI_INCREMENTAL));
            }
            JSONArray order = root.optJSONArray("category_order");
            if (order != null) ed.putString(K_CAT_ORDER, order.toString());
            putStringSetFromArray(ed, K_DISMISSED_DEFAULT_CATS, root.optJSONArray("dismissed_default_cats"));
            JSONObject cr = root.optJSONObject("custom_rules");
            if (cr != null) ed.putString(K_CUSTOM_RULES, cr.toString());
            putStringSetFromArray(ed, K_MANUAL_PKGS, root.optJSONArray("manual_pkgs"));
            putStringSetFromArray(ed, K_PINNED_PKGS, root.optJSONArray("pinned_pkgs"));
            putStringSetFromArray(ed, K_HIDDEN_PKGS, root.optJSONArray("hidden_pkgs"));
            putStringsFromObj(ed, root.optJSONObject("manual_tags"));
            putStringsFromObj(ed, root.optJSONObject("ai_cats"));
            putStringsFromObj(ed, root.optJSONObject("cat_icons"));
            ed.apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---- Internal Helpers ----
    private List<String> readTagList(String key) {
        String raw = prefs.getString(key, "");
        return splitTags(raw);
    }

    private static List<String> splitTags(String raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String s : raw.split(",")) {
            String n = RuleEngine.normalizeCategory(s);
            if (RuleEngine.isValidCategory(n) && !out.contains(n)) out.add(n);
        }
        return out;
    }

    private static String joinTags(Iterable<String> tags) {
        StringBuilder sb = new StringBuilder();
        for (String t : tags) {
            if (sb.length() > 0) sb.append(',');
            sb.append(t);
        }
        return sb.toString();
    }

    private static String mapToJson(Map<String, String> map) {
        try {
            JSONObject obj = new JSONObject();
            for (Map.Entry<String, String> e : map.entrySet()) {
                obj.put(e.getKey(), e.getValue());
            }
            return obj.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private static void putStringSetFromArray(SharedPreferences.Editor ed, String key, JSONArray arr) {
        if (arr == null) return;
        Set<String> set = new HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "").trim();
            if (!s.isEmpty()) set.add(s);
        }
        ed.putStringSet(key, set);
    }

    private static void putStringsFromObj(SharedPreferences.Editor ed, JSONObject obj) {
        if (obj == null) return;
        JSONArray names = obj.names();
        if (names == null) return;
        for (int i = 0; i < names.length(); i++) {
            String k = names.optString(i, "");
            String v = obj.optString(k, "");
            if (!k.isEmpty() && !v.isEmpty()) ed.putString(k, v);
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
