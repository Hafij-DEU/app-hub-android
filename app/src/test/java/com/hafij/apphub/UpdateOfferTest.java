package com.hafij.apphub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class UpdateOfferTest {
    private static final String REPO = "Hafij-DEU/app-hub-android";
    private static final String SHA = "0123456789abcdef".repeat(4);

    @Test
    public void onceADayAndNeverASkippedVersion() {
        long day = UpdateOffer.DAY;
        assertTrue(UpdateOffer.due("1.5", null, null, 0, 10 * day));
        assertFalse(UpdateOffer.due("1.5", null, "1.5", 10 * day, 11 * day - 1));
        assertTrue(UpdateOffer.due("1.5", null, "1.5", 10 * day, 11 * day));
        assertTrue("another new version", UpdateOffer.due("1.6", null, "1.5", 10 * day, 10 * day + 1));
        assertTrue("clock set back", UpdateOffer.due("1.5", null, "1.5", 10 * day, day));
        assertFalse(UpdateOffer.due("1.5", "1.5", "1.5", 0, 99 * day));
        assertTrue(UpdateOffer.due("1.6", "1.5", "1.5", 0, 99 * day));
    }

    @Test
    public void anUpdateGoesOnAfterThePermissionOnlyForTheSameVersionAndSoon() {
        assertTrue(UpdateOffer.resumes("1.5", "1.5", 1000, 61_000));
        assertFalse("another version", UpdateOffer.resumes("1.6", "1.5", 1000, 61_000));
        assertFalse("nothing waits", UpdateOffer.resumes("1.5", null, 0, 1000));
        assertFalse("no update found", UpdateOffer.resumes(null, "1.5", 1000, 61_000));
        assertFalse("too long ago", UpdateOffer.resumes("1.5", "1.5", 0, UpdateOffer.DAY));
        assertFalse("clock set back", UpdateOffer.resumes("1.5", "1.5", 5000, 1000));
    }

    @Test
    public void onlyACheckedFileOfTheOwnRepoIsInstalled() {
        String url = "https://github.com/" + REPO + "/releases/download/v1.5/ReeforaHub.apk";
        assertTrue(UpdateOffer.canInstall(REPO, url, SHA));
        assertFalse(UpdateOffer.canInstall(REPO, url, null));
        assertFalse(UpdateOffer.canInstall(REPO, "https://example.com/ReeforaHub.apk", SHA));
        assertFalse(UpdateOffer.canInstall(REPO, url.replace("android/", "android-x/"), SHA));
        assertEquals(SHA, UpdateOffer.sha256("sha256:" + SHA));
        assertNull(UpdateOffer.sha256("sha256:12"));
        assertNull(UpdateOffer.sha256("sha512:" + SHA));
        assertNull(UpdateOffer.sha256(null));
    }

    @Test
    public void versionsCompareAsNumbers() {
        assertTrue(Versions.newer("1.10.0", "1.9.0"));
        assertTrue(Versions.newer("1.2.0", "1.2.0-nightly.5"));
        assertFalse(Versions.newer("1.2.0-beta", "1.2.0"));
        assertFalse(Versions.newer("1.2", "1.2.0"));
    }

    @Test
    public void notesAreBulletsAsPlainText() {
        assertEquals(Arrays.asList("Big thing", "two"), UpdateOffer.notes("## New\r\n- **Big** `thing`\r\ntext\r\n* two"));
        assertEquals(8, UpdateOffer.notes("- a\n".repeat(20)).size());
    }
}
