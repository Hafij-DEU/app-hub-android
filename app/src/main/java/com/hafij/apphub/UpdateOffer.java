package com.hafij.apphub;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** When Reefora Hub offers its own new version by itself: once a day, never a skipped version. */
final class UpdateOffer {
    private UpdateOffer() {}

    /** Prefs key of the switch in Settings. */
    static final String CHECK = "own_update_check";
    private static final String SKIPPED = "offer_skipped", VERSION = "offer_version", SHOWN = "offer_shown",
            WAITING = "offer_waiting", WAITING_SINCE = "offer_waiting_since";
    private static final long WAIT = 30 * 60 * 1000L;
    static final long DAY = 24 * 60 * 60 * 1000L;
    private static final int NOTES = 8;

    static boolean enabled(Context c) {
        return Settings.prefs(c).getBoolean(CHECK, true);
    }

    static boolean due(Context c, String version) {
        SharedPreferences p = Settings.prefs(c);
        return due(version, p.getString(SKIPPED, null), p.getString(VERSION, null), p.getLong(SHOWN, 0),
                System.currentTimeMillis());
    }

    static boolean due(String version, String skipped, String shownVersion, long shown, long now) {
        if (version.equals(skipped)) return false;
        return !version.equals(shownVersion) || now < shown || now - shown >= DAY;
    }

    static void shown(Context c, String version) {
        Settings.prefs(c).edit().putString(VERSION, version).putLong(SHOWN, System.currentTimeMillis()).apply();
    }

    static void skip(Context c, String version) {
        Settings.prefs(c).edit().putString(SKIPPED, version).apply();
    }

    /**
     * Remembers the update that waits for Android's install permission, or forgets it (null).
     * Android 11+ may end this app when the permission is given, so memory alone is not enough.
     */
    static void waiting(Context c, String version) {
        Settings.prefs(c).edit().putString(WAITING, version)
                .putLong(WAITING_SINCE, System.currentTimeMillis()).apply();
    }

    /** True once, when {@code version} is the update that was waiting for the permission. */
    static boolean takeWaiting(Context c, String version) {
        SharedPreferences p = Settings.prefs(c);
        String waiting = p.getString(WAITING, null);
        if (waiting == null) return false;
        long since = p.getLong(WAITING_SINCE, 0);
        p.edit().remove(WAITING).remove(WAITING_SINCE).apply();
        return resumes(version, waiting, since, System.currentTimeMillis());
    }

    static boolean resumes(String version, String waiting, long since, long now) {
        return waiting != null && waiting.equals(version) && now >= since && now - since < WAIT;
    }

    /** The APK is a file of this repo's release, and GitHub gives its SHA-256. */
    static boolean canInstall(String repo, String url, String sha256) {
        return sha256 != null && url != null && url.startsWith("https://github.com/" + repo + "/releases/download/");
    }

    /** The hash in GitHub's {@code digest} ("sha256:" and 64 hex digits), or null. */
    static String sha256(String digest) {
        return digest != null && digest.matches("sha256:[0-9a-fA-F]{64}")
                ? digest.substring(7).toLowerCase(java.util.Locale.ROOT) : null;
    }

    static String page(String repo, String tag) {
        return "https://github.com/" + repo + "/releases/tag/" + tag;
    }

    /** The first bullet lines of the release notes as plain text. */
    static List<String> notes(String md) {
        List<String> out = new ArrayList<>();
        for (String raw : md.split("\n")) {
            String line = raw.trim();
            if (!line.matches("[-*] .*")) continue;
            out.add(line.substring(2).replace("**", "").replace("`", "").trim());
            if (out.size() == NOTES) break;
        }
        return out;
    }
}
