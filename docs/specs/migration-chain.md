# Migration chain + golden fixture — Plan P6 spec (BR-11, BR-25)

**Status:** SPEC ONLY — no code. Written 6 Dec 2026 from the 5 Dec 2026
backup/restore audit (NOT RECONCILED, BR-11/BR-25). The migration-chain
shape is Glenn's decision; nothing here is built until he makes it.
This spec replaces the P6 stub in `docs/specs/backup-p4-sbk.md` with
the full plan — the stub stays as a pointer, this file is the spec.

## Why

There is no migration mechanism at all. The version is a hard-coded
literal in `MemoirDatabase` (`CURRENT_DB_VERSION = 1`, gate
`require(version in 0..CURRENT_DB_VERSION)`), the only versioned files
are `schema/memoir_v1.sql` and `schema/lexical_ref_v1.sql`, and there
are zero `Migration(`/`ALTER TABLE`/`onUpgrade` hits anywhere. The
refusal half is correct and must not be "fixed" — a future-version DB
refuses cleanly, and no destructive fallback exists anywhere — but the
upcast half does not exist: the moment any v2 DB appears (restore from
a newer install, or a future app version shipping v2), the app refuses
and offers the user no upgrade, no export, and no recovery. Data is
preserved but inaccessible.

BR-25 (negative `user_version` slipping past the gate) is already
closed: P1 changed the gate to `require(version in 0..CURRENT_DB_VERSION)`
and added the `user_version = -1` refusal test. What remains open here
is the chain itself and the golden fixture.

## Decision for Glenn — migration shape (not made here)

| | (a) Hand-rolled versioned schema steps | (b) Room migrations |
|---|---|---|
| Shape | `data/Migrations.kt`: `MigrationStep(from, to, List<String>)` of `ALTER`/data-migration SQL, run inside one `BEGIN IMMEDIATE` transaction, `user_version` bumped only on commit | `RoomDatabase` + `Migration(1, 2)` objects; the hand-rolled `MemoirDatabase`/`SqlStore` layer is replaced or wrapped |
| Cost | Small, local to this codebase; the audit plan is written for it | Large refactor of the whole data layer (every `SqlStore` call site, the `SqlConnection` interface, the JVM harness) for a one-table-at-a-time schema |
| Risk | The chain is bespoke — every future step is hand-written SQL, reviewed by hand | Room's migration testing (`MigrationTestHelper`) needs an Android device/emulator leg; the JVM harness would need rework |

Recommendation to Glenn: (a). The app is deliberately hand-rolled
SQLite (plain bundled SQLite on both paths, JVM-testable — the audit's
§4 verified-clean note), and a migration chain of one step at a time
does not justify a Room migration. (b) stays open as the call if the
schema ever grows a second database or the team wants Room's
compile-time schema verification.

## Shape — `data/Migrations.kt` (option (a))

```kotlin
data class MigrationStep(val from: Int, val to: Int, val sql: List<String>)

object Migrations {
    /** Ordered; each step moves exactly one version forward. */
    val STEPS: List<MigrationStep> = listOf(
        // No v2 step exists yet — the list is empty until a real v2 lands.
    )
}
```

Rules, all pinned by tests when the first step lands:

1. `MemoirDatabase` takes `migrations: List<MigrationStep>` (default
   `Migrations.STEPS`). On open with `0 < version < CURRENT_DB_VERSION`,
   the chain runs the steps `version → version+1 → … → CURRENT_DB_VERSION`
   in order, each step inside one `BEGIN IMMEDIATE` transaction, with
   `PRAGMA user_version` bumped only on commit. A step that fails rolls
   back that step and the open fails closed — the database is left at
   the version it started at, never half-migrated.
2. The gate stays `require(version in 0..CURRENT_DB_VERSION)`.
   Unknown-future still refuses with the existing message ("Memoir
   database is newer than this app; no data was changed"). `version == 0`
   still means "create from `schema/memoir_v1.sql`" — an empty file is
   not a v1 database, and restore must keep refusing `user_version == 0`
   (P3's restore already does).
3. `schema/memoir_v2.sql` is added ONLY when a real v2 change lands —
   never as scaffolding. It carries the v2 DDL as a reference, but the
   chain runs the `MigrationStep` SQL, not the file: `MemoirDatabase`
   filters out every statement starting with `PRAGMA` when applying a
   schema file (`MemoirDatabase.kt:36`), so a `PRAGMA user_version = N`
   inside a schema file would be silently dropped. The `user_version`
   bump lives in the chain code, never in a `.sql` file.
4. Every step is append-only and idempotent-guarded: a step's SQL must
   be safe to re-run after a crash mid-step only insofar as the
   transaction guarantees it — the transaction is the guard, not the SQL.
5. Downgrade is never supported: there is no `to < from` step, and
   P3's restore keeps refusing older-schema archives with "no migration
   chain exists yet" until the chain exists — then it upcasts the
   *staged* database through the chain before the swap (never the live
   one), and refuses when no chain covers the gap.

## Golden v1 fixture (BR-16, gate 2)

Commit a generated golden v1 `.db` (from `schema/memoir_v1.sql` + fixed
seed rows, built with the pinned test clock) — the fixture gate 2
needs. It does NOT exist yet; generating it is part of building P6,
not of this spec.

**Size decision for Glenn** (same decision as BR-16): an empty v1 DB
built from `schema/memoir_v1.sql` measures **98,304 bytes** (host
Python SQLite 3.45.1, measured by the audit), which breaks the book's
"< 50 KB fixtures" claim for this repo. Options:

| | (a) ~100 KB budget | (b) `page_size=1024` | (c) Schema-subset fixture |
|---|---|---|---|
| Fixture | Full v1 DB, default page size | Same rows, `page_size=1024` before schema apply — smaller file, same tables | Only the tables the upgrade test touches |
| Cost | 98 KB checked in, forever | The fixture's page size differs from production (4096) — a page-size-sensitive bug would not reproduce | The fixture is not a real v1 DB — an upgrade that touches an omitted table is untested |

Recommendation to Glenn: (a). 98 KB is small, the fixture is a real
v1 database byte-for-byte, and page-size fidelity matters more than
the 50 KB budget the book assumed. (b) is the fallback if repo size
becomes a concern; (c) is not recommended.

**How to generate it** (build step, not this spec): a script or test
that opens an empty DB, applies `schema/memoir_v1.sql`, inserts fixed
seed rows (one session, two utterances, one entity + mention, one
chapter + scene, one open loop — the `BackupRestoreTest.populate()`
shape), checkpoints the WAL, and writes the file to
`android/app/src/test/resources/golden/memoir_v1.db`. The generation
must be reproducible: same script + same inputs → same bytes, asserted
in CI the way the seed ETL is (or documented as content-identical
rather than byte-identical, with the reason recorded — the seed ETL
already has this distinction).

## Tests (when built)

1. **Gate 2 — golden v1→current upgrade** (`data/RestoreGoldenTest.kt`):
   open the committed fixture, run the chain, assert `user_version ==
   CURRENT_DB_VERSION`, row-for-row equality with the seed rows, and
   FTS search still works. When no v2 exists yet (today), the test
   asserts the fixture opens at v1 unchanged — the upgrade leg is
   added with the first real step.
2. **v1→v2 upgrade test** when a real v2 lands: fixture → chain →
   v2, rows identical, new column/table present with the migrated
   values.
3. **Half-migration rollback**: a step whose second statement fails
   leaves the database at its starting version with its rows intact.
4. **F8 sidecar pin**: the golden-fixture refusal test pins
   `-wal`/`-shm` bytes around a refusal of a *populated* future-version
   DB — the same pin P11 adds for the restore path
   (`RestoreTest.futureSchemaRefusalLeavesWalSidecarsUntouched`), here
   for the `MemoirDatabase` open path.
5. **Restore upcast** (with P3): a v1 archive restores into a v2 app
   through the chain; a v0 archive still refuses; an archive newer
   than the app still refuses.

## Target files (when built)

| File | Change |
|---|---|
| `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Migrations.kt` (new) | `MigrationStep`, `Migrations.STEPS` (empty until v2) |
| `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MemoirDatabase.kt` | Takes `migrations`, runs the chain for `0 < version < CURRENT_DB_VERSION` inside `BEGIN IMMEDIATE`, bumps `user_version` only on commit |
| `android/app/src/main/kotlin/com/sovereign/memoirforge/data/BackupRestoreManager.kt` | `restore()` upcasts the staged DB through the chain when the manifest version is older than current (instead of refusing with "no migration chain exists yet") |
| `android/app/src/test/resources/golden/memoir_v1.db` (new) | Generated golden v1 fixture (size decision above) |
| `android/app/src/test/kotlin/com/sovereign/memoirforge/data/RestoreGoldenTest.kt` (new) | Gate 2 + the F8 sidecar pin for the open path |
| `schema/memoir_v2.sql` (new, only with a real v2) | Reference DDL for the v2 schema |

## Acceptance criteria

1. A v1 golden fixture opens at v1 and upgrades to current with rows
   and FTS intact (gate 2 green).
2. A failing migration step leaves the database at its starting
   version, rows intact.
3. Future versions still refuse with the existing message and no
   writes — including `-wal`/`-shm` bytes pinned.
4. `version == 0` still creates; negative versions still refuse
   (BR-25, already closed — this spec must not regress it).
5. No destructive fallback appears anywhere: no `DROP TABLE`,
   no `deleteDatabase`, no `fallbackToDestructiveMigration` — grep-gated.

## What this spec does NOT decide

- The migration shape itself (hand-rolled vs Room) — Glenn's call above.
- The golden-fixture size — Glenn's call above.
- What v2 actually changes. There is no v2 schema change proposed
  here, and none should be invented to justify the chain.
- The `.sbk` KDF choice (P4) and the binary-backup scope (D6) — separate
  decisions, separate specs.
