package com.zhao.appdrawer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Externalized, JSON-driven classification rule engine supporting:
 * - Multi-tag exceptions (package/name exact or substring)
 * - Word-boundary regex tokens ("re:\\btim\\b") to prevent false positives like "timer" -> "社交聊天"
 * - User-defined custom rules overriding built-in rules
 * Pure Java (org.json only) so it can be unit-tested directly on JVM.
 */
public class RuleEngine {
    public static final String TAB_ALL = "전체";
    public static final String TAB_COMMON = "자주 쓰는 앱";
    public static final String TAB_RECENT = "최근";
    public static final String TAB_HIDDEN = "숨긴 앱";
    /** Deterministic fallback category for apps that match no rule or system category. */
    public static final String CAT_FALLBACK = "도구";
    /** Deterministic fallback for unmatched system apps (ApplicationInfo.FLAG_SYSTEM). */
    public static final String CAT_SYSTEM_FALLBACK = "시스템";
    /** Android ApplicationInfo.CATEGORY_* numeric values (minSdk 26). */
    public static final int APP_CATEGORY_VIDEO = 0;
    public static final int APP_CATEGORY_AUDIO = 1;
    public static final int APP_CATEGORY_GAME = 2;
    public static final int APP_CATEGORY_IMAGE = 3;
    public static final int APP_CATEGORY_SOCIAL = 4;
    public static final int APP_CATEGORY_NEWS = 5;
    public static final int APP_CATEGORY_MAPS = 6;
    public static final int APP_CATEGORY_PRODUCTIVITY = 7;
    public static final int APP_CATEGORY_ACCESSIBILITY = 8;
    public static final int APP_CATEGORY_UNDEFINED = -1;

    public static final class ExceptionRule {
        public final String matchLower;
        public final List<String> tags;
        public ExceptionRule(String matchLower, List<String> tags) {
            this.matchLower = matchLower;
            this.tags = tags;
        }
    }

    private static final class Token {
        final String literalLower;
        final Pattern regex; // non-null if rule starts with "re:"
        Token(String raw) {
            if (raw.startsWith("re:")) {
                this.literalLower = null;
                this.regex = Pattern.compile(raw.substring(3), Pattern.CASE_INSENSITIVE);
            } else {
                this.literalLower = raw.toLowerCase(Locale.ROOT);
                this.regex = null;
            }
        }
        boolean matches(String haystackLower) {
            if (regex != null) {
                return regex.matcher(haystackLower).find();
            }
            return haystackLower.contains(literalLower);
        }
    }

    private final List<String> defaultCategories = new ArrayList<>();
    private final List<ExceptionRule> exceptions = new ArrayList<>();
    private final LinkedHashMap<String, List<Token>> rules = new LinkedHashMap<>();

    public RuleEngine() {}

    public static RuleEngine fromJson(String jsonText) {
        RuleEngine engine = new RuleEngine();
        engine.loadJson(jsonText);
        return engine;
    }

    public void loadJson(String jsonText) {
        defaultCategories.clear();
        exceptions.clear();
        rules.clear();
        try {
            JSONObject root = new JSONObject(jsonText);
            JSONArray cats = root.optJSONArray("categories");
            if (cats != null) {
                for (int i = 0; i < cats.length(); i++) {
                    String c = cats.optString(i, "").trim();
                    if (!c.isEmpty() && !defaultCategories.contains(c)) {
                        defaultCategories.add(c);
                    }
                }
            }
            JSONArray exc = root.optJSONArray("exceptions");
            if (exc != null) {
                for (int i = 0; i < exc.length(); i++) {
                    JSONObject obj = exc.optJSONObject(i);
                    if (obj == null) continue;
                    String match = obj.optString("match", "").trim().toLowerCase(Locale.ROOT);
                    JSONArray tagArr = obj.optJSONArray("tags");
                    if (match.isEmpty() || tagArr == null) continue;
                    List<String> tags = new ArrayList<>();
                    for (int j = 0; j < tagArr.length(); j++) {
                        String t = normalizeCategory(tagArr.optString(j, ""));
                        if (t != null && !t.isEmpty() && !tags.contains(t)) {
                            tags.add(t);
                        }
                    }
                    if (!tags.isEmpty()) {
                        exceptions.add(new ExceptionRule(match, tags));
                    }
                }
            }
            JSONObject ruleObj = root.optJSONObject("rules");
            if (ruleObj != null) {
                List<String> order = new ArrayList<>();
                JSONArray orderArr = root.optJSONArray("rule_order");
                if (orderArr != null) {
                    for (int i = 0; i < orderArr.length(); i++) {
                        String k = orderArr.optString(i, "");
                        if (!k.isEmpty() && !order.contains(k)) order.add(k);
                    }
                }
                JSONArray keys = ruleObj.names();
                if (keys != null) {
                    for (int i = 0; i < keys.length(); i++) {
                        String k = keys.optString(i, "");
                        if (!k.isEmpty() && !order.contains(k)) order.add(k);
                    }
                }
                for (String cat : order) {
                    JSONArray arr = ruleObj.optJSONArray(cat);
                    if (arr == null) continue;
                    List<Token> tokens = new ArrayList<>();
                    for (int j = 0; j < arr.length(); j++) {
                        String raw = arr.optString(j, "").trim();
                        if (!raw.isEmpty()) {
                            tokens.add(new Token(raw));
                        }
                    }
                    rules.put(cat, tokens);
                }
            }
        } catch (Exception ignored) {
            if (defaultCategories.isEmpty()) {
                Collections.addAll(defaultCategories,
                        "소셜·메신저", "쇼핑·결제", "금융·은행", "지도·교통", "영상·음악",
                        "사진·편집", "업무·학습", "AI·생산성", "게임", "생활서비스",
                        "도구", "시스템", "Google 앱");
            }
        }
    }

    public List<String> getDefaultCategories() {
        return new ArrayList<>(defaultCategories);
    }

    public int getCategoryCount() {
        return defaultCategories.size();
    }

    public int getExceptionCount() {
        return exceptions.size();
    }

    public int getTokenCount() {
        int total = 0;
        for (List<Token> list : rules.values()) {
            total += list.size();
        }
        return total;
    }

    /**
     * Validates candidate remote rule JSON before saving/activating it.
     * Prevents captive-portal HTML, truncated payloads, or bad regexes from replacing built-in rules.
     */
    public static boolean isValidRulesJson(String jsonText) {
        if (jsonText == null) return false;
        int bytes = jsonText.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (bytes < 1024 || bytes > 512 * 1024) return false;
        try {
            JSONObject root = new JSONObject(jsonText);
            JSONArray cats = root.optJSONArray("categories");
            JSONArray exc = root.optJSONArray("exceptions");
            JSONObject ruleObj = root.optJSONObject("rules");
            if (cats == null || cats.length() < 5) return false;
            if (exc == null || exc.length() < 10) return false;
            if (ruleObj == null || ruleObj.length() < 5) return false;
            // Verify every regex token compiles cleanly
            JSONArray keys = ruleObj.names();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String cat = keys.optString(i, "");
                    if (!isValidCategory(cat)) return false;
                    JSONArray arr = ruleObj.optJSONArray(cat);
                    if (arr == null) return false;
                    for (int j = 0; j < arr.length(); j++) {
                        String raw = arr.optString(j, "").trim();
                        if (raw.startsWith("re:")) {
                            Pattern.compile(raw.substring(3), Pattern.CASE_INSENSITIVE);
                        }
                    }
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public ExceptionRule matchException(String label, String pkg) {
        String safeLabel = label == null ? "" : label;
        String safePkg = pkg == null ? "" : pkg;
        String combined = safeLabel.toLowerCase(Locale.ROOT) + " " + safePkg.toLowerCase(Locale.ROOT);
        ExceptionRule best = null;
        for (ExceptionRule ex : exceptions) {
            if (combined.contains(ex.matchLower)) {
                if (best == null || ex.matchLower.length() > best.matchLower.length()) {
                    best = ex;
                }
            }
        }
        return best;
    }

    /**
     * Classifies an app into one or more categories using:
     * custom rules -> exceptions -> ordered rules -> Android ApplicationInfo.category
     * -> deterministic fallback (시스템 for system apps, otherwise 도구). Never "기타".
     */
    public List<String> categorizeTags(String label, String pkg, Map<String, String> customRules) {
        return categorizeTags(label, pkg, customRules, APP_CATEGORY_UNDEFINED, false);
    }

    public List<String> categorizeTags(String label, String pkg, Map<String, String> customRules,
                                       int appCategory, boolean isSystemApp) {
        String safeLabel = label == null ? "" : label;
        String safePkg = pkg == null ? "" : pkg;
        String labelLower = safeLabel.toLowerCase(Locale.ROOT);
        String pkgLower = safePkg.toLowerCase(Locale.ROOT);
        String combined = labelLower + " " + pkgLower;

        // 1. User-defined custom keyword -> category rules take highest priority
        if (customRules != null && !customRules.isEmpty()) {
            Set<String> matched = new LinkedHashSet<>();
            for (Map.Entry<String, String> e : customRules.entrySet()) {
                String kw = e.getKey() == null ? "" : e.getKey().trim().toLowerCase(Locale.ROOT);
                String cat = normalizeCategory(e.getValue());
                if (!kw.isEmpty() && isValidCategory(cat) && combined.contains(kw)) {
                    matched.add(cat);
                }
            }
            if (!matched.isEmpty()) {
                return new ArrayList<>(matched);
            }
        }

        // 2. Exceptions sorted by specificity (match longest first inside same pass)
        ExceptionRule best = matchException(safeLabel, safePkg);
        if (best != null) {
            return new ArrayList<>(best.tags);
        }

        // 3. Ordered category rules with regex word-boundary support
        for (Map.Entry<String, List<Token>> entry : rules.entrySet()) {
            for (Token token : entry.getValue()) {
                if (token.matches(combined)) {
                    return Collections.singletonList(entry.getKey());
                }
            }
        }

        // 4. Android built-in ApplicationInfo.category as a smart fallback
        String mapped = mapAppCategory(appCategory);
        if (mapped != null && (defaultCategories.isEmpty() || defaultCategories.contains(mapped))) {
            return Collections.singletonList(mapped);
        }

        // 5. Deterministic fallback: never leave an app unclassified / no "기타" bucket
        if (isSystemApp) {
            return Collections.singletonList(CAT_SYSTEM_FALLBACK);
        }
        return Collections.singletonList(CAT_FALLBACK);
    }

    public static String mapAppCategory(int appCategory) {
        switch (appCategory) {
            case APP_CATEGORY_VIDEO:
            case APP_CATEGORY_AUDIO:
                return "영상·음악";
            case APP_CATEGORY_GAME:
                return "게임";
            case APP_CATEGORY_IMAGE:
                return "사진·편집";
            case APP_CATEGORY_SOCIAL:
                return "소셜·메신저";
            case APP_CATEGORY_NEWS:
                return "생활서비스";
            case APP_CATEGORY_MAPS:
                return "지도·교통";
            case APP_CATEGORY_PRODUCTIVITY:
                return "업무·학습";
            case APP_CATEGORY_ACCESSIBILITY:
                return CAT_FALLBACK;
            default:
                return null;
        }
    }

    public String categorizePrimary(String label, String pkg) {
        return categorizeTags(label, pkg, null).get(0);
    }

    public String categorizePrimary(String label, String pkg, int appCategory, boolean isSystemApp) {
        return categorizeTags(label, pkg, null, appCategory, isSystemApp).get(0);
    }

    public static String normalizeCategory(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if ("工具系统".equals(trimmed)) return "도구";
        // Retired generic bucket: treat stored "기타" values as invalid so the app is re-resolved.
        if ("기타".equals(trimmed) || "其他".equals(trimmed)) return null;
        if ("null".equalsIgnoreCase(trimmed)) return null;
        return trimmed;
    }

    /**
     * Batch category move: maps every valid package to the target category as a single
     * manual tag list (the same shape {@code PrefsStore.setManualTags} stores for a
     * single-app manual edit). Duplicate/blank packages and invalid categories are dropped.
     */
    public static Map<String, List<String>> buildBatchCategoryAssignments(List<String> pkgs, String category) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        String norm = normalizeCategory(category);
        if (norm == null || !isValidCategory(norm) || pkgs == null) return out;
        for (String pkg : pkgs) {
            if (pkg == null || pkg.trim().isEmpty()) continue;
            out.put(pkg, Collections.singletonList(norm));
        }
        return out;
    }

    /** Korean-friendly confirmation toast for a batch category move (으로/로 chosen by final consonant). */
    public static String formatBatchCategoryMoveToast(int count, String category) {
        if (category == null || category.isEmpty()) return count + "개 앱의 분류를 바꿨어요";
        char last = category.charAt(category.length() - 1);
        boolean hasBatchim = last >= 0xAC00 && last <= 0xD7A3 && ((last - 0xAC00) % 28 != 0);
        return count + "개 앱을 '" + category + "'" + (hasBatchim ? "으로" : "로") + " 이동했어요";
    }

    public static boolean isValidCategory(String cat) {
        if (cat == null) return false;
        String t = cat.trim();
        if (t.isEmpty() || t.length() > 12) return false;
        if ("null".equalsIgnoreCase(t)) return false;
        if ("기타".equals(t) || "其他".equals(t)) return false;
        if (TAB_ALL.equals(t) || TAB_COMMON.equals(t) || TAB_RECENT.equals(t) || TAB_HIDDEN.equals(t)) {
            return false;
        }
        return !t.contains("\n") && !t.contains("\r") && !t.contains("{") && !t.contains("}") && !t.contains(",");
    }
}
