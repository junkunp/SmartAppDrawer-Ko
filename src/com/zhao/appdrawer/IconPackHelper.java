package com.zhao.appdrawer;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lightweight ADW/Nova/Lawnchair-compatible third-party Icon Pack loader.
 * Parses appfilter.xml (ComponentInfo -> drawable) and optional iconback/iconmask/iconupon.
 */
public final class IconPackHelper {

    public static final class IconPackInfo {
        public final String packageName;
        public final String label;

        public IconPackInfo(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }
    }

    private static final String[] THEME_ACTIONS = {
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.gau.go.launcherex.theme"
    };

    private final Context ctx;
    private String loadedPkg = "";
    private Resources packRes;
    private final Map<String, String> componentMap = new HashMap<>();
    private final Map<String, String> packageMap = new HashMap<>();
    private final List<String> iconBacks = new ArrayList<>();
    private String iconMask = "";
    private String iconUpon = "";
    private float iconScale = 1.0f;

    public IconPackHelper(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public static List<IconPackInfo> scanInstalledIconPacks(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, IconPackInfo> found = new LinkedHashMap<>();
        for (String action : THEME_ACTIONS) {
            try {
                List<ResolveInfo> list = pm.queryIntentActivities(new Intent(action), 0);
                for (ResolveInfo ri : list) {
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg == null || found.containsKey(pkg)) continue;
                    CharSequence lbl = ri.loadLabel(pm);
                    found.put(pkg, new IconPackInfo(pkg, lbl != null ? lbl.toString() : pkg));
                }
            } catch (Throwable ignored) {}
        }
        return new ArrayList<>(found.values());
    }

    public synchronized void ensureLoaded(String pkg) {
        if (pkg == null) pkg = "";
        if (pkg.equals(loadedPkg)) return;
        loadedPkg = pkg;
        packRes = null;
        componentMap.clear();
        packageMap.clear();
        iconBacks.clear();
        iconMask = "";
        iconUpon = "";
        iconScale = 1.0f;

        if (pkg.isEmpty()) return;
        try {
            PackageManager pm = ctx.getPackageManager();
            packRes = pm.getResourcesForApplication(pkg);
            int xmlId = packRes.getIdentifier("appfilter", "xml", pkg);
            if (xmlId != 0) {
                try (XmlResourceParser xrp = packRes.getXml(xmlId)) {
                    parseAppFilter(xrp);
                }
                return;
            }
            try (InputStream is = packRes.getAssets().open("appfilter.xml")) {
                XmlPullParserFactory f = XmlPullParserFactory.newInstance();
                XmlPullParser xpp = f.newPullParser();
                xpp.setInput(is, "UTF-8");
                parseAppFilter(xpp);
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {
            packRes = null;
        }
    }

    private void parseAppFilter(XmlPullParser parser) throws Exception {
        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                String tag = parser.getName();
                if ("item".equals(tag)) {
                    String comp = parser.getAttributeValue(null, "component");
                    String draw = parser.getAttributeValue(null, "drawable");
                    if (comp != null && draw != null && !draw.isEmpty()) {
                        String norm = normalizeComponent(comp);
                        if (!norm.isEmpty()) {
                            componentMap.put(norm, draw);
                            int slash = norm.indexOf('/');
                            if (slash > 0) {
                                String pkgOnly = norm.substring(0, slash);
                                if (!packageMap.containsKey(pkgOnly)) {
                                    packageMap.put(pkgOnly, draw);
                                }
                            }
                        }
                    }
                } else if ("iconback".equals(tag)) {
                    for (int i = 0; i < parser.getAttributeCount(); i++) {
                        String v = parser.getAttributeValue(i);
                        if (v != null && !v.isEmpty()) iconBacks.add(v);
                    }
                } else if ("iconmask".equals(tag)) {
                    String v = parser.getAttributeValue(null, "img1");
                    if (v == null && parser.getAttributeCount() > 0) v = parser.getAttributeValue(0);
                    if (v != null) iconMask = v;
                } else if ("iconupon".equals(tag)) {
                    String v = parser.getAttributeValue(null, "img1");
                    if (v == null && parser.getAttributeCount() > 0) v = parser.getAttributeValue(0);
                    if (v != null) iconUpon = v;
                } else if ("scale".equals(tag)) {
                    String v = parser.getAttributeValue(null, "factor");
                    if (v != null) {
                        try {
                            iconScale = Math.max(0.4f, Math.min(1.2f, Float.parseFloat(v)));
                        } catch (NumberFormatException ignored) {}
                    }
                }
            }
            event = parser.next();
        }
    }

    private static String normalizeComponent(String raw) {
        String s = raw.trim();
        if (s.startsWith("ComponentInfo{") && s.endsWith("}")) {
            s = s.substring("ComponentInfo{".length(), s.length() - 1);
        }
        return s.toLowerCase(Locale.ROOT);
    }

    public synchronized Drawable loadIcon(String iconPackPkg, String appPkg, String activityName) {
        if (iconPackPkg == null || iconPackPkg.isEmpty() || appPkg == null) return null;
        ensureLoaded(iconPackPkg);
        if (packRes == null) return null;

        String drawName = null;
        if (activityName != null && !activityName.isEmpty()) {
            String fullCls = activityName.startsWith(".") ? (appPkg + activityName) : activityName;
            drawName = componentMap.get((appPkg + "/" + fullCls).toLowerCase(Locale.ROOT));
            if (drawName == null) {
                drawName = componentMap.get((appPkg + "/" + activityName).toLowerCase(Locale.ROOT));
            }
        }
        if (drawName == null) {
            drawName = packageMap.get(appPkg.toLowerCase(Locale.ROOT));
        }
        if (drawName == null) return null;

        int resId = packRes.getIdentifier(drawName, "drawable", loadedPkg);
        if (resId == 0) return null;
        try {
            return packRes.getDrawable(resId, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Applies iconback / iconmask / iconupon / scale from the active icon pack to an unthemed app bitmap.
     */
    public synchronized Bitmap applyFallbackMask(String iconPackPkg, Bitmap rawBmp, int sizePx) {
        if (rawBmp == null || iconPackPkg == null || iconPackPkg.isEmpty()) return rawBmp;
        ensureLoaded(iconPackPkg);
        if (packRes == null || (iconBacks.isEmpty() && iconMask.isEmpty() && iconUpon.isEmpty())) {
            return rawBmp;
        }
        try {
            Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            if (!iconBacks.isEmpty()) {
                int idx = Math.abs(rawBmp.hashCode()) % iconBacks.size();
                Drawable back = loadPackDrawable(iconBacks.get(idx));
                if (back != null) {
                    back.setBounds(0, 0, sizePx, sizePx);
                    back.draw(c);
                }
            }

            Bitmap fg = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas fgC = new Canvas(fg);
            int scaled = Math.round(sizePx * iconScale);
            int pad = (sizePx - scaled) / 2;
            fgC.drawBitmap(rawBmp,
                    new Rect(0, 0, rawBmp.getWidth(), rawBmp.getHeight()),
                    new Rect(pad, pad, pad + scaled, pad + scaled), p);

            if (!iconMask.isEmpty()) {
                Drawable maskD = loadPackDrawable(iconMask);
                if (maskD != null) {
                    Bitmap maskBmp = drawableToBitmap(maskD, sizePx);
                    if (maskBmp != null) {
                        Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                        mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
                        fgC.drawBitmap(maskBmp, 0, 0, mp);
                        maskBmp.recycle();
                    }
                }
            }
            c.drawBitmap(fg, 0, 0, p);
            fg.recycle();

            if (!iconUpon.isEmpty()) {
                Drawable upon = loadPackDrawable(iconUpon);
                if (upon != null) {
                    upon.setBounds(0, 0, sizePx, sizePx);
                    upon.draw(c);
                }
            }
            return out;
        } catch (Throwable ignored) {
            return rawBmp;
        }
    }

    private Drawable loadPackDrawable(String name) {
        if (packRes == null || name == null || name.isEmpty()) return null;
        int id = packRes.getIdentifier(name, "drawable", loadedPkg);
        if (id == 0) return null;
        try {
            return packRes.getDrawable(id, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap drawableToBitmap(Drawable d, int px) {
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b.getWidth() == px && b.getHeight() == px) return b.copy(Bitmap.Config.ARGB_8888, false);
        }
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        d.setBounds(0, 0, px, px);
        d.draw(canvas);
        return bmp;
    }
}
