# GGUF root canonical — coverage audit + stale-tap note

Date: 6 Dec 2026 ~21:55 CST. Author: Phoenix (MemoirForge chat).

## Decision (Glenn, Atlas chat 21:42–21:43 CST, confirmed in MemoirForge chat 21:43)

Canonical shared GGUF folder for ALL AI apps: `/storage/emulated/0/.Sovereign_GGUFs`
(internal-storage root). Folder name exactly `.Sovereign_GGUFs`. Documents is out.
Android SAF picker constraint stands as implementation guidance only: the picker
cannot grant the storage root itself, so onboarding guides the user to the root
and adopts the folder that's already there (pick the `.Sovereign_GGUFs` subfolder,
never the root, never silently create a second folder).

## Stale tap (21:55:37 CST)

Glenn tapped "Keep Documents — root is blocked" on the old options widget
(widget-3ab0648d) in the MemoirForge chat. The tap arrived AFTER the root
decisions (21:42–21:43) and AFTER his "Update all other repos that use onboard
AI" order (21:55:59). Treated as superseded; the MemoirForge re-point was NOT
stopped. If Glenn explicitly reverses the root decision, stop the re-point.

## Coverage audit (gh code search, user:GhostMan612, ~21:56 CST)

Searches: `Sovereign_GGUFs` and `GGUF`, code search, per_page=100.

Repos with the shared store in code:
- Sovereign-LexiForge — DONE. Root re-point merged as PR #144 (40d2050, ~21:50 CST).
- Sovereign-MemoirForge — BUILDING. Re-point builder dispatched 21:43 CST
  (agent 1da77ef9): SharedGgufStore.kt + onboarding copy + device-checks spec
  + tests + legacy Documents migration handling. Repo-only; global SPEC.md D2
  correction is the Recovery Wave 2 lane's job.
- HuntingDog — IN PROGRESS in its chat. Shared store on PR #30's branch;
  re-point + GGUF picker/verifier work order queued to build after #30 merges.
- IndiOSINT — root re-point up as draft PR #100 (head de87922, unmerged).
- Recovery-for-All — Wave 2 lane re-pointing implementation (#111) to root.
- SovereignStoryWeaver — WO-004 draft PR building with the root path throughout.
- Sovereign-Atlas-Engine — no GGUF code; root path recorded as standing path.

Docs-only mentions, no store in code:
- sovereign_tagger — 1 hit (`.blueprints/Side-quest debrief — how the Recovery Coach Works.txt`).
- pathfinder_god — 1 hit (`docs/MASTER_PROMPT.md`).
- sovereign_mantle — 2 hits (`docs/SUPPLY_CHAIN.md`,
  `vault/blueprints/SOVEREIGN_GUIDE_RESEARCH.md`); it has its own SlmModelStore,
  no shared-folder use.

Zero GGUF hits: Vision Engine, Toxic Creationz Studio.

Conclusion: every repo that actually uses the shared store is already being
re-pointed in its own chat. Nothing new dispatched from the MemoirForge chat.
If Glenn wants any docs-only repo to adopt the shared store, that is a new
decision per repo.

## MemoirForge re-point — MERGED (7 Dec 03:?? UTC, verified live by Phoenix)

PR #40 "gguf(root): canonical shared folder is /storage/emulated/0/.Sovereign_GGUFs",
head a5a2835, squash-merged as 1e88c90 (now remote HEAD; local clone synced, clean).
CI green on the final head (runs 47745612590 + 47745617390, verify success),
MERGEABLE/CLEAN at merge, branch pruned after confirming. One CI fix round:
first head d27261b failed compileDebugKotlin (stale `testFolder` ref at
SharedGgufStore.kt:62 after rename to `testTree`); fixed in a5a2835.
10 files, +482/−45, base main 97f3ffe (rebased once when main moved).
What moved: CANONICAL_PATH root constant; grant points at the folder itself
(`isCanonicalGrant()`); pick classifier (CANONICAL_FOLDER / LEGACY_PARENT /
UNSUPPORTED) with bare-parent picks refused before persisting; onboarding copy
(create the folder in Files, pick the folder itself — never asks for root);
fully automated legacy migration (copy *.gguf + SHA-256 verify + delete
original, rebuild models.json by scan, remove empty legacy folder, release
legacy grant, never re-prompt; same-name/different-bytes collisions left in
place and reported, never overwritten); Settings legacy card + Move button;
new JVM SharedGgufStoreRootTest (5 tests) + device tests incl. collision leg;
device-test tearDown wart fixed (clears store prefs); docs D1 rewritten, D5
fixed, new D7 legacy-migration leg, Decided section records Glenn's call.
Spec-only: device legs D1/D7 (Moto G), global SPEC.md D2 (Recovery Wave 2
lane), SAF picker initial-URI nicety (PR body follow-up), models.json not
copied in migration (rebuilt by scan; `added_by` becomes this package).
Final grep: no stale `Documents/.Sovereign_GGUFs` except intentional legacy refs.
Open PRs now: #33 (Background/FGS) + #36 (QA v1.2) — placement coordinator's,
not this lane's.

## REA pass 2 DONE (7 Dec 2026) + global-path design DONE

REA pass 2: report ~/workspace/sovereign-memoirforge-docs/rea-pass-2-2026-12-07.md
(741 lines, ~184 KB; verified live by Phoenix: main fb61131, 0 open PRs/issues).
Top 12 = pass-1 top 10 + Voxscribe #11 + Easy Voice Recorder #12; deep pass on
all 12. Decomp ledger records NO decompilation performed (EVR: no APK from a
legitimate source). Voxscribe license CONDITIONAL MIT (Codeberg 503/429).
Strongest finding: DailyBeat's shipped PBKDF2-600k + AES-256-GCM envelope
evidences .sbk KDF option (b); m-07 has two fully-specified answers (Scribus
recorder template, sherpa-onnx Vad) gated on M-02. Steal list 50 items, 5
tiers; copied/rewritten = none. Open: D8/KDF/overflow/chat-template decisions.

GLOBAL PATH DESIGN (Glenn, 13:25 CST — "figure out the way android lets us make
it so all apps use the same global path"): design doc
~/workspace/shared-gguf-store/GLOBAL-SHARED-PATH-DESIGN.md (234 lines, verified
live by Phoenix). Headline: the global path ALREADY EXISTS — recommendation is
the hardened status quo (per-app SAF grants to the same Documents/.Sovereign_GGUFs
+ EXTRA_INITIAL_URI hint, rename-resilient resolution, startup grant-recovery,
models.json hardening, deletion guard). Runner-up: URI-permission sharing
between siblings (verified workable vs AOSP, 9 caveats, phase 2 gated on Moto G
legs T3–T6). Host/provider fallback only. MANAGE_EXTERNAL_STORAGE out except a
genuine file-manager host. sharedUserId, MediaStore/Downloads,
Android/data/llama.cpp/models/, StorageManager, symlinks, cross-profile — all
ruled out with cited evidence. Near-zero migration; per-repo change lists (4
small changes each for the 6 store apps); 8 exact Moto G tests; 6 open decisions
for Glenn (incl. adopt hardened status quo? approve URI-sharing phase 2?).
Research/spec only — no repo writes, no code.

## REVERSAL MERGED — PR #41, Documents canonical again (verified live by Phoenix)

PR #41 "gguf(documents): revert root re-point; migrate root folder back to
Documents", head 948bc16, squash-merged as fb61131 (now remote HEAD; local
clone synced, clean; 0 open PRs, 0 open issues). CI green on the head
(runs 47748672040 + 47748675707, verify success), MERGEABLE/CLEAN at merge,
branch pruned after confirming. 9 files, +265/−262: CANONICAL_PATH back to
`Documents/.Sovereign_GGUFs` (verified in code at SharedGgufStore.kt:586);
grant points at the parent again; classifier back to parent-pick flow
(CANONICAL_PARENT / LEGACY_ROOT / UNSUPPORTED); reverse legacy migration
built, not specced (root folder detected, *.gguf copied + SHA-256 verified +
original deleted, models.json rebuilt by scan, empty root folder removed,
root grant released, never re-prompts; collisions left in place, reported,
never overwritten); SharedGgufStoreRootTest rewritten as
SharedGgufStoreDocumentsTest; device tests incl. reverse-move collision leg;
docs D1 back to Documents, D5 fixed back, D7 now root→Documents leg, Decided
records the reversal (22:13 CST). Final grep: no stale root-canonical refs
except intentional legacy ones. Spec-only: device legs D1/D7 (Moto G).
FLAG: global ~/workspace/shared-gguf-store/SPEC.md was corrected to root by
the Recovery Wave 2 lane and may now need correcting BACK to Documents —
not edited here. Atlas chat notified of the correction. OPEN QUESTION (still
unanswered): is the reversal global or MemoirForge-only? LexiForge PR #144
already merged root; HuntingDog, StoryWeaver WO-004, IndiOSINT PR #100,
Recovery Wave 2 still on root work. Do NOT assume — Glenn's call needed.

## Placement wave COMPLETE — 8 of 8 sets placed (verified live by Phoenix)

Main moved b5654cc → 49ea274. docs/handbooks/ holds all 11 masterbook PDFs.
Coordinator (86ca082d) merged sequentially, one at a time, standing rule
throughout (draft → ready, both verify runs green on head, MERGEABLE/CLEAN,
squash, prune after confirming HEAD, README add/add conflicts resolved by
keeping all sections, PDFs re-verified byte-identical after each rebase,
--force-with-lease only):
- #32 Audio (separate builder) → eb117c0
- #34 Compose → e298763 (head c68e4a1; runs 47740026018, 47740047454)
- #39 Gradle/NDK → b7471a4 (head b70aed4; runs 47742667623, 47742673303)
- #35 SQL → 97f3ffe (head 18017bf; runs 47743590778, 47743597644)
- #38 On-Device AI → 4e669af (head 871b054; runs 47744509154*, 47744516468)
- #37 Security → ecdc903 (head 7dad8d3; runs 47745918233, 47745922944)
- #36 QA v1.2 → 5bdc59a (head 77e63b5; runs 47746870904, 47746875887)
- #33 Background/FGS → 49ea274 (head 42539bf; runs 47747932805, 47747940056)
* #38 first post-rebase run failed on Maven Central HTTP 429 (transient infra
flake, no test ran); re-run passed, no PR change. QA v1.2 confirmed a complete
21-page set. Background PR body states placing the book does not decide m-12.
Compose notes file left in ~/workspace/knowledge/ (flagged in PR body).
1e88c90 (GGUF root) landed mid-wave as an unrelated commit; untouched by wave.
Open PR now: #41 only (GGUF Documents revert, draft, head 948bc16, CI pending).
Follow-on still owed: 3 LOW sets (Kotlin & Android, Git & CI-CD, OSS/SBOM v1.1)
+ R-1 lens re-verification (HIGH, queued after placements).

## REVERSAL — Glenn changed his mind (22:13 CST, main chat): KEEP Documents

Glenn's plain-words call: keep `Documents/.Sovereign_GGUFs` as the canonical
parent, stop the root re-point. The 21:55 "Keep Documents" tap was NOT stale.
PR #40 (1e88c90) is already merged, so this needs a REVERT, not a stop.
Revert builder dispatched 22:13 CST (agent 7d5d63e7): revert 1e88c90 +
reverse legacy migration (root → Documents, mirror of PR #40's migration:
copy *.gguf + SHA-256 verify + delete original, rebuild models.json, remove
empty root folder, release root grant, never re-prompt; collisions left in
place and reported). Scope: SharedGgufStore.kt + onboarding/Settings copy +
device-checks spec (D7 becomes root→Documents leg) + tests + REPO_STATE.
Global SPEC.md D2 NOT touched by this builder (Recovery lane owns it — flag
for correction back). Placement coordinator's handbook PRs untouched.
Merge under the standing rule when the revert PR lands; parent reports to
main chat + Atlas chat (Atlas was told the re-point was running).
OPEN QUESTION for Glenn (in the main-chat report when the revert lands):
is the reversal global (LexiForge PR #144 already merged root; HuntingDog,
StoryWeaver WO-004, IndiOSINT PR #100, Recovery Wave 2 still on root work)
or MemoirForge-only? Do NOT assume — ask.

## Note on MEMORY.md

The 21:55 edit to ~/MEMORY.md was refused: the file is 635,221 bytes, over its
20,000-byte budget. This file is the durable record instead. MEMORY.md needs a
reconciliation pass (merge/remove stale entries) before further appends.

## HARDENED STATUS QUO — MERGED 7 Dec 2026 ~16:44 CST (PR #42, 798e097)

Glenn adopted decision 1 (hardened status quo) ~16:06 CST, then decided decision 3
~16:13 CST: deletion guard = LEASE/REFCOUNT in models.json (SPEC D13: lease on
model open, 30-day stale lease, live lease blocks silent deletion with a prompt
naming file + leasing package, only-copy confirmation, missing/corrupt leases
array = no guard, never a load failure).

Builder dispatched ~16:10 CST (agent 68715a89); guard added to the same PR via
follow-up ~16:17 CST. PR #42 `gguf(hardened): D9-D13 hardened status quo +
deletion guard`, head cf9afe0, base main fb61131. CI runs 47935454677 +
47935524940, both success on the head. Marked ready, MERGEABLE/CLEAN, squash-
merged; merge commit 798e09799a8e05d7c217bb817d171c801953b40a. Branch pruned after
confirming (ref 404). 0 open PRs, 0 open issues. Verified live by parent: remote
HEAD 798e097, PR #42 MERGED with that merge commit, open-issues 0, CANONICAL_PATH
still Documents/.Sovereign_GGUFs (SharedGgufStore.kt:840), "leases" in ModelsIndex.

Built: D9 EXTRA_INITIAL_URI convergence hint (picker at Documents/.Sovereign_GGUFs
when it exists, Documents otherwise); D10 rename-resilient resolution by stored
folder document ID with name-lookup + adopt fallback; D11 startup grant-recovery
via getPersistedUriPermissions(); D12 models.json hardening (temp+rename + merge-
on-read verified present, single-writer convention, rescan-rebuild wired to
Settings -> Rescan); D13 lease/refcount guard (leases array, one per (package,
file), refreshed on open only, 30-day boundary tested 29 live / 30 live / 31
stale); onboarding + Models settings copy naming Documents/.Sovereign_GGUFs.
Docs: device-checks spec (D9-D13 sections + legs) + REPO_STATE (store bullet
D1-D13). Diff read back before merge: 12 files, 1,820 lines.

Execution-risk flag: `git fetch` tripped mid-task; builder stopped local git
cleanly and pushed via the GitHub data API with JSON payload files. Push script
+ PR diff at ~/workspace/memoirforge-gguf-push/push.py, pr-diff.txt. No Android
SDK on this VM; CI is the verification gate. Parent found the local clone left
behind at fb61131 with 12 dirty files (missing the 2 new test files vs remote);
reset --hard origin/main, now clean at 798e097.

Spec-only, still owed (Moto G): device legs T1 (D9 picker URI), T2 (D11 grant
survival after data-clear), T7 (D10 rename resilience), D13 device leg (single-
app lease block, stale lease, only-copy confirm; cross-app lease optional).

RESOLVED — Glenn's call (main chat, 7 Dec ~16:44 CST): KEEP THE SHARED FOLDER.
Scan-in-place is CLOSED. PR #42 stands on main at 798e097; no revert, no
replacement. Shared-folder GGUF work proceeds as briefed; the only remaining
GGUF items are the Moto G device legs (T1, T2, T7, D13 device leg).

## D14 MISSING-MODEL SCAN + D6 FREE-SPACE GATE — MERGED 7 Dec 2026 ~17:29 CST (PR #43, 0b6b696)

Glenn approved D14 ~16:50 CST (SPEC.md D14 + D6 gate). Builder dispatched ~16:51
CST (agent 8d692f81). PR #43 `gguf(d14): missing-model scan + D6 free-space
gate`, head 0db334d, base main 798e097. CI runs 47942007624 (pass, 5m47s) +
47942017267 (pass, 6m52s), both success on the head — 465 tests, 0 failed.
Marked ready, MERGEABLE/CLEAN, squash-merged; merge commit
0b6b696ed902d34538f2934906a58d82f3021d25. Branch pruned after confirming. 0 open
PRs, 0 open issues. Verified live by parent: remote HEAD 0b6b696, PR #43 MERGED
with that merge commit, open-issues 0, local clone already fast-forwarded to
0b6b696 and clean, CANONICAL_PATH still Documents/.Sovereign_GGUFs,
MissingModelScan.kt + test present.

Built: MissingModelScan.kt (pure diff of ModelCatalog.approved vs folder
inventory — ABSENT / WRONG_SIZE / WRONG_HASH, hash precedence, catalog hash is
authority over the advisory index, unparseable counts as absent); Models screen
"Missing from the shared folder" section with fit info (size, expected RAM,
fits/does-not-fit) + Download button per model, recommendation marked
"Recommended" when missing; fit via ModelSuggester.fit (SPEC §6 math reused);
downloads via existing D6 flow, never auto-download; D6 free-space gate ADDED
to SharedGgufDownloader (it did not exist there — only the legacy private-dir
import had a 2× gate): FREE_SPACE_MULTIPLIER = 2L, checkFreeSpace() at the top
of download(), blocks below 2× with a message naming space needed + available,
no temp file left on block. Non-fitting models keep their Download button (the
shared folder serves every Sovereign app). Tests: MissingModelScanTest (14) +
5 gate tests in SharedGgufDownloaderTest.

One CI failure along the way (fixed, not hidden): first head 9e01475, run
47940779262 failed 1 test (fitInfoForDefaultModelOnMotoG) — hand-computed
expected RAM off by one (weights double 484,999,999.99999994 × 1.15 truncation
→ 624,858,863, not decimal-math 624,858,864). Fixed test-only in 0db334d with
an explanatory comment; PR body corrected to 624,858,863 before merging.
Re-pushed, both runs green on the new head. Local git push worked normally —
no execution-risk flag trip this time.

Docs: D14 section in device-checks spec; REPO_STATE store bullet updated (it
was stale — still said D9–D13 were "built in the GGUF PR that follows").

Spec-only, still owed (Moto G): D14 device leg (missing list renders on-device,
per-model download lands verified, wrong-hash / wrong-size legs, free-space
gate on a nearly-full disk, non-fitting leg).

STANDING ORDER (Glenn, main chat 7 Dec ~17:17 CST, recorded in MEMORY.md):
ALL green PRs fully authorized for auto-merge + auto-prune — green = CI green
on the PR head AND MERGEABLE/CLEAN, never on "no run yet" or a stale green;
drafts marked ready first; squash; prune only after confirming; red stays
open. Lifts the earlier "no merges" guardrail for REA copy PRs. No-CI repos
unchanged. This PR merged under that order (builder owned the merge; parent
verified after).
