package com.hafij.apphub;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class InstallSessionsTest {
    private static final long MIN = 60_000, NOW = 1000 * MIN;

    @Test
    public void aNewInstallReplacesTheOldOneOfTheSameApp() {
        assertTrue(InstallSessions.outdated("a", "a", true, NOW, NOW));
        assertTrue("unknown app", InstallSessions.outdated(null, "a", true, NOW, NOW));
    }

    @Test
    public void anotherAppsInstallStaysWhileItCanBeConfirmed() {
        assertFalse(InstallSessions.outdated("b", "a", true, NOW - 900 * MIN, NOW));
        assertFalse("just tapped", InstallSessions.outdated("b", "a", false, NOW - 5 * MIN, NOW));
    }

    @Test
    public void anInstallNobodyCanConfirmIsClosed() {
        assertTrue(InstallSessions.outdated("b", "a", false, NOW - 31 * MIN, NOW));
        assertTrue("age unknown", InstallSessions.outdated("b", "a", false, 0, NOW));
        assertTrue("clock set back", InstallSessions.outdated("b", "a", false, NOW + MIN, NOW));
    }
}
