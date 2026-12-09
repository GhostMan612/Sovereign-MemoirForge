# AGENTS.md — Sovereign-MemoirForge

Agent operating notes for this repo. There was no `AGENTS.md` before
the 4-file foundation (PR #50, 8 Dec 2026); this file was created
with it so the standing rules have a real home to be cited from.
There is no `RULES.md` in this repo — do not invent or cite one.

## Read order

Read these four files first, in this order, before any other repo
file: `soul.md`, then `intent.md`, then `memory.md`, then `brain.md`.
They are the repo's self-awareness layer: who the agent is, what the
repo is for, where the durable record lives, and how the codebase
works. They point at the record (`docs/state/`, `docs/REPO_STATE.md`,
`docs/specs/`, the audits) — they do not duplicate it.

## Standing rules — these win every conflict

- **Merge rule (no exceptions).** Merge only after CI is verified
  green on the PR head AND the PR is MERGEABLE/CLEAN — never on
  "no run yet", never on a stale green from an older head. Mark
  drafts ready first (`gh pr ready`); squash-merge with
  `gh pr merge --squash` (the REST merge/ready endpoints 404 on
  this token — use the CLI). Prune the branch only after confirming
  the merge commit on main, as a separate step, never chained.
  Red stays open.
- **No workflow edits from this VM.** The token cannot touch
  `.github/workflows/*`. Workflow work is specced for Glenn's
  browser/laptop, never fought.
- **No `/tmp` for working files.** It is wiped mid-task and nearly
  full. Keep working files under `~/workspace/`.
- **No Android SDK on this VM.** Gradle host work is Glenn's laptop
  or CI. CI is the verification gate.
- **Do not run git commands inside
  `~/workspace/sovereign-memoirforge-wt-pr3`.** Left mid-rebase in
  round 1; not a workspace.
- **Decisions are Glenn's.** Nothing decision-grade is settled inside
  a PR body, a spec, or the foundation files. Record the options,
  the recommendation, and who decides.

## Repo facts worth knowing before you start

- Public Kotlin Android app, `com.sovereign.memoirforge`. Target
  baseline: Motorola Moto G (2025), 4 GB RAM, ≤ 1.1 GB GGUF ceiling.
- Main `ea929c7` after WO-007 (PR #59) and WO-008 (PR #60). `docs/REPO_STATE.md`
  was refreshed to live state by PR #58; re-read it rather than quoting a SHA
  from here. `docs/state/` is not on main: draft PR #45 was closed as a
  superseded snapshot on 8 Dec 2026.
- The three 5 Dec audits are NOT RECONCILED (R-1, 8 Dec). The 8 Dec adversarial
  audit's 12 prioritized findings were closed by WO-007 + WO-008; its minor
  findings remain in `docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md`. Remaining
  work is decision-gated, device-only, or workflow-scope.
- `persona_templates/` holds the *app's* interviewer persona. The
  root `soul.md` / `intent.md` / `memory.md` / `brain.md` are the
  *agent* overlay. Do not confuse the two sets.
