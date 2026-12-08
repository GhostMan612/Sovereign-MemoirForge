# Throwback / "On This Day" — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** StoryPad SP-2 (theachoem/storypad, GPL-3.0 — ideas-only;
no StoryPad code, Dart or otherwise, was copied or ported here; only the
behavior described in REA pass 2 §2D SP-2 is specified, in MemoirForge's own
terms). **Decision:** none settled here — notification scheduling and UI
placement are Glenn's calls (see §5).

## 1. What it is

A "what you wrote on this day in earlier years" surface. When the user opens
the app (or the manuscript/timeline view), MemoirForge shows the sessions and
scenes whose calendar month/day match today, from years other than the current
one — the throwback. It is the cheapest high-value browsing feature in the
whole REA pass: no new data model, no new capture flow, only a query and a
tile over dates MemoirForge already stores.

## 2. Behavior contract

1. **Throwback tile.** When viewing the current year, a throwback tile sits
   at the top of the timeline view if — and only if — at least one
   earlier-year entry shares today's month/day. No past-year match, no tile.
   The tile lists the matching entries (date + title + first line) and
   tapping one opens it.
2. **Cheap-count query.** Whether a day "has memories" is answered with a
   count-only query, never by hydrating rows: count entries whose
   month/day equals today and whose year differs from the current year.
   The count runs on every launch; it must stay cheap enough to run
   unconditionally.
3. **Precompute, don't poll.** Upcoming throwback dates are precomputed on
   launch for a 30-day horizon, capped at 20 results. Any future
   notification is scheduled one-shot, only for days that actually have
   something to show — never a daily poll, never a notification for an
   empty day.
4. **Month/day matching only.** Matching is on calendar month/day, ignoring
   the year and the time of day. Entries without a usable date never match
   and never error.

## 3. MemoirForge mapping (no code changed by this spec)

- `data/MemoirDatabase.kt` — one new count query over the existing
  sessions/scenes timestamps (the SQLite equivalent of "month/day = today
  AND year != current year"). Sessions carry `started_at`; scenes carry
  `yearStart`/`yearEnd` — the query must state which date it uses for
  scenes, and the choice belongs in the query's documentation, not in
  this spec.
- `core/MemoirStudio.initialize()` — the precompute-on-launch hook for
  the 30-day horizon (cap 20).
- `ui/ManuscriptScreen.kt` — the throwback tile host (see §5: placement
  is undecided).

## 4. Acceptance criteria

- [ ] A vault with an entry dated today-in-2024 shows the throwback tile
      on the 2026 anniversary; a vault with no such entry shows nothing.
- [ ] The "has memories" check issues count-only queries (no row
      hydration); verified by inspection, not by timing.
- [ ] The 30-day precompute returns at most 20 dates.
- [ ] An entry with no date never appears and never crashes the query.
- [ ] No new table, no new column, no migration.

## 5. Open decisions (Glenn's — not settled here)

- **Notifications:** whether throwback days notify at all, which channel,
  and what permission flow. The precompute design assumes notifications
  are wanted; if Glenn says no notifications, §2.3 drops and only the
  in-app tile remains.
- **UI placement:** throwback tile in `ManuscriptScreen` vs a dedicated
  calendar/timeline view (the P-4a/SP-1 month-calendar spec is the same
  question from the browsing angle; the two should be decided together).
- **Scene dates:** scenes carry year ranges, not single dates — which date
  a scene matches on is a product call for the implementing PR.

## 6. Explicitly not this spec

- No mood/emotion system (StoryPad SP-3 — a separate data-model decision).
- No month-recap stats tiles (StoryPad SP-5 — same view, separate spec).
- No denormalised search metadata (StoryPad SP-4 — MemoirForge's FTS5
  already covers the engine side; see the search-snippets spec).
- No port of any StoryPad code: Flutter/Dart + ObjectBox + GPL-3.0 —
  three independent reasons nothing ports.
