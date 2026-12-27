package com.hafij.apphub;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** Finds the newest release with an installable APK for each app. */
final class Updates {
    private Updates() {}

    private static final String[] ABIS = {"arm64-v8a", "armeabi-v7a", "x86_64", "x86"};

    /** How far back to look for an APK: this many pages of GitHub.PAGE_SIZE releases. */
    private static final int MAX_PAGES = 5;

    static void refreshInstalled(Context c, AppEntry e) {
        e.installedVersion = null;
        if (e.pkg == null) return;
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(e.pkg, 0);
            e.installedVersion = info.versionName == null ? "?" : info.versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
    }

    static void check(Context c, AppEntry e) {
        refreshInstalled(c, e);
        e.error = null;
        e.staleNote = null;
        try {
            boolean pre = e.prerelease || Settings.includePrerelease(c);
            e.release = null;
            e.asset = null;
            e.sums = null;
            // A repo shared with desktop apps can have many newer releases without an APK, so
            // keep looking further back until one turns up.
            for (int page = 1; page <= MAX_PAGES && e.release == null; page++) {
                GitHub.Response r = GitHub.releases(c, e, page, pre);
                if (r.staleNote != null) e.staleNote = r.staleNote;
                JSONArray list = new JSONArray(r.body);
                pick(e, list, pre);
                if (list.length() < GitHub.PAGE_SIZE) break;
            }
            if (e.release == null) e.error = "No release with an APK yet";
        } catch (IOException ex) {
            e.error = ex.getMessage();
        } catch (JSONException ex) {
            e.error = "Bad answer from GitHub";
        } catch (RuntimeException ex) {
            // One app's bad answer must not stop App Hub or the other checks.
            e.error = "Check failed: " + ex.getMessage();
        }
    }

    static void checkAll(Context c, List<AppEntry> apps) {
        Catalog.refreshRemote(c);
        for (AppEntry e : apps) check(c, e);
        Settings.prefs(c).edit().putLong("last_check", System.currentTimeMillis()).apply();
    }

    private static void pick(AppEntry e, JSONArray releases, boolean pre) throws JSONException {
        for (int i = 0; i < releases.length(); i++) {
            JSONObject r = releases.getJSONObject(i);
            if (r.optBoolean("draft")) continue;
            if (r.optBoolean("prerelease") && !pre) continue;
            AppEntry.Release rel = new AppEntry.Release();
            rel.tag = r.optString("tag_name");
            if (!tagMatches(e, rel.tag)) continue;
            rel.name = r.optString("name", rel.tag);
            rel.body = r.optString("body", "");
            rel.htmlUrl = r.optString("html_url");
            rel.published = r.optString("published_at", "");
            rel.version = Versions.fromTag(rel.tag);
            JSONArray assets = r.optJSONArray("assets");
            if (assets == null) continue;
            for (int k = 0; k < assets.length(); k++) {
                JSONObject a = assets.getJSONObject(k);
                AppEntry.Asset as = new AppEntry.Asset();
                as.name = a.optString("name");
                as.url = a.optString("browser_download_url");
                as.size = a.optLong("size");
                as.sha256 = UpdateOffer.sha256(a.optString("digest"));
                rel.assets.add(as);
            }
            AppEntry.Asset best = bestApk(rel, e.assetPrefix);
            if (best == null) continue;
            // GitHub's list is not strictly newest first (a repo with desktop and Android tags
            // can list an older APK release above a newer one), so keep the highest version.
            if (e.release != null && !Versions.newer(rel.version, e.release.version)) continue;
            e.release = rel;
            e.asset = best;
            e.sums = null;
            for (AppEntry.Asset a : rel.assets) {
                if (a.name.toUpperCase(Locale.ROOT).startsWith("SHA256SUMS")) e.sums = a;
            }
        }
    }

    static boolean tagMatches(AppEntry e, String tag) {
        return e.tagPrefix == null || tag.startsWith(e.tagPrefix);
    }

    /** Device ABI build first, then a universal/plain build. Builds for other ABIs never match. */
    static AppEntry.Asset bestApk(AppEntry.Release rel, String assetPrefix) {
        String[] supported = Build.SUPPORTED_ABIS;
        String prefix = assetPrefix == null ? null : assetPrefix.toLowerCase(Locale.ROOT);
        AppEntry.Asset best = null;
        int bestScore = -1;
        for (AppEntry.Asset a : rel.assets) {
            String n = a.name.toLowerCase(Locale.ROOT);
            if (!n.endsWith(".apk")) continue;
            if (prefix != null && !n.startsWith(prefix)) continue;
            String abi = abiOf(n);
            int score;
            if (abi == null) {
                score = 10;
            } else {
                int idx = indexOf(supported, abi);
                if (idx < 0) continue;
                score = 100 - idx;
            }
            if (score > bestScore) {
                bestScore = score;
                best = a;
            }
        }
        return best;
    }

    private static String abiOf(String name) {
        if (name.contains("x86_64")) return "x86_64";
        for (String abi : ABIS) {
            if (name.contains(abi)) return abi;
        }
        if (name.contains("arm64")) return "arm64-v8a";
        return null;
    }

    private static int indexOf(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(v)) return i;
        return -1;
    }
}
