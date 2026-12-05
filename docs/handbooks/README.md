# Handbooks

Masterbook PDFs placed in this repo as reference material. Each entry below links the book, its fit for MemoirForge, and the decisions it raises. These are documentation-only draft PRs — Glenn is the sole merge authority.

## Offline Backup, Restore, Encrypted Portability & Schema Migration — Complete 10-Pack Masterbook

- **File:** [`offline_backup_restore_encrypted_portability_complete_masterbook.pdf`](offline_backup_restore_encrypted_portability_complete_masterbook.pdf) (1,299,748 bytes)
- **Set:** #59 (Wave 4, book 4 of 5). Closes matrix gap #8: backup, restore & data portability (LexiForge X-M1).
- **Notes:** `~/workspace/research_notes/offline-backup-restore-portability-master-handbook-notes.md`
- **Fit: MEDIUM.** MemoirForge is the closest repo in the program to Pack 6 + Pack 1's human-readable shape — but the binary backup is missing.
  - **Already built:** Pack 6's future-version refusal is in code (`MemoirDatabase.kt`: `require(version <= 1) { "Memoir database is newer than this app; no data was changed" }` — PRAGMA `user_version = 1`, WAL on, `busy_timeout = 5000`). The SAF Markdown export (`MemoirExporter.kt` + `MainActivity.kt`, longest-match case-preserving pseudonym substitution) is Pack 1's "human-readable export alongside binary backup" — except there is no binary backup, so the readable export IS the only portability story today.
  - **Missing:** no binary backup of any kind; no restore/import of any kind; no migration chain (version 0 → 1 only, schema applied once — the refusal is built, the upcaster chain is not).
  - **Auto Backup posture is the most complete in the program** (C2): `allowBackup="false"` + `fullBackupContent="false"` + `data_extraction_rules.xml` excluding everything in both cloud-backup and device-transfer. Deliberate and correct for a private-journal app — and it makes the missing explicit backup more acute, since nothing else preserves the data either.
- **Decision D6:** add a binary backup (VACUUM INTO + manifest.json alongside the Markdown export, Prompt 1) plus the Pack 6 migration story, or keep Markdown-only?
- **Cross-book note:** the book's size numbers are template values — Pack 8's "137 MB lexicons / 141 MB Whisper weights" describe no repo here (C1; LexiForge's lexicon is 0.19 MB, its GGUF models 491–2,105 MB; whisper.cpp is not built in MemoirForge either). Do not quote them in a PR body.
