# Voice teardown probe (M-06) — Moto G procedure

- **What it measures:** `VoiceOrbController.onStop()` teardown-to-IDLE wall
  time during an active STT turn, on the Moto G (2025). The controller logs
  `stopNow teardown took <N> ms` (`MemoirForgeVoice` tag) from its injected
  clock; the number is **recorded in `device-smoke.json`, never asserted**.
- **Why recorded, not asserted:** there is no SLA for the voice path in the
  book — the `<500 ms` abort SLA is the GGUF cancel SLA, asserted by
  `scripts/wo003-benchmark.ps1` and the smoke script's GGUF cancel probe.
  The voice number is a baseline measurement. A JVM number is never
  asserted either: the JVM fakes tear down synchronously and would prove
  nothing.
- **Why the probe is best-effort:** the measurement is only meaningful as an
  *STT-teardown* number when the home press lands while the recognizer is
  actually mid-turn. If the clip is silent or STT fails fast, the same log
  line still fires but measures an idle teardown — a lower bound, not the
  STT number. An `inconclusive` result is a probe outcome, not a failure.

## Automated (scripted)

```powershell
.\scripts\wo004-device-smoke.ps1 -ProbeVoiceTeardown
```

The script grants `RECORD_AUDIO`, opens the orb, taps **Record memory**,
waits 3 s, taps **Finish turn** (starts the STT turn), presses home
(`MainActivity.onStop` → `model.onStop()` → `controller.onStop()` →
`stopNow()`), then reads the last `stopNow teardown took … ms` line from
logcat into `device-smoke.json` as `voice_teardown_probe`. Any missing
button or missing log line is recorded as `inconclusive` and never fails
the run. For the GGUF half, pass `-Model <path-to-.gguf>` in the same run.

## Manual (same steps by hand)

1. Install the debug APK, grant the mic permission
   (`adb shell pm grant com.sovereign.memoirforge android.permission.RECORD_AUDIO`).
2. Open the orb, tap **Record memory**, speak a sentence, tap **Finish turn**.
3. Immediately press home. The STT turn is active for a few seconds while
   the clip decodes and the recognizer runs — that is the window.
4. `adb logcat -d -s MemoirForgeVoice:I` and read the
   `stopNow teardown took <N> ms` line. Record `<N>` in
   `docs/qa/wo-004/device-smoke.json` under `voice_teardown_probe`
   (`status: recorded`, `teardown_to_idle_ms: <N>`).
5. For the strongest signal, speak through the whole 3 s window so the
   recognizer is still running when home is pressed; a silent clip usually
   finishes STT before the home press lands.
