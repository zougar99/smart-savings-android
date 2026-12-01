package com.smartsavings.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test fun newerPatch() = assertTrue(GitHubUpdateChecker.isNewerVersion("1.2.1", "1.2.0"))
    @Test fun newerMinor() = assertTrue(GitHubUpdateChecker.isNewerVersion("1.3.0", "1.2.0"))
    @Test fun newerMajor() = assertTrue(GitHubUpdateChecker.isNewerVersion("2.0.0", "1.2.0"))
    @Test fun sameVersionNotNewer() = assertFalse(GitHubUpdateChecker.isNewerVersion("1.2.0", "1.2.0"))
    @Test fun olderNotNewer() = assertFalse(GitHubUpdateChecker.isNewerVersion("1.1.2", "1.2.0"))
    @Test fun tagVPrefixHandled() = assertTrue(GitHubUpdateChecker.isNewerVersion("v1.2.0", "1.1.2"))
    @Test fun shorterCurrentPadded() = assertTrue(GitHubUpdateChecker.isNewerVersion("1.2.1", "1.2"))
    @Test fun preReleaseSuffixTrimmed() = assertTrue(GitHubUpdateChecker.isNewerVersion("1.3.0-beta", "1.2.0"))
    @Test fun normalizeStripsTagAndSpaces() = org.junit.Assert.assertEquals("1.2.0", GitHubUpdateChecker.normalizeVersion(" v1.2.0 "))
}
