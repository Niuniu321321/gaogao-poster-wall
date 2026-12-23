package com.niu.posterwall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** PackageInstaller session callback (v0.7.30, session-only).
 *  STATUS_PENDING_USER_ACTION carries the system confirm intent:
 *  hand it to the foreground MainActivity listener first (background
 *  startActivity from a receiver is blocked on modern Android /
 *  OnePlus), and only fall back to launching it here when no
 *  activity is listening. Every status is recorded in prefs. */
public class InstallReceiver extends BroadcastReceiver {
    public static final String ACTION = "com.niu.posterwall.INSTALL_RESULT";
    public interface Listener {
        void onInstallStatus(int status, String msg, Intent confirm);
    }
    public static volatile Listener listener;
    public static volatile Intent pendingConfirm;

    @Override public void onReceive(Context ctx, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        String msg = intent.getStringExtra(
                PackageInstaller.EXTRA_STATUS_MESSAGE);
        Intent confirm = null;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) pendingConfirm = confirm;
        }
        try {
            ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit()
                    .putInt("install_status", status)
                    .putString("install_msg", msg == null ? "" : msg)
                    .putLong("install_at", System.currentTimeMillis())
                    .apply();
        } catch (Exception ignored) {}
        Listener l = listener;
        if (l != null) {
            l.onInstallStatus(status, msg, confirm);
        } else if (confirm != null) {
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(confirm); } catch (Exception ignored) {}
        }
    }
}
