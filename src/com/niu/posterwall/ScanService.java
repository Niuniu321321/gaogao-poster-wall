package com.niu.posterwall;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Foreground service that keeps the process (and CPU) alive while a scan
 * runs, so scanning continues after switching apps or turning the screen
 * off. The scan itself still runs on MainActivity's pool in the same
 * process; this service owns the persistent progress notification, the
 * partial wake lock, and the shared stop flag the scan loop polls.
 */
public class ScanService extends Service {
    static final String ACTION_START = "com.niu.posterwall.SCAN_START";
    static final String ACTION_STOP = "com.niu.posterwall.SCAN_STOP";
    static final String EXTRA_STATUS = "status";
    private static final String CHANNEL_ID = "scan";
    private static final int NOTIF_ID = 1001;
    private static final int DONE_NOTIF_ID = 1002;

    // Shared scan state (same process as MainActivity).
    static volatile boolean running = false;
    static volatile boolean stopRequested = false;
    static volatile String statusText = "";
    private static volatile ScanService instance;

    private PowerManager.WakeLock wakeLock;
    private long lastNotifAt = 0;
    private String lastNotifText = "";

    // ---- Called from MainActivity ----

    /** Start foreground + wake lock. Safe to call when already running. */
    static void start(Context ctx, String status) {
        running = true;
        stopRequested = false;
        statusText = status == null ? "" : status;
        Intent i = new Intent(ctx, ScanService.class)
                .setAction(ACTION_START)
                .putExtra(EXTRA_STATUS, statusText);
        try {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Exception ignored) {
            // Foreground start refused (rare): scan still runs in-app.
        }
    }

    /** Progress update from the scan thread; throttled, no-op if service died. */
    static void update(String status) {
        if (status == null || status.isEmpty()) return;
        statusText = status;
        ScanService s = instance;
        if (s != null) s.showProgress(status, false);
    }

    /** Scan finished/stopped/failed: completion notification + shut down. */
    static void finish(Context ctx, String doneText) {
        running = false;
        statusText = "";
        ScanService s = instance;
        if (s != null) {
            s.showDone(doneText);
            s.releaseWakeLock();
            try { s.stopForeground(STOP_FOREGROUND_REMOVE); } catch (Exception ignored) {}
            s.stopSelf();
        } else if (doneText != null && !doneText.isEmpty()) {
            // Service never came up; still try to post the done notice.
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                ensureChannel(ctx);
                try { nm.notify(DONE_NOTIF_ID, buildDone(ctx, doneText)); }
                catch (Exception ignored) {}
            }
        }
    }

    static void requestStop() {
        stopRequested = true;
        update("正在停止扫描…");
    }

    // ---- Service lifecycle ----

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        ensureChannel(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            // Notification stop button: flag it; the scan loop polls the
            // flag between requests and winds down, then calls finish().
            requestStop();
            if (!running) { stopSelf(); return START_NOT_STICKY; }
            return START_STICKY;
        }
        // ACTION_START (or restart with null intent).
        running = true;
        String status = intent == null ? null : intent.getStringExtra(EXTRA_STATUS);
        if (status == null || status.isEmpty())
            status = statusText.isEmpty() ? "正在扫描…" : statusText;
        statusText = status;
        acquireWakeLock();
        try {
            Notification n = buildProgress(status);
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else
                startForeground(NOTIF_ID, n);
            lastNotifAt = System.currentTimeMillis();
            lastNotifText = status;
        } catch (Exception ignored) {
            // Keep going: wake lock + process priority from the attempt;
            // the in-app progress still works.
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        releaseWakeLock();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    // ---- Notification plumbing ----

    private static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "扫库",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("后台扫描片源的进度和完成提醒");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private PendingIntent openAppIntent() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // v0.7.15: with privacy lock + background masking on, the
    // notification shade / lock screen must not reveal library
    // details either: generic text + secret visibility.
    static boolean hideNotif(Context ctx) {
        try {
            android.content.SharedPreferences p =
                    ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE);
            return Core.shouldHideBackground(
                    p.getBoolean("pinOn", false)
                            && !p.getString("pinHash", "").isEmpty(),
                    p.getBoolean("hideBg", true));
        } catch (Throwable t) { return false; }
    }

    private Notification buildProgress(String status) {
        boolean hide = hideNotif(this);
        if (hide) status = "正在扫库，打开应用查看进度";
        Intent stop = new Intent(this, ScanService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("GAOGAO放映厅 · 正在扫库")
                .setContentText(status)
                .setStyle(new Notification.BigTextStyle().bigText(status))
                .setContentIntent(openAppIntent())
                .addAction(new Notification.Action.Builder(null, "停止扫描", stopPi).build())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(hide ? Notification.VISIBILITY_SECRET
                        : Notification.VISIBILITY_PRIVATE)
                .build();
    }

    private static Notification buildDone(Context ctx, String text) {
        boolean hide = hideNotif(ctx);
        if (hide) text = "扫库结束，打开应用查看";
        Intent open = new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 2, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
        return b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("GAOGAO放映厅 · 扫库结束")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setVisibility(hide ? Notification.VISIBILITY_SECRET
                        : Notification.VISIBILITY_PRIVATE)
                .build();
    }

    private void showProgress(String status, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && status.equals(lastNotifText)) return;
        if (!force && now - lastNotifAt < 1000) return; // at most 1/sec
        lastNotifAt = now;
        lastNotifText = status;
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(NOTIF_ID, buildProgress(status)); }
            catch (Exception ignored) {}
        }
    }

    private void showDone(String text) {
        if (text == null || text.isEmpty()) return;
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(DONE_NOTIF_ID, buildDone(this, text)); }
            catch (Exception ignored) {}
        }
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) return;
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                    "posterwall:scan");
            wakeLock.setReferenceCounted(false);
            // Cap at 2h so a wedged scan can't drain the battery forever;
            // the scan loop's own limits finish long before that.
            wakeLock.acquire(2 * 60 * 60 * 1000L);
        } catch (Exception ignored) {}
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) {}
        wakeLock = null;
    }
}
