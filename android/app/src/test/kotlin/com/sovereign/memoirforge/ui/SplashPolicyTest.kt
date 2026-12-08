// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Splash-screen policy (HuntingDog P6 layers 2+3): the system splash is
 * kept only while the vault is loading, and never past the bound — the
 * in-app loading screen takes over after that. The visual result itself
 * is a Moto G device leg (docs/specs/splash-screen.md).
 */
class SplashPolicyTest {

    @Test fun keepsSplashWhileLoadingBeforeBound() {
        assertTrue(SplashPolicy.shouldKeepSplash(loading = true, elapsedMs = 0L))
        assertTrue(SplashPolicy.shouldKeepSplash(loading = true, elapsedMs = 2999L))
    }

    @Test fun releasesSplashAtBoundEvenWhileLoading() {
        assertFalse(SplashPolicy.shouldKeepSplash(loading = true, elapsedMs = 3000L))
        assertFalse(SplashPolicy.shouldKeepSplash(loading = true, elapsedMs = 10_000L))
    }

    @Test fun releasesSplashWhenNotLoadingRegardlessOfElapsed() {
        assertFalse(SplashPolicy.shouldKeepSplash(loading = false, elapsedMs = 0L))
        assertFalse(SplashPolicy.shouldKeepSplash(loading = false, elapsedMs = 3000L))
    }

    @Test fun boundIsThreeSeconds() {
        // Startup model load can take seconds; 3 s is the most the system
        // splash ever covers before the in-app loading screen takes over.
        assertEquals(3000L, SplashPolicy.MAX_KEEP_MS)
    }

    @Test fun fadeOutIsSubSecond() {
        assertEquals(400, SplashPolicy.FADE_OUT_MS)
        assertTrue(SplashPolicy.FADE_OUT_MS < 1000)
    }
}
