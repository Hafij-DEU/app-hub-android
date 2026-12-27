package com.hafij.apphub;

import android.content.Context;
import android.content.pm.PackageInstaller;
import android.os.Build;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Closes install sessions of this app that are of no use any more. */
final class InstallSessions {
    private InstallSessions() {}

    /**
     * Android allows an app only about 50 open sessions and then refuses new ones ("Too many active
     * sessions for UID"). A session that waits for the user's OK stays open for days, so those that
     * nobody can confirm any more are closed before a new one is made.
     */
    static void closeOld(Context c, PackageInstaller pi, String pkg) {
        Set<Integer> shown = Notify.confirming(c);
        long now = System.currentTimeMillis();
        for (PackageInstaller.SessionInfo old : pi.getMySessions()) {
            int id = old.getSessionId();
            long created = Build.VERSION.SDK_INT >= 30 ? old.getCreatedMillis() : 0;
            if (outdated(old.getAppPackageName(), pkg, shown.contains(id), created, now)) abandon(c, pi, id);
        }
    }

    /**
     * Whether an open session is of no use: a new one for the same app replaces it, or its
     * notification is gone. Just after a tap on the notification Android's own screen may still be
     * open, so a recent session of another app stays.
     */
    static boolean outdated(String sessionPkg, String newPkg, boolean notificationShown, long created, long now) {
        if (sessionPkg == null || sessionPkg.equals(newPkg)) return true;
        if (notificationShown) return false;
        return now < created || now - created > TimeUnit.MINUTES.toMillis(30);
    }

    static void abandon(Context c, PackageInstaller pi, int id) {
        try {
            pi.abandonSession(id);
        } catch (RuntimeException ignored) {
            // Already finished or gone.
        }
        Notify.cancel(c, id);
    }
}
