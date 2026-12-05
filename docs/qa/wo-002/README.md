# WO-002 QA Evidence

Device: Motorola Moto G (2025), `ZT4222BMWN`, Android 16/API 36.

| Gate | Result | Evidence |
| --- | --- | --- |
| JVM tests | 154 passed, 0 failed/errors/skipped | `jvm-summary.json`, `junit/` |
| APK/lint | Assembly passed; 0 lint errors, 14 warnings | `jvm-summary.json` |
| Device install/deep links | All three screens passed | `device-smoke.json` |
| Real screenshots | Captured directly with targeted ADB | `orb.png`, `vault.png`, `settings.png` |
| Crash/loader/SQLite checks | 0/0/0 | `logcat.txt` |
| Native original-clip playback | Play control reached Stop original audio | `../../WO-002_IMPLEMENTATION.md` |
| Speaking interruption | SPEAKING/Interrupt → recording/Finish turn | `barge-in.json` |
| Home-stop | Active recording stopped; no new partial file or held focus | `home-stop.json` |

Final APK SHA-256: `4be33bd113eb09ae9c75c78f1d3f311b8d5fb341972c8ab89598c05e2262c0a2`.

The three `HWUI` optional-hook warnings in the device log are OEM graphics messages, not hidden app loader failures. `logcat-initial.txt` preserves the earlier startup trace; `logcat.txt` and `device-smoke.json` are the final APK's smoke run.

Screenshots contain only the test interview and default persona. The original audio remains in app-private storage on the phone; no `.m4a` is included here. Recognition accuracy is deliberately marked `FUZZY`, and no partial transcript was substituted for a completed result.
