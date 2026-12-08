# Splash screen — HuntingDog P6 three layers (MemoirForge)

Glenn's call, main chat 7 Dec 2026 ~22:16 CST: every app gets a custom
startup splash screen, HuntingDog P6 as the template. Built in the PR that
carries this file (branch `splash/startup-screens`).

## What already existed (found live, not assumed)

MemoirForge was halfway there before this PR:

- **Layer 2, partial** — `res/values-v31/themes.xml` set
  `windowSplashScreenBackground` to `@drawable/bg_splash_title` and
  `windowSplashScreenAnimatedIcon` to `@drawable/ic_splash_emblem` on
  `Theme.MemoirForge`. Two defects: the background attribute takes a
  **color**, not a drawable (the platform ignores a drawable there), and
  the activity never called `installSplashScreen()`, so there was no
  keep-on-screen control.
- **Layer 3, built** — `MainActivity.SplashLoading`: full-bleed
  `bg_loading_transition` + `ic_splash_emblem` (132 dp) + gold spinner +
  "Preparing your vault", shown while `StudioState.loading`. It hard-cut
  to the main screen when loading finished.
- **Layer 1, missing** — no launcher theme with a `windowBackground`
  drawable; the activity used `Theme.MemoirForge` directly, so on
  API 26–30 (minSdk 26 — there is no system splash there) cold start
  showed the theme default (black) until the first frame.

## What this PR builds (all three layers)

1. **Layer 1 — launch window background.**
   `res/drawable/splash_launch_background.xml` (layer-list): obsidian
   `#121318` + `bg_splash_title` full-bleed. Applied via the Starting
   theme's `android:windowBackground`, so API 26–30 cold start shows
   the title art immediately, never plain black.
2. **Layer 2 — SplashScreen API.**
   New dependency `androidx.core:core-splashscreen:1.0.1`
   (`android/app/build.gradle.kts`). New `Theme.MemoirForge.Starting`
   (parent `Theme.SplashScreen`) in `res/values/themes.xml`:
   `windowSplashScreenBackground` = obsidian (color — fixes the old
   drawable misuse), `windowSplashScreenAnimatedIcon` =
   `ic_splash_emblem`, `windowSplashScreenIconBackgroundColor` =
   obsidian (the emblem's baked dark background blends into it),
   `postSplashScreenTheme` = `Theme.MemoirForge`, plus the layer-1
   `windowBackground`. `MainActivity` is themed with it in the manifest
   and calls `installSplashScreen()` before `super.onCreate()`.
   Keep-on-screen: `SplashPolicy.shouldKeepSplash(loading, elapsed)` —
   kept only while the vault loads, bounded by `MAX_KEEP_MS = 3000`.
   Startup init loads a GGUF model (`MemoirStudio.initialize`), which
   can take seconds; holding the system splash for the whole load would
   look frozen, so after 3 s the splash dismisses and the in-app
   loading screen takes over. A stuck vault-open can never hold the
   launch hostage. The old `res/values-v31/themes.xml` is deleted —
   its only content was the defective splash attrs.
3. **Layer 3 — launch composable, fade.**
   `SplashLoading` is now kept mounted over the content inside an
   `AnimatedVisibility` and fades out over `FADE_OUT_MS = 400` when
   loading ends, instead of a hard cut. No Lottie, no Coil, no video
   player: no animation asset exists for them, and no new dependency
   was added for an asset that does not exist. The animation is the
   spinner + the fade, and it lasts seconds (bounded by the load),
   never indefinite.

## Assets — what exists vs what needs designing

All art is Glenn's supplied assets v0.1.0 (verified in the repo and in
`~/workspace/sovereign-memoirforge-docs/assets-v0.1.0/manifests/assets_manifest.json`).
**No logo was invented; nothing was fetched from the web.**

| Asset | Path | Size | Used for |
| --- | --- | --- | --- |
| Title art (open book, glowing orb, no text) | `android/app/src/main/res/drawable-nodpi/bg_splash_title.webp` | 768×1376 | Layer 1 window background |
| Emblem (gold pen nib in orb, sound-wave rings) | `android/app/src/main/res/drawable-nodpi/ic_splash_emblem.webp` | 512×512 | Layers 2 + 3 icon |
| Loading art (gold ring, sparkles) | `android/app/src/main/res/drawable-nodpi/bg_loading_transition.webp` | 768×1376 | Layer 3 background |
| Palette | `android/app/src/main/res/values/colors.xml` (new) | obsidian `#121318`, espresso `#1B1917`, gold `#E2B466`, amber `#F29E38`, parchment `#F4EDE1` | Splash themes |

**Nothing needs designing.** The emblem is the existing logo drawable,
wired as-is. No branding image: `windowSplashScreenBrandingImage` is
left unset because no branding asset exists — inventing one is out of
scope; if Glenn wants a bottom branding mark on the system splash,
that is a separate design task.

## Red-light / dark variants

**MemoirForge has no red-light mode.** Grep over `android/app/src/main`
finds no night-mode handling, no `values-night`, no red-light theme —
the app hardcodes a dark color scheme (`MainActivity`:
`darkColorScheme`, obsidian background). So there is no red-light
splash variant to build, and none was invented. All three layers are
dark (obsidian) only, matching the app. If a red-light mode is added
to the app later, the splash needs a red-light Starting theme + a
red-light launch background at that time.

## Tests

- `android/app/src/test/kotlin/com/sovereign/memoirforge/ui/SplashPolicyTest.kt`
  (JVM, runs in CI): keep while loading before the bound, release at
  3000 ms even while loading, release when not loading, bound = 3000,
  fade = 400 ms.
- No local build was possible on this VM (no Java/Android SDK); CI
  (`testDebugUnitTest lintDebug assembleDebug`) is the verification
  gate, as before.

## Device leg — Moto G (UNVERIFIED, spec only)

Run on the Moto G 2025 (Android 16) from a cold start (force-stop the
app first, then launch from the launcher):

1. **No white/black flash.** Launcher tap → title art immediately
   (layer 1); no plain white or black frame at any point.
2. **System splash (API 31+).** Obsidian background + gold emblem,
   centered; emblem not clipped oddly by the icon mask; no branding
   strip at the bottom (none configured).
3. **Bound.** With a model installed, the system splash dismisses
   within ~3 s even if the vault is still loading; the in-app loading
   screen (ring art + emblem + spinner + "Preparing your vault") takes
   over until the Orb appears.
4. **Fade.** The loading screen fades into the Orb over ~400 ms — no
   hard cut, no flicker.
5. **Title art.** Check `bg_splash_title` for visible stretch on the
   19.5:9 screen (it is drawn full-bleed from a 768×1376 source; the
   art has no text, so mild stretch should be invisible — confirm).
6. **Rotation.** Rotate during the loading screen; no crash, no
   stuck splash (config change recreates the activity; the ViewModel
   and the voice turn survive it).
7. **Pre-31 sanity (if a test device exists).** On API 26–30 the
   launch background is the only splash — title art from tap to
   first frame.
