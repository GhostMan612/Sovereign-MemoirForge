// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

/**
 * Splash-screen policy (HuntingDog P6 layers 2+3) — pure decision logic,
 * JVM-tested in SplashPolicyTest; the Android calls live in MainActivity.
 *
 * The system splash (SplashScreen API) is kept on screen only while the
 * vault is still loading AND only up to [MAX_KEEP_MS]. Startup init loads
 * a GGUF model (MemoirStudio.initialize), which can take seconds on a
 * cold start — holding the system splash for the whole load would look
 * frozen. After the bound the splash dismisses and the in-app
 * [SplashLoading] screen (bg_loading_transition + emblem + spinner +
 * "Preparing your vault") takes over the wait, fading out over
 * [FADE_OUT_MS] when loading completes. The bound also guarantees a
 * stuck vault-open can never hold the launch hostage.
 */
object SplashPolicy {
    /** Longest the system splash is ever kept on screen (3 s). */
    const val MAX_KEEP_MS = 3000L

    /** Fade-out of the in-app loading screen into the main screen. */
    const val FADE_OUT_MS = 400

    /**
     * True while the system splash should stay: still loading, and the
     * bound has not elapsed. False as soon as loading finishes, or once
     * [elapsedMs] reaches [MAX_KEEP_MS] — whichever comes first.
     */
    fun shouldKeepSplash(loading: Boolean, elapsedMs: Long): Boolean =
        loading && elapsedMs < MAX_KEEP_MS
}
