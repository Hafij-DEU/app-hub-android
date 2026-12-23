package com.hafij.apphub;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The releases listed in CHANGELOG.md (bundled at build time) and when to show them. */
final class WhatsNew {
    private WhatsNew() {}

    /** The installed version and the three before it. */
    private static final int SHOWN = 4;
    private static final long NEW_FOR = 3 * 24 * 60 * 60 * 1000L;
    private static final String SEEN = "whats_new_version", SINCE = "whats_new_since";

    static final class Change {
        /** New, Improved, Fixed or Removed. */
        final String kind;
        final String text;

        Change(String kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    static final class Release {
        String version;
        String date;
        final List<Change> changes = new ArrayList<>();
    }

    static List<Release> load(Context c) {
        try {
            return parse(GitHub.readAll(c.getAssets().open("CHANGELOG.md")));
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    static List<Release> parse(String md) {
        List<Release> out = new ArrayList<>();
        Release cur = null;
        String kind = "New";
        for (String raw : md.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("## ")) {
                if (out.size() == SHOWN) break;
                String[] p = line.substring(3).split(" - ", 2);
                cur = new Release();
                cur.version = p[0].trim();
                cur.date = p.length > 1 ? p[1].trim() : "";
                out.add(cur);
            } else if (line.startsWith("### ")) {
                kind = line.substring(4).trim();
            } else if (cur != null && line.startsWith("- ")) {
                cur.changes.add(new Change(kind, line.substring(2).trim()));
            }
        }
        return out;
    }

    /**
     * Notes the first launch of this version. True when the list should open by itself: after an
     * update, but not on a new install. Call before anything else writes settings.
     */
    static boolean noteLaunch(Context c) {
        SharedPreferences p = Settings.prefs(c);
        if (BuildConfig.VERSION_NAME.equals(p.getString(SEEN, null))) return false;
        boolean newInstall = p.getAll().isEmpty();
        p.edit().putString(SEEN, BuildConfig.VERSION_NAME)
                .putLong(SINCE, System.currentTimeMillis()).apply();
        return !newInstall;
    }

    /** The NEW tags of the installed release disappear three days after its first launch. */
    static boolean tagsVisible(Context c) {
        long age = System.currentTimeMillis() - Settings.prefs(c).getLong(SINCE, 0);
        return age >= 0 && age < NEW_FOR;
    }
}
