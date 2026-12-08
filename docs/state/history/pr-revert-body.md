## gguf(documents): revert root re-point; migrate root folder back to Documents

Glenn reversed the root call the same evening it was made (6 Dec 2026 22:13 CST, main chat: keep Documents, root work stopped). PR #40 (`1e88c90`) re-pointed the store to `/storage/emulated/0/.Sovereign_GGUFs`; this reverts it and layers the reverse migration on top. Not a blind `git revert`: the revert of `1e88c90` is the base, the reverse migration is built on it.

**What moved**
- `SharedGgufStore.kt`: `CANONICAL_PATH` back to `Documents/.Sovereign_GGUFs`; the stored grant points at the parent again, folder created/adopted inside it; pick classifier back to the parent-pick flow (a parent is canonical; the folder itself is the legacy root folder, accepted so the app can migrate from it, never as the live store). `testFolder` seam renamed `testTree` + `legacyTestTree` (the `testFolder` naming is what CI caught in PR #40's fix-up).
- Reverse legacy migration (mirror of PR #40's, reversed): a root `.Sovereign_GGUFs` folder is detected (current root grant, or stashed when the user re-picks / clears); Move copies each `*.gguf` + SHA-256-verifies + deletes the original, rebuilds `models.json` by scan, removes the empty root folder and releases the root grant. Same-name/different-bytes collisions are left in place and reported, never overwritten.
- `MemoirStudio` / `PersonaSettingsScreen` / `MainActivity` / `MemoirViewModel`: onboarding + Settings copy back to the Documents flow; legacy card + Move button for the root folder; `buildSharedStoreUi` returns setup=false with the legacy card when the stored grant is the root folder itself.
- Tests: `SharedGgufStoreRootTest` rewritten as `SharedGgufStoreDocumentsTest` (canonical path + classifier); device tests for the canonical label and the reverse move incl. the collision leg; tearDown prefs-clearing fix kept from PR #40.
- Docs: device-checks spec D1 back to Documents, D5 re-pick fixed back, D7 is now the root-to-Documents legacy leg; Decided records the reversal. `REPO_STATE.md` store description back, D1–D7.

**Not touched**
- `~/workspace/shared-gguf-store/SPEC.md` (global spec; the Recovery Wave 2 lane owns it — it may now need correcting back to Documents too, flagged here, not edited here).
- Placement coordinator's handbook PRs (#33 and its branches).

**Verification**
- Device legs D1/D7 remain laptop / Moto G work (specced, not run from this VM).
- Draft PR; merge sequencing per the standing rule (CI green on head + MERGEABLE/CLEAN, mark ready, squash, prune after confirming).
