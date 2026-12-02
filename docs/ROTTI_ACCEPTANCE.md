# RottiImmersion acceptance ledger

Baseline: e91a7346a459fb5d564e3aafa15fd4dbc157bf38, version 1.4.2. Audit: 2026-12-02 UTC.

Status vocabulary: CI verified = observed successful CI step; partial = inspected implementation exists but behavior not established; pending = not established. No physical-device acceptance has been performed by this audit.

| Requirement | Status | Evidence / remaining acceptance |
| --- | --- | --- |
| Build, unit tests, lint | CI verified | [Run 46782617372](https://github.com/rafaelalexislopezovalle-beep/RottiImmersion/actions/runs/46782617372), build job 143128476055, BUILD SUCCESSFUL; stereo mix tests passed. |
| Original signing certificate | CI verified | Signing job 143130485813, original-certificate verification step successful. |
| Signed APK identity and SHA256SUMS | Partial | [Signed artifact 15558621228](https://github.com/rafaelalexislopezovalle-beep/RottiImmersion/actions/runs/46782617372/artifacts/15558621228); signing log generates SHA256SUMS.txt. Independent APK extraction, manifest and checksum verification pending. |
| Black #0B0B0B, orange #FF7A00, neutral gray, blue-headphone Rottweiler icon | Partial | RottiLibrary declares exact black/orange constants; launcher resources exist. Verify all screens and icon visually on Samsung. |
| Cinema home, featured, continue watching, no duplicates, search, filters, artwork, details | Partial | RottiLibrary CinemaView, CinemaAdapter, findPosters, openDetails, refresh and matchesFilter inspected. Verify actual deduplication, progress, legal/local artwork and navigation. |
| Custom universes, ordering, seasons, episodes, local folders | Partial | RottiUniverse.universe and RottiLibraryOrder exist; CRUD, deletion without deleting media, chronological ordering and import behavior need validation. |
| Audio/video player, gestures, speed, tracks, subtitles, replay, continuous/background playback | Partial | VideoPlayerControlsView contains touch, seek, speed and auto-hide logic. User reported overlapping controls and clipped time labels; prioritize layout regression and Samsung test. Remaining player capabilities not yet verified. |
| Statistics by screen, media, language, condensed, repeated, source, active/passive, external | Partial | RottiImmersionTracker has screenOn, videoVisible, repeated, checkpoint and identity reconciliation; RottiImmersionPanel has classification dialog. Verify time accounting and all dimensions, including manual classification. |
| Adjustable daily and individual goals, widget, streaks, graphs, calendar, historical totals, CSV | Partial | RottiImmersionPanel has WeeklyChart, GoalRing, history and csvCell; RottiGoalWidget exists. Verify every requirement, export contents and widget updates. |
| MP3 conversion and optional safe replacement | Partial | RottiAudioConverter.verify and RottiConvertActivity.replaceOriginal, confirmVerifiedReplacement and sourceFingerprint inspected. Verify failure paths, source preservation, playback history and output quality. |
| Permanent history, backups, restore, device migration | Partial | RottiMigrationBundle.unpack/write, RottiAutoBackupWorker.schedule/disable/doWork and identity reconciliation exist. Verify deletion/reimport, corruption handling, migration and restoration. |
| PC/Drive synchronization | Pending | Assess supported mechanisms and consent; no credential assumptions. |
| RSS, subscriptions, queues and upstream compatibility | Pending | Regression acceptance needed beyond existing CI. |
| ElevenReader and BOOX | Pending | Establish supported public links/manual logging; no unsupported API claims. |
| Installation, launch, UI and persistence regression | Pending | Add emulator checks if feasible; final Samsung acceptance requires user. |

## Delivery gates

Keep applicationId and original certificate, non-force updates, incremental commits, existing tests and lint. Never delete source media without explicit confirmation and verified replacement. Preserve prior data and compatibility. A green build alone is not functional acceptance. Before final delivery verify signed APK manifest/versionCode, certificate and SHA256SUMS against extracted bytes; record limitations and actual test evidence here. Next increment: inspect video control layout and theme, fix overlap/clipping with minimal changes and test before advancing.
