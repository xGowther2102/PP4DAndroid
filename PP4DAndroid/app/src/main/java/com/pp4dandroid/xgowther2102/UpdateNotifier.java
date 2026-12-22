package com.pp4dandroid.xgowther2102;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Optional system notification when a new PP4DAndroid GitHub release is found.
 * Ported from PDG3Android.
 */
public final class UpdateNotifier {
    public static final String CHANNEL_ID = "pp4d_updates";
    public static final int NOTIF_ID = 4001;
    public static final String EXTRA_OPEN_UPDATES = "pp4d_open_updates";
    private static final String PREFS_NAME = "pp4d_updates";

    private UpdateNotifier() {}

    public static boolean hasPermission(Context ctx) {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED;
    }

    public static void ensureChannel(Context ctx, boolean es) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                es ? "Actualizaciones de PP4DAndroid" : "PP4DAndroid Updates",
                NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription(es
                ? "Avisos opcionales cuando sale una nueva versi\u00F3n en GitHub."
                : "Optional alerts when a new release is published on GitHub.");
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) {}
    }

    public static void postUpdateNotification(Context ctx, UpdateChecker.Result res, boolean es) {
        if (ctx == null || res == null || !res.ok || !res.updateAvailable) return;
        if (!hasPermission(ctx)) return;

        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String tag = (res.latestTag != null) ? res.latestTag.trim() : "";
        if (!tag.isEmpty() && tag.equals(prefs.getString("last_notified_tag", ""))) return;

        ensureChannel(ctx, es);
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            Intent intent = new Intent(ctx, LauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra(EXTRA_OPEN_UPDATES, true);
            PendingIntent pi = PendingIntent.getActivity(ctx, NOTIF_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            String title = es ? "Nueva versi\u00F3n disponible" : "New version available";
            String body = tag.isEmpty()
                ? (es ? "Hay una actualizaci\u00F3n de PP4DAndroid lista." : "A PP4DAndroid update is available.")
                : (es ? ("PP4DAndroid " + tag + " lista. Toca para ver los cambios.")
                      : ("PP4DAndroid " + tag + " is out. Tap to view changes."));

            Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
            b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(pi);

            nm.notify(NOTIF_ID, b.build());
            if (!tag.isEmpty()) prefs.edit().putString("last_notified_tag", tag).apply();
        } catch (RuntimeException ignored) {}
    }
}
