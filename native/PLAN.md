# Mizan for Android: the Kotlin rewrite, stage by stage

The web app stays live until this app has caught up. Data keys match the web app (`"YYYY-MM-DD|field"` log, `life` map) so sync can be added without converting anything.

1. Done: project, Garden theme, bottom bar, Today (garden, mood, weight, steps, sleep, water jug).
2. Done: More: Journal, Calendar, My habits, Goals, Library, Money, Vision board, Notes, Sunday reset, Life areas, Breathe.
3. Done: Routine (the day's timeline, My day) and Meals (plan, recipes, food log, grocery list).
4. Done: Exercise: library, today's workout, the workout session, progress.
5. Done: Care: skin, teeth, cleaning, products.
6. Done: Profile and settings, themes, sign-in, and bringing the account data in, and two-way sync (off until switched on in Account; only an allow-list of values is written, see data/SyncState.kt).
7. Done: water reminder notification with "+ Glass", Health Connect (steps, sleep, weight, read only). Home-screen widget (My day and water).
8. Retire the web shell: this app takes over the main download.

## Where it stands

Stages 1 to 7 are built. Before stage 8 (this app replacing the main download) it needs a run on a real phone:
nothing here has been used on a device, only compiled, rendered in the screenshot test and checked by that test.

Known gaps against the web app: two-way sync has not been tried on a real phone or account, exercise videos,
warm-ups and focus routines, progress charts and badges, the food log with custom foods and dish swaps,
prayer times, product stock, pictures on vision cards, the web app's display font.
