# Mizan for Android: the Kotlin rewrite, stage by stage

The web app stays live until this app has caught up. Data keys match the web app (`"YYYY-MM-DD|field"` log, `life` map) so sync can be added without converting anything.

1. Done: project, Garden theme, bottom bar, Today (garden, mood, weight, steps, sleep, water jug).
2. Done: More: Journal, Calendar, My habits, Goals, Library, Money, Vision board, Notes, Sunday reset, Life areas, Breathe.
3. Done: Routine (the day's timeline, My day) and Meals (plan, recipes, food log, grocery list).
4. Done: Exercise: library, today's workout, the workout session, progress.
5. Done: Care: skin, teeth, cleaning, products.
6. Done: Profile and settings, themes, sign-in, and bringing the account data in, and two-way sync (off until switched on in Account; only an allow-list of values is written, see data/SyncState.kt).
7. Done: water reminder notification with "+ Glass", Health Connect (steps, sleep, weight, read only). Home-screen widget (My day and water).
8. Done: the old web-shell app is retired, and this app is the main download, named "Mizan".
9. Done: daily prayer tracker, built with the web app at the same time (data/PrayerLog.kt, ui/Prayers.kt; plus.js "Daily prayers"). Prayer time notifications exist only here (data/Reminders.kt); their switch stays on the phone and is not synced.

## Where it stands

All nine stages are built. PARITY.md lists every part of the web app and how this app does it.

Not proven on a real phone by a test here, only by use: the fingerprint prompt, the in-app update, camera and photo picker,
reminders, Health Connect, the room meters and sharing a scale report. "Delete cloud data" is left to the web app on purpose.
