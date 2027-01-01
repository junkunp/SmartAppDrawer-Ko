package com.zhao.appdrawer;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Immutable-friendly representation of a launchable app entry in the drawer.
 */
public class AppItem {
    public String pkg;
    public String activityName;
    public String label;
    public String labelLower;
    public String pkgLower;
    public String pinyinFull;
    public String pinyinInitials;
    public final Set<String> tags = new LinkedHashSet<>();
    public String primaryCategory = "기타";
    public boolean manualLocked;
    public boolean pinned;
    public boolean hidden;
    public int launchCount;
    public long lastLaunchMs;
    public long systemLastUsedMs;
    public long systemForegroundMs;
    public long installTimeMs;
    public double smartScore;

    public AppItem() {}

    public AppItem(String pkg, String activityName, String label) {
        this.pkg = pkg == null ? "" : pkg;
        this.activityName = activityName == null ? "" : activityName;
        this.label = label == null ? this.pkg : label;
        this.labelLower = this.label.toLowerCase(java.util.Locale.ROOT);
        this.pkgLower = this.pkg.toLowerCase(java.util.Locale.ROOT);
        this.pinyinFull = "";
        this.pinyinInitials = "";
    }

    public void setTags(Iterable<String> newTags) {
        tags.clear();
        if (newTags != null) {
            for (String t : newTags) {
                if (t != null && !t.trim().isEmpty()) {
                    tags.add(t.trim());
                }
            }
        }
        if (tags.isEmpty()) {
            tags.add("기타");
        }
        primaryCategory = tags.iterator().next();
    }

    public void setSingleCategory(String category) {
        tags.clear();
        String c = (category == null || category.trim().isEmpty()) ? "기타" : category.trim();
        tags.add(c);
        primaryCategory = c;
    }

    public boolean hasCategory(String category) {
        return category != null && tags.contains(category);
    }

    public String formattedTags() {
        StringBuilder sb = new StringBuilder();
        for (String t : tags) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(t);
        }
        return sb.toString();
    }
}
