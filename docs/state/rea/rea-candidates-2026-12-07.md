# MemoirForge REA — Similar Apps / APKs Worth Reverse-Engineering
Research date: 7 Dec 2026. Read-only; every entry verified live via GitHub API (`gh api`) or fetched F-Droid/Play/web pages the same day. All dates UTC unless noted. "Latest activity" = last commit unless stated otherwise.

## Ranked list (best mapping to MemoirForge first)

### Tier 1 — Direct memoir/journal reference (native Android, offline-first)

**1. StoryPad** — https://github.com/theachoem/storypad
- Open source, **GPL-3.0**. Last commit 4 Dec 2026; release 2.33.1 (13 Sep 2026); 1,059 stars.
- The closest structural match: offline-first diary/journal, entries stored locally and organised as a single chronological **timeline** (no folders), with throwback "on this day" memories, photos, 45+ moods/emotions tracker, tags, stars and search. Flutter/Dart (not Kotlin), ObjectBox local DB. Maps to MemoirForge's life-story timeline, throwback memories, mood capture and local-first storage; does NOT do voice interviewing, local LLM prose generation, or EPUB/PDF export — those are the MemoirForge differentiators to build on top.

**2. Memex** — https://github.com/memex-lab/memex
- Open source, **GPL-3.0**. Last commit 30 Nov 2026; Android early release 11 Nov 2026; 871 stars.
- The closest AI-journal match: open-source, local-first AI journal for iOS/Android; captures text, photos and **voice**, and a multi-agent system organises fragments into timeline cards, insights and a knowledge base; data stays on device (filesystem + SQLite); bring-your-own LLM including **Ollama**; Markdown export. Flutter. Maps to MemoirForge's voice capture + local-LLM organisation + timeline + SQLite + Markdown export; does NOT do memoir-specific guided interviewing, EPUB/PDF/DOCX book export, or encrypted backup — and its LLM is cloud-BYOD by default, not GGUF-on-device.

**3. Palimpsest** — https://github.com/tetogon/Palimpsest (F-Droid: https://f-droid.org/packages/app.palimpsest/)
- Open source, **GPL-3.0** (README: GPL-3.0-or-later). Last commit 6 Dec 2026; release v0.4.2 (6 Dec 2026); 11 stars, created 13 Oct 2026 — very new, very active.
- Native **Kotlin + Jetpack Compose** encrypted diary/notes with **deniable vaults** (Argon2id, XChaCha20-Poly1305, BLAKE2b in a Rust core via UniFFI); diary timeline + month calendar with "on this day", Markdown editor, photos/voice notes captured in-memory (EXIF stripped), search across all sections, backup/restore, Markdown ZIP export, no INTERNET permission. Maps almost 1:1 to MemoirForge's encrypted-backup, timeline, voice-note and offline-search requirements and is the best Kotlin reference for the crypto/backup design; does NOT do LLM prose, EPUB/PDF export, or guided memoir interviewing. Caveat: explicitly experimental, not audited.

**4. DailyBeat** — https://github.com/sampathmannam/dailybeat (F-Droid: https://f-droid.org/packages/com.dailybeat.app/)
- Open source, **GPL-3.0-only**. Last commit 6 Oct 2026 (v4.3.9); repo pushed 7 Dec 2026; 4 stars, created Aug 2026.
- Phone-first Android journal (native Kotlin/Gradle): local diary + notes, on-device search across notes/diary/places, editable daily drafts, **PDF and weekly ZIP export previews**, AES-256-GCM encrypted backup with recovery passphrase, offline MapLibre/OSM maps, optional (off-by-default) cloud AI drafting. Maps to MemoirForge's offline journal + search + **PDF export** + encrypted backup — the only candidate verified with a real PDF-export flow; does NOT do EPUB/DOCX, memoir/life-story structuring, or local LLM.

**5. TaoSheng (涛声)** — https://github.com/0xCoach/TaoSheng
- **Source-available, NOT open source: Functional Source License v1.1, MIT Future License** (LICENSE.md verified). Last commit 6 Dec 2026; release v0.8.2 (6 Dec 2026); 553 stars.
- Native **Kotlin + Jetpack Compose** always-on lifelog: 24h audio capture → transcription → speaker identification → LLM-generated to-dos, appointments and memories; no hardware, no account, data stays on device. Maps to MemoirForge's hands-free voice interviewing / ambient capture + on-device AI memory extraction — the only candidate doing continuous voice→memory; does NOT do memoir authoring, EPUB/PDF export, or encrypted backup, and its FSL licence restricts competitive use — ideas/architecture reference only, do not copy code.

### Tier 2 — Memoir/life-story specific (small or web-first, but on-target)

**6. Memoirium** — https://github.com/vishalkrishna8/Memoirium
- Open source, **NO LICENSE FILE** (all rights reserved by default — do not reuse code). Last commit 1 Nov 2026; 0 stars; no releases.
- Privacy-first offline family-memory museum, React + Vite + Capacitor (Android via Capacitor) + SQLite, local Gemma AI. Maps to MemoirForge's concept (offline family memories + local small-model AI + SQLite) but is a web-app MVP, not native Kotlin, and has no licence — ideas only.

**7. MemoirVault** — https://github.com/enclave-projects/memoirvault
- Open source, **MIT**. Last commit 24 Mar 2026; 0 stars; no releases. Stale.
- "Your life story, completely private" — multimedia autobiography app (text/audio/video/images organised in a secure timeline), built with Kiro; web-first. Maps to MemoirForge's life-story timeline + multimedia chapters concept; not Android-native, stale since March — low priority, ideas only.

**8. Lifeograph (Android)** — https://github.com/blhps/lifeograph-android
- Open source, **GPL-3.0**. Last commit 10 Oct 2026; 32 stars; no releases.
- Offline private digital diary (desktop since 2008): multiple diary files, **AES-256 encryption**, plain-text export, tools for organising large diaries with many entries. Maps to MemoirForge's encrypted diary + long-form organisation; Android port is thin/stale and has no search/export beyond plain text, no LLM, no EPUB/PDF.

### Tier 3 — Offline notes / Markdown with FTS search and export (engine reference)

**9. Joplin** — https://github.com/laurent22/joplin
- Open source, **AGPL-3.0-or-later** (verified in repo LICENSE file; API reports NOASSERTION). Last commit 7 Dec 2026; release v3.8.4 (26 Nov 2026); 57,502 stars.
- Privacy-focused Markdown notes, offline-first with E2EE sync, full-text search, PDF/Markdown/HTML export, plugins. The gold-standard reference for offline notes + search + export architecture at scale; React Native, not Kotlin; no memoir/life-story model, no voice, no local LLM.

**10. Logseq** — https://github.com/logseq/logseq
- Open source, **AGPL-3.0**. Last commit 7 Dec 2026; nightly release 5 Dec 2026; 45,810 stars.
- Privacy-first local knowledge graph: outliner, backlinks, journals (daily pages = a journal model), local Markdown files, plugins. Maps to MemoirForge's linked-entries/graph and daily-journal structure; ClojureScript/Electron, not Android-native; no export-to-book, no voice/LLM.

**11. Standard Notes** — https://github.com/standardnotes/app
- Open source, **AGPL-3.0**. Last commit 5 Dec 2026; mobile release @standardnotes/mobile@3.203.7 (5 Dec 2026); 6,751 stars.
- E2EE notes with encrypted files; strong reference for the encrypted-backup/sync threat model and editor architecture. React Native; no journal/timeline, no memoir features, no EPUB/PDF export.

**12. Markor** — https://github.com/gsantner/markor
- Open source, **Apache-2.0** (verified in LICENSE.txt — NOT GPL as often assumed). Last commit 6 Dec 2026; release v2026.10.0 (25 Oct 2026); 6,536 stars.
- Native Android Markdown/todo.txt/plaintext editor + file manager; offline, file-based. Best native-Kotlin reference for a plain-text/Markdown editing engine and file handling on Android; no diary model, no search index beyond files, no export pipeline.

**13. Quillpad** — https://github.com/quillpad/quillpad
- Open source, **GPL-3.0**. Last commit 11 Nov 2026; release v1.5.16 (11 Nov 2026); 1,437 stars.
- Native Android Markdown notes + task lists, offline, Material design. Useful small Kotlin reference for Markdown note CRUD; no journal/timeline, no FTS/export depth.

**14. Notally** — https://github.com/OmGodse/Notally
- Open source, **GPL-3.0**. Last commit 21 May 2026; release v6.2 (16 May 2026); 2,227 stars. Cooling off.
- Native Android notes app (Kotlin). Small, clean reference for note UI/UX; no journal, search or export story of MemoirForge scale.

**15. Moe Memos (Android)** — https://github.com/mudkipme/MoeMemosAndroid
- Open source, **GPL-3.0**. Last commit 6 Dec 2026; pre-release 4 Nov 2026; 1,265 stars.
- Native **Kotlin + Jetpack Compose** client for memos (usememos/memos, MIT, 64,934 stars, last commit 7 Dec 2026, release 26.12.0-rc.1 on 2 Dec 2026 — server adds offline mode + AI search). Timeline-first quick capture, works fully offline/local with no server. Maps to MemoirForge's timeline capture + offline-first Kotlin/Compose implementation; server-centric model, no memoir/EPUB/LLM.

### Tier 4 — EPUB/PDF publishing & reading (output-side reference)

**16. Calibre** — https://github.com/kovidgoyal/calibre
- Open source, **GPL-3.0**. Last commit 7 Dec 2026; release v9.20.0 (4 Dec 2026); 26,642 stars.
- The ebook manager: EPUB/MOBI/PDF conversion, metadata, library management (desktop/Python, not Android). The reference implementation for EPUB generation/conversion logic and metadata handling; MemoirForge's export pipeline should study its EPUB output structure, not its codebase directly.

**17. KOReader** — https://github.com/koreader/koreader
- Open source, **AGPL-3.0**. Last commit 6 Dec 2026; 31,661 stars.
- Ebook reader (EPUB, PDF, DjVu, FB2…) on Android/e-ink; Lua/C. Best open reference for EPUB/PDF **rendering** on-device — useful for MemoirForge's "preview your book" reader view; not a writer/exporter.

**18. Librera Reader** — https://github.com/foobnix/LibreraReader
- Open source, **GPL-3.0-or-later** (verified in LICENSE.txt). Last commit 4 Dec 2026; release 10.2.31 (3 Dec 2026); 5,127 stars.
- Native Android book reader (EPUB/PDF/DjVu/MOBI…), with TTS and OPDS/WebDAV sync. Same role as KOReader: rendering/reading reference for the finished memoir book; not a writer.

### Tier 5 — Proprietary, ideas-only (no code reuse)

**19. Obsidian** — https://obsidian.md (Wikipedia: https://en.wikipedia.org/wiki/Obsidian_(software))
- **Proprietary / closed source** (free for personal + commercial use; paid Sync/Publish). Local-first Markdown vaults, backlinks, graph view, 7,500+ community plugins (plugins themselves are open source). Ideas-only: vault = plain Markdown files, link graph, plugin API as the model for MemoirForge's extensibility; no code reuse.

**20. Moon+ Reader** — Play: https://play.google.com/store/apps/details?id=com.flyersoft.moonreader
- **Proprietary** (free with ads; Pro $11.99). Updated 21 Jul 2026 (v10.7); Pro v10.8, 16 Oct 2026. The most polished Android EPUB/PDF reader UX (annotations, highlights, TTS, backup/restore, calibre-server support). Ideas-only benchmark for how the exported memoir should read; no code.

### Tier 6 — Smaller F-Droid diaries (verified via F-Droid pages 7 Dec 2026; source repos not individually resolved)

- **Daily You** — https://f-droid.org/packages/com.demizo.daily_you/ — GPL-3.0, v3.11.1. Private journal + mood tracker, photos, no accounts/paywalls, offline.
- **SimpleDay** — https://f-droid.org/packages/de.mymiggi.simpleday/ — GPL-3.0, v1.4.0. Minimalist one-entry-per-day Markdown diary, optional WebDAV sync.
- **ReminDiary** — https://f-droid.org/packages/xyz.hub13.remindiary/ — GPL-3.0-or-later, v1.5.0. Offline daily journal, "on this day in previous years" reveal, CSV export/import.
- **Encly** — https://f-droid.org/packages/com.pasich.encly/ — Apache-2.0, v3.0.1. Encrypted offline notes, PIN lock, no INTERNET permission.
- **Diary (billthefarmer)** — https://github.com/billthefarmer/diary — GPL-3.0, last commit 25 Nov 2026, v1.105. Plain-text files on device, date-ordered journal — the simplest possible diary model.

## Not verified / excluded
- **Memoise** (Medium, Dec 2026: "open-source, fully offline personal ledger for Android, single chronological timeline") — no GitHub repo URL could be verified; the article links only to github.com generically and repo search found no match. Do not cite as a source until its repo is located.
- **InfoLegacy** (Play listing for a "verified biography" app) — proprietary, web-centric, no repo; not a code reference.
- **Storyteller / memoir-specific Play apps** — no open-source memoir-specific Android app surfaced in search beyond the above; the memoir niche is effectively unserved in FOSS, which is the MemoirForge opening.

## Bottom line for the coordinator
Top reverse-engineering targets: **StoryPad** (timeline journal UX + offline model), **Memex** (voice→AI timeline + Ollama + SQLite), **Palimpsest** (Kotlin/Compose encrypted diary + backup — best code-level match), **DailyBeat** (only verified PDF-export flow + encrypted backup), **TaoSheng** (ambient voice→memory; FSL licence — ideas only). Output-side: **Calibre** (EPUB generation) + **KOReader/Librera** (rendering). Notes/search engines: **Joplin, Markor, Logseq**. Licence caution: MemoirForge is presumably GPLv3-compatible; AGPL-3.0 (Joplin/Logseq/KOReader/Standard Notes) code reuse triggers AGPL obligations, and TaoSheng's FSL is not open source.
