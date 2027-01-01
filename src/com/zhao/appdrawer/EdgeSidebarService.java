package com.zhao.appdrawer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Optional floating edge handle that lets users swipe inward or tap from any screen
 * to open the smart app drawer (requires explicit SYSTEM_ALERT_WINDOW permission).
 * Uses a silent low-priority foreground notification to prevent background killing
 * and an invisible >=16dp grab zone around a customizable slim color pill.
 */
public class EdgeSidebarService extends Service {
    private static final String CHANNEL_ID = "edge_handle_keepalive";
    private static final int NOTIF_ID = 201;

    public static final String[] COLOR_LABELS = {
            "Google 블루(기본)", "소프트 그레이", "틸 청록", "코랄 레드", "옵시디언 블랙"
    };
    public static final int[] COLOR_RGB = {
            0x1A73E8, 0xE8EAED, 0x0E7C86, 0xEA4335, 0x1F2937
    };

    private WindowManager wm;
    private View handleView;

    public static int resolveColor(int colorIdx, int alphaPct) {
        int idx = Math.max(0, Math.min(COLOR_RGB.length - 1, colorIdx));
        int rgb = COLOR_RGB[idx];
        int alpha = Math.round(Math.max(0, Math.min(100, alphaPct)) * 2.55f);
        return Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        promoteToForeground();
        rebuildHandle();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        removeHandle();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    private void promoteToForeground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "엣지 핸들 상시 실행", NotificationManager.IMPORTANCE_MIN);
                ch.setShowBadge(false);
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
            }
            Intent openIntent = new Intent(this, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(this, 0, openIntent, piFlags);

            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CHANNEL_ID)
                    : new Notification.Builder(this);
            nb.setSmallIcon(R.drawable.ic_tile_drawer)
                    .setContentTitle("스마트 앱 서랍 · 엣지 핸들 준비됨")
                    .setContentText("화면 가장자리를 밀어 언제든 앱 서랍을 엽니다")
                    .setOngoing(true)
                    .setContentIntent(pi);

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, nb.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, nb.build());
            }
        } catch (Throwable ignored) {
            // Keep overlay running even if a specific ROM restricts FGS promotion
        }
    }

    private void removeHandle() {
        if (wm != null && handleView != null) {
            try { wm.removeView(handleView); } catch (Throwable ignored) {}
            handleView = null;
        }
    }

    private void rebuildHandle() {
        removeHandle();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;

        PrefsStore prefs = new PrefsStore(this);
        boolean isLeft = prefs.getEdgeSide() == 1;
        int yPct = prefs.getEdgeYPct();
        int alphaPct = prefs.getEdgeAlphaPct();
        int heightDp = prefs.getEdgeHeightDp();
        int widthDp = prefs.getEdgeWidthDp();
        int colorIdx = prefs.getEdgeColorIdx();

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int visualW = Math.max(1, Math.round(widthDp * dm.density));
        int visualH = Math.round(heightDp * dm.density);
        // Keep a comfortable invisible thumb hit zone even when the visual pill is slim or transparent
        int touchW = Math.round(Math.max(widthDp, 16) * dm.density);
        int yOffset = Math.round((dm.heightPixels * (yPct / 100f)) - dm.heightPixels / 2f);

        FrameLayout container = new FrameLayout(this);
        container.setContentDescription("스마트 앱 서랍 열기");

        View pill = new View(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(resolveColor(colorIdx, alphaPct));
        float r = Math.min(visualW, 8f * dm.density);
        bg.setCornerRadii(isLeft
                ? new float[]{0, 0, r, r, r, r, 0, 0}
                : new float[]{r, r, 0, 0, 0, 0, r, r});
        pill.setBackground(bg);

        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(visualW, visualH);
        pillLp.gravity = (isLeft ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
        container.addView(pill, pillLp);

        int type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                touchW, visualH, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = (isLeft ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
        lp.y = yOffset;

        container.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            boolean launched;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    launched = false;
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE && !launched) {
                    float dx = e.getRawX() - downX;
                    if ((isLeft && dx > 28 * dm.density) || (!isLeft && dx < -28 * dm.density)) {
                        launched = true;
                        openDrawer();
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP && !launched) {
                    openDrawer();
                    return true;
                }
                return false;
            }
        });

        try {
            wm.addView(container, lp);
            handleView = container;
        } catch (Throwable ignored) {}
    }

    private void openDrawer() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("focus_search", false);
        try {
            startActivity(intent);
        } catch (Throwable ignored) {}
    }
}
