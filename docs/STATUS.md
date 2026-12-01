# Implementation status (v1.0.0)

**Verification:** v1.0.1 fixes the first CI failure (Kotlin `catch (_: …)` is not accepted by Kotlin 2.0.20) and moves upload-artifact to v6 (Node 24). The desk-check found no other compile errors, but the first green GitHub Actions run is still the real proof.
The first GitHub Actions run is the real compile check; expect to fix a few small compiler errors. Unit tests exist for the scoring, planner and voice parser; they have not been executed yet.
No instrumented/UI tests, migration tests, or device tests have been run.

## Built
| Area | Status |
|---|---|
| Tasks: add / edit / delete (with undo) / duplicate / complete (with undo) / search / filter, status (In Progress, On Hold, Cancelled), category, estimate, energy, impact, notes | ✅ |
| User-controlled priorities P1–P5, Priority Lock flag, Power 3 (max 3) | ✅ (lock protects against automated changes; the app never auto-changes priority) |
| Points ledger: idempotent awards, early-finish bonus, Power 3 bonus, reversal on reopen, committed weight frozen on entering today's plan | ✅ |
| Productivity Score (45/25/15/10/5, redistribution, insufficient-data state, levels, suggestions) | ✅ |
| Reminders by priority (AlarmManager), actions Done / Snooze 10m / Snooze 1h / Open, cancel on complete/delete, restore after reboot/update/time-zone change, quiet hours | ✅ |
| Voice: system speech recognizer, language picker, rule-based EN/HI/MR parser, confirm-before-execute, optional spoken reply, typed fallback | ✅ (parser is keyword-based, not a full NLU) |
| Home dashboard: score ring, points, level, streak, Power 3, Next Best Action (with reason), workload meter, Priority Debt, energy selector | ✅ |
| Analytics 7/30 days: score + completion charts, summary, priority/category breakdown, CSV share | ✅ |
| Focus Zone: timer persisted across restarts, task link, history, daily goal, +5 points | ✅ (no pause, no ambient sound, no DND) |
| Eisenhower Matrix, Agenda, Achievements/badges, Settings (theme, capacity, quiet hours), export, delete-all, sample data | ✅ |
| Android share-to-task (text), adaptive launcher icon (incl. themed), Material 3 light/dark | ✅ |

## Not built yet (needs a later phase; nothing here is faked in the UI)
Firebase Auth / Firestore sync / FCM (needs your `google-services.json`), Google sign-in, guest-to-account upgrade, profile and onboarding, recurring tasks, subtasks, attachments, dependencies, templates, drag-and-drop reorder, custom priority names/colours/points, Smart Day Planner and Rescue My Day, Goal Reverse Planning and Habits, AI coach and Digital Twin (needs a secure backend), Voice Brain Dump, calendar/ICS/OCR, home-screen widgets, PDF/Excel reports, biometric lock, Google Play Billing, admin panel, Hilt (a manual container is used), additional languages' NLU beyond EN/HI/MR, Play Store graphics.

`backend/firestore.rules` is a starter rule set for the future sync phase.
