# Mizan parity audit: web app (OLD, reference) vs Kotlin app (NEW)

Audited 2026-12-22. The audit started at commit 7642872 with uncommitted `native/` changes, which were committed during the audit as **941cf66** (week strip and 14-week plan card on Today, plan-based default routine/days); findings include that work. Where a row says "uncommitted", read "941cf66".

Paths: OLD = repo root (`app.js`, `life.js`, …). NEW = `native/app/src/main/java/io/github/idarkdeveloper/mizan/` (`ui/*.kt`, `data/*.kt`). Size S / M / L. Verification is by reading code (and running the meal-plan generator); neither app was run on a device.

Order: 0 App shell · 1 Today · 2 Exercise · 3 Workout session · 4 Meal · 5 Care · 6 Routine · 7 Daily log · 9 More and planners · 10 Profile · 11 Account and sync · 12 Notifications · 13 Widget, Health, app update · 14 First run, help, data · 15 Priority list.

## Bugs found in the NEW app (fix these first)
| # | Where (new) | Problem | Size |
|---|---|---|---|
| B1 | data/Health.kt:36,41,46; MainActivity onResume | Health Connect **overwrites values you typed** on every resume. Old `hcPut` (app.js:5289-5298) never overwrites a value you entered or changed by hand | S |
| B2 | ui/Care.kt:60,63; ui/Routine.kt; ui/Today.kt:117 | Care ticks are stored as `rt:care:<id>`; the web and synced data use `care:<id>` (app.js:3180), so imported ticks don't show and future sync will not match | S |
| B3 | data/Content.kt:104-107 | Recipe steps containing `{cook:ingredient}` are not handled by the regex, so the raw placeholder is printed (11 steps in content.json) | S (+export PF_COOK) |
| B4 | ui/Routine.kt:34,38; data/Care.kt:36 | Care routines timed "Morning/Midday/Evening/Bedtime" show the word as the time and sort after every clock time; a 00:30 item sorts first | S |
| B5 | data/Store.kt reset() (~line 105) | "Reset all progress" clears prefs but not the in-memory `waterReminder` / `healthConnected` state (switches stay on until restart) and does not cancel the alarm | S |
| B6 | ui/Routine.kt:33,66 vs data/Training.kt `didWorkout` | "Workout" can be ticked by hand in Routine (`rt:workout`) while Today/Exercise still offer "Start workout" (they read `w:<day>`) | S |
| B7 | ui/Exercise.kt WorkoutScreen (`remember`) | Set results are lost if Android recreates the activity or kills the process mid-workout (`ex` is saveable, the results are not). Old app keeps a draft in sessionStorage | S |

## 0. App shell (all screens)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| G1 | app.js:519-541 | Toast after nearly every action, many with **Undo** (5 s), e.g. "Added X · N kcal", "Deleted", "Goal added" | No toast/snackbar anywhere | M | – |
| G2 | app.js:545-662 | Editors and pickers open as **bottom sheets** (drag to dismiss, handle, title, ✕) | Full screens or centred Material AlertDialogs (Today.kt:463-502) | M | – |
| G3 | app.js:545-555 | Shared confirm before destructive actions (discard workout, delete workout, reset, sign out, delete cloud copy) | Only Reset asks (Profile.kt:~115) | S | – |
| G4 | styles.css:165,1604; index.html:15 | Fonts: Inter (body), Space Grotesk (display), **Instrument Serif** in the Garden theme | System serif / system sans (Theme.kt `display = FontFamily.Serif`) | S | ship the three font files (OFL) |
| G5 | app.js:6106-6112, styles.css themes | Theme also drives per-exercise art hue, warn/danger/info colours, status-bar colour | 4 palettes with no warn/danger tokens; "over target" style warnings have no colour | S | – |
| G6 | app.js:764-800, styles.css:1477-1615 | Motion: bars/rings animate, numbers and ticks "pop", segmented pill slides, garden plants grow and bloom; all off with reduced motion | Some bar/plant/jug animation; no reduced-motion handling in the Compose code | S | – |
| G7 | index.html boot screen; app.js:706-734 | Branded loading screen (animated mark "Mizan · Getting your day ready"); skeleton "Getting your data from your account…" after first sign-in | Plain window background; no skeleton | S | – |
| G8 | app.js:5597-5606 | Back: close sheet → cancel-workout confirm → sections go to Today → Today minimises | App.kt:56: similar for tabs; inside a workout Back leaves without asking; More sub-screens OK | S | – |
| G9 | index.html:73-78, styles.css:288-314 | Wide screens: sidebar with brand and "where your data lives" footer | Bottom bar at every width (no tablet/foldable layout) | S–M | – |
| G10 | index.html `theme-color`, icons/ | App name "Mizan" | Launcher label "Mizan Native" (res/values/strings.xml); rename at stage 8 | S | – |
| G11 | app.js:829-834 (hash routes) | Deep links to sections (used by notifications: `#/plan`, `#/today`) | No deep links; every tap on a notification or widget opens the current tab | S | – |

## 1. Today (`app.js:974-1114`), cards in old order
Old order: garden hero · update banner · workout reminder banner · meal-plan banner · My day · mood · workout card · 7-day strip · 14-week plan · "How levels work" tip · "Today at a glance / Log" header · Food card · Weight, Steps, Sleep, Water tiles · watch line.
New order (Today.kt:100-250): garden · My day · mood · workout · week row · plan · Food · Weight/Steps · Sleep/Water.

| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| TD1 | app.js:840-846 | Greeting "Morning, Name" (first name, capitalised); without a name "Good morning/afternoon/evening"; before 05:00 "Evening" | Today.kt:268,301: full name as typed; without name just "Morning"; before 05:00 "Good night" | S | – |
| TD2 | app.js:3528-3531 | Line under the date: "Outside 4°, cloudy · Room 21.5°, 48% humidity" | nothing | M | weather/meter (R27, R28) |
| TD3 | app.js:1054, info-streak | Streak pill (flame + number), tap → sheet "Activity streak": explanation, "Current: N · Best: M" | Today.kt:306: "N days in a row", not tappable, no best | S | – |
| TD4 | app.js:462-477 | **Streak rule**: consecutive *scheduled training days with a logged workout*; rest days don't break it; today not done yet doesn't break it | Today.kt:505-510: days in a row with *any* log entry (water, imported weight…). Different number | S | workout history |
| TD5 | garden.js:19-48 | Scene: 4 sky phases (night ≥20 or <5, dawn 5-8, day 8-17, dusk), stars, orb position per phase, treeline, 3 hills, 4 different flower shapes, sway; finished plant plays a bloom | Today.kt:265-332: night <6, sun/moon, 2 hills, one flower shape, no stars/trees/bloom moment | M | – |
| TD6 | app.js:1033-1041; life.js:139 | Plants: Workout (only on training days), Food = kcal eaten ÷ 90 % of target, Water, Steps, Sleep, Care (only if any), **plus up to 3 of your habits** | Today.kt:111-118: Food = ticked plan meals ÷ 4; no habit plants; Care plant always present | S | – |
| TD7 | app.js:848-856, 989-996 | **Week strip is tappable**: rolling window (5 past days, today, tomorrow); picking a day changes the workout card ("Upcoming", "Missed", "Completed") and lets you log a past workout; marks ✓ done / dumbbell for upcoming training days | Today.kt:155-173: fixed Mon–Sun, not tappable, "✓"/"•"; sits below the workout card in both | M | history |
| TD8 | app.js:858-866 | Banner "It's past 18:00 — today's session is still waiting for you." when the daily reminder is on | nothing | S | – |
| TD9 | app.js:877-947 | Banner "Next week's meal plan is ready." / "This week's…" + "Shop tomorrow…/Shops are closed tomorrow…" + **Groceries** button, from the reminder day to Saturday until you tick a grocery item | nothing | S | – |
| TD10 | app.js:910-932 | "A new version of the app is ready." + Update button with download progress | nothing | M | – |
| TD11 | app.js:3373-3387 | My day row: progress ring with %, "Next HH:MM · title" = first undone item no older than 30 min, **one-tap tick** of that item on the row, "All done. Sleep well." | Today.kt:122-134: card with % and bar, next = first undone regardless of clock, no quick tick, "Everything is done. Well done." | S | – |
| TD12 | life.js:34 | Mood card link becomes "Today's entry" once written | always "Write a few lines"; no toast "Feeling good: noted" | S | – |
| TD13 | app.js:998-1023 | **Workout card**: hero of first exercise with badge "about N min"; eyebrow "Today's workout"; title = routine name ("Dumbbell Full Body"); "5 exercises · 15 sets · done ✓"; round **adjust-routine** button; row of exercise thumbnails (each opens the exercise); **Start workout / Train again / Upcoming** | Today.kt:137-153: hero, step names joined by "·", "N exercises · about X min", Start or "Done for today. Well done.". No routine name, set count, thumbnails, adjust button, "Train again" | M | – |
| TD14 | app.js:1015-1018 | Expandable "See all N exercises · rest 90 s": rows (photo, name, "Pushups · Level 2 · 2 × 15", level dots) and "Rest timer 90 s · Change" | "See the exercises" jumps to Exercise tab | S | – |
| TD15 | app.js:1013 | Minutes = sets × (rest s + 45) / 60 + warm-up minutes, min 5 | Today.kt:147: sets × 2 + 4 | S | – |
| TD16 | app.js:1024-1026 | Rest day card: **Log a walk** and **10-min mobility** buttons (W19) | text + "See all exercises" | S | WARMUPS |
| TD17 | app.js:3798-3814 | Plan card is **tappable**; "Starts tomorrow / Starts Mon 23 Nov · rest today", "From then:"; "… steps a day · strength Tue, Thu, Sat · Sun brisk walk, 45 min"; pill "Now 108.2 kg · on track / 1.2 kg above" using the 7-day average | Today.kt:175-194 (uncommitted): not tappable; uses today's/last weight; shows phase focus line instead of "strength Tue, Thu, Sat"; no start-date line | S | – |
| TD18 | app.js:3816-3843 | **14-week plan sheet**: intro (start weight → target, 85 kg), "This week: <phase>" box with focus, strength text (recovery week variant), steps, cardio bullets, "About 1,800–1,900 kcal and 135 g protein a day", week-by-week list (dates, phase, steps, kg), safety footnote, "Strength routine: X" button | nothing | M | already in `goalPlan` export |
| TD19 | app.js:3783-3796 | Each new phase raises the step goal (7,000 → 9,000 → 10,000) once; plan sets rate 1 kg/week | Store.seedPlan (uncommitted) sets steps **once** at first run; phase changes never update it; no rate | S | – |
| TD20 | app.js:1068, intro-sheet (ACTIONS) | First-run row "New here? How levels work" (dismissable) → sheet with 3 points + "Got it" | nothing | S | – |
| TD21 | app.js:1070, 1088 | Section header "Today at a glance" with **Trends** and **Daily log** links | no header, no links (no such screens) | S | – |
| TD22 | app.js:1071-1090 | **Food card**: barcode and "+" buttons; ring = % of calorie target; "1,240 kcal of 2,150 · 910 left / N over" or "No target yet · Set your target" | Today.kt:196-213: "eaten of *planned* kcal", "x of y g protein", "Recipes" button | L (needs T4, ML28+) | see 4 |
| TD23 | app.js:1814-1823 | Four macro tiles Protein / Fat / Sugar / Salt "v/max g" + "All nutrients" | nothing | M | per-dish nutrients |
| TD24 | app.js:1825-1832 | Plan meal tick **logs the meal** into the food log; text cut at 38 chars; "Today's food (N)" link opens the list | tick sets a flag only; row taps tick | M | – |
| TD25 | app.js:1096 | Weight tile: 30-day-style sub "↓ 0.4 kg a week · 7.4 kg to goal" / "Last: Mon 14 Dec"; bar = progress from first weight to goal | Today.kt:214-225: "x kg to goal" (absolute, even after passing it) / "Logged today"; bar full/empty = logged today | S | – |
| TD26 | app.js:1042-1044 | Sleep sub "Below target · 7h 30m" in warn colour; "allow in Health Connect" when denied; step sub "N to go today" | similar text, no warn colour / permission hint | S | – |
| TD27 | app.js:1100-1108 | Water tile and "+ 250 ml" | present (matches), toast missing | – | – |
| TD28 | app.js:5430-5436 | Watch line "Watch today: 1 workout, 42 min · 310 active kcal · synced 5 min ago" → health sheet | nothing | M | – |

## 2. Exercise tab

Old: `app.js:1115-1257` (section, grid, category, exercise detail), `1260-1310` (videos), `1312-1453` (Progress), sheets `4968-5029`, `5148-5162`; data `data.js`, `dumbbells.js`, `moves.js`, `videos.js`. New: `ui/Exercise.kt`, `data/Training.kt`.

### 2.1 Section frame and the Exercises grid
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| E1 | app.js:1120-1124, 1117-1119 | Title "Exercise", subtitle "**34 exercises · N mastered**", then a 2-tab segmented control **Exercises / Progress** (deep links `#/exercises/list`, `#/exercises/progress`) | Exercise.kt:137: title "Exercise", subtitle = today's status ("Rest day. A walk or some mobility helps you recover." / "Today's workout is done." / "N exercises today."); **no tabs, no Progress** | S (tabs) + see 2.4 | none |
| E2 | app.js:1146-1147 | Line "**188 stages in all, easiest first**" and **filter chips "All", "In progress", "Not started"**; empty texts "Nothing in progress yet. Pick an exercise and start with progression 1." / "You have started every exercise." | no line, **no filter chips** | S | none |
| E3 | (old has none) | The old Exercises tab shows only the grid | Exercise.kt:138-163 puts two extra panels above the grid: "Today's workout" (list of today's steps + Start workout) and the plan panel (plan name/desc, "Change", **Training days** M T W T F S S toggles). In the old app these live on Today (workout card) and in sheets (routine, training days) | – (structure differs; decide which to keep) | – |
| E4 | app.js:1131-1142 | Grid cards grouped "With dumbbells N" / "Bodyweight N": photo (current step's photo once started, else the exercise cover), name, "Level 2 · 3 of 10" / "Mastered · …" / "Not started · 10 stages", one segment per stage (done / current / off) | Exercise.kt:164-176, 193-211: same grouping, texts and segments — **matches** | – | – |
| E5 | app.js:196-209, 106-164, 183-195 | Picture fallback chain: photo → **pencil sketch SVG** (`img/sketch/<id>.svg`, 23 files) → **stick-figure SVG** drawn from `POSES`, on a tinted background whose hue comes from `CAT_HUE` (+4° per stage); the figure also shows while the photo loads | Exercise.kt:183-190: photo from `assets/img/*.webp` only (copied at build time, native/app/build.gradle.kts:72-76); when there is no photo the box is an **empty grey panel**. No sketches, no figure, no per-exercise tint | M | sketches: copy `img/sketch/*.svg` (needs an SVG decoder or pre-rendered PNG/WebP); `POSES`/`CAT_HUE` tables (app.js:106-181) if the figure is wanted |

### 2.2 "Stages" screen (old `#/category/<id>`)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| E6 | app.js:1156-1164 | Top bar with back arrow + exercise name; hero = the **exercise's own cover picture** (`media(c.id, c.id)`); "<Name> stages"; guidance paragraph | Exercise.kt:95-98: header, hero photo = **the current step's** photo first, then the cover (differs once you have started), same heading and paragraph. | S | none |
| E7 | app.js:1166-1176 | Row: thumbnail, "Progression N" + a small **"Current" tag** on your step (only if the exercise is started), step name, **level ring** + "Level n" (ring is empty for level 1, highlighted "next" once a level is done; "n" = levels done + 1) or check ring + "Mastered" | Exercise.kt:99-116: thumbnail, "Progression N · you are here" (apricot text instead of a tag; shown **even when not started**, because `current()` returns 0, Training.kt:52), name, a **tick box** (not a ring) + "Level n"/"Mastered"; steps *before* the current one are shown as "Mastered" even if their three levels were never done (Exercise.kt:100 `i < cur`), the old app shows their real level | S | none |

### 2.3 Exercise / progression detail (old `#/exercise/<id>`)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| E8 | app.js:1224-1235 | Full-bleed hero photo with glass back button, chip "**Pushups · 3 of 10**", eyebrow "**Current progression**" / "Progression 3", big name over the photo | Exercise.kt:121-122: plain header (name, muscles as subtitle) and a 220 dp photo below | S | none |
| E9 | app.js:1234, 1260-1310, videos.js | **"Watch how" button** on the hero → sheet with (a) Mizan's own looping demo clip (`video/db-goblet.mp4`, `video/db-bench.mp4`; text "Mizan demo clip (AI-generated). Copy the slow, controlled tempo…") + "Full tutorial (YouTube)", or (b) the YouTube tutorial in the privacy player with "Title · Channel · Open in YouTube", note "Tutorials are by other creators…"; **"Use a different video"** (paste a YouTube link/id, validated; saved per progression in synced `videos`), "Back to the suggested video" | nothing | M | **Export `PF_VIDEOS`** (videos.js: 100 entries progId → [youtubeId, title, channel]; weight steps share their exercise's entry) and `PF_CLIPS` + ship `video/*.mp4`; import `videos` from the account |
| E10 | app.js:1236-1241, 1203-1211, 1184-1191 | **Levels card**: heading "Level 2 of 3" + "Target **2 sets of 15**" (or "Mastered" + trophy); three level columns each with a **progress bar** (done = full; current = sets that hit the target in the latest workout ÷ sets, shown "1 / 2"), "Level n", "2 × 15"; sentence "Hit 2 sets of 15 in one workout to complete this level." / "You have mastered this progression." | Exercise.kt:124-127: panel "Three levels" with three text lines "Level 1: 1 × 10 reps" (green when done). No current-level heading, no target sentence, no per-level progress | S–M | none (needs workout history for the "1 / 2") |
| E11 | app.js:1240, 5863 | Link **"Make this my current progression"** (when it is not the current one) → toast "<Step> is now your current <exercise> progression" | nothing — in the new app the current step can only change by finishing level 3 | S | none |
| E12 | app.js:1253-1256, 5003-5013, 5716-5717 | Bottom actions: **"Log sets"** (quick log of this one exercise, see W20) and **"Swap"** → sheet "<Exercise> progression": "Pick the progression you can do comfortably with good form.", radio list "n. Name — Level 2 · 2 sets of 15" / "Mastered" | nothing | M | none |
| E13 | app.js:1242-1243 | Overview paragraph, then **muscle chips**: primary (solid) and secondary (dashed) | overview in a panel (Exercise.kt:123); muscles as one subtitle line "Chest · also Triceps, Shoulders" (Exercise.kt:121) | S | none |
| E14 | app.js:1244-1248, 1213-1221 | 3-tab control **"How to" / "Form cues" / "Easier / harder"**; Form cues = bullet list `p.cues`; third tab headings "Make it easier" / "Make it harder" | Exercise.kt:128-133: "How to do it" list, then "Too hard?" and "Too easy?" panels, all on one page. **No form cues at all** | S | **`cues` is not exported** (export-native.js:28 picks id, name, type, perSide, weight, overview, primary, secondary, levels, steps, harder, easier) → add `cues` |
| E15 | app.js:1249-1252 | Previous / next progression links at the bottom ("‹ Incline Pushups", "Full Pushups ›") | nothing | S | none |
| E16 | app.js:447-451 | Target wording: "2 sets of 15", "1 hold of 30 seconds", "… per side" | Exercise.kt:75: "2 × 15 reps", "… seconds", "… each side" | S | none |

### 2.4 Progress tab (old `progressPanel`, app.js:1427-1443) — entirely missing
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| E17 | app.js:1431-1437 | Three stat buttons: "**N 🔥 Day streak**" (opens streak info), "**N Workouts**", "**N/188 Mastered**"; before the first workout a card "No workouts yet. Your first one starts your streak." + "Today's session" | nothing | S | needs workout history (W16) |
| E18 | app.js:1438-1441 | 4 sub-tabs **Strength / Body / Steps / Workouts** | nothing | – | – |
| E19 | app.js:1344-1348, 1323-1329 | Strength → **"Mastery ladders"** card: one row per exercise (colour dot, name, segment bar per stage, "m/n" mastered), legend Mastered / Current / Not yet, tap opens the stages screen | nothing | S | none |
| E20 | app.js:1349-1350, 1330-1340, 284-288, 479-482, 5864-… | Strength → **"Challenges"** (N joined): Pushup Ladder, Pullup Ladder, Squat Ladder (first 5 stages × 3 levels = 15 steps each): "done / total", segment bar, "Next badge: master <step>" / "Completed. Every badge earned.", **Join** / Continue | nothing | M | none (state `joined`) |
| E21 | app.js:1351-1352, 484-501, 1447-1453, 291-296 | Strength → **"Badges" n / 14**: Warmed Up (3), In Motion (5), Locked In (10), Iron Will (30) streak badges; First Rep; Ten Down; Half Century; First Mastery; Five Mastered; Twenty Mastered; Explorer (start 6 exercises); the three ladder badges — medal with number/lock, hint text | nothing | M | none |
| E22 | app.js:1353-1356, 1316-1320 | Strength → last 2 workouts + "All workouts" | nothing | S | – |
| E23 | app.js:1359-1409 | **Body** sub-tab: Weight card (latest, 7-day average, "x kg to goal", weekly change, 30-day chart, verdict box "On track." / "Slower than planned." / "Not losing yet." with ETA month, or "Goal reached. Set a new goal in Profile → Goals."); Body fat & muscle card; Measurements board; **"Last 7 days" averages** (Food kcal vs target, Steps % of goal, Sleep % of goal) | nothing | L (shares T10–T21) | none |
| E24 | app.js:1429 | **Steps** sub-tab = the Steps/Sleep/Water tiles + "Glass of water" + Trends (T22-T23) | nothing | – | – |
| E25 | app.js:1411-1424, 5148-5162 | **Workouts** sub-tab: history grouped by month ("December 2026 · 5 workouts"), rows "Wed 16 Dec — Foundation · 2 exercises · 18:42"; tap → sheet with each exercise "Name · Level n", the set values, "— target hit", **Delete workout** ("Deleting a workout does not undo levels already earned."); empty state with link to Today | nothing. New app stores one record per day in the planner map (`w:<day>`, Training.kt:89) that no screen reads back, and does not import the account's `history`/workouts (Store.kt:75-95) | M | none |

### 2.5 Routine (plan) and training days
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| E26 | app.js:4968-5000, 226-282, 5697-5715 | Sheet "Choose a routine", part 1: **"Which body parts do you want to focus on?"** — equipment switch "Dumbbells + bench" / "Bodyweight only"; multi-select Whole body, Stomach & core, Legs & glutes, Chest, Back, Shoulders, Arms (with descriptions); live preview card "Focus: Legs & Arms — Session 1: …, Session 2: …"; "Use this routine". Stored as `routineId = "focus:<parts>:<db|bw>"` | **Missing.** Only the 8 ready-made routines (Exercise.kt:88-91). `importCloud` explicitly skips focus routines (Store.kt:87), so a user on a focus routine silently gets "Foundation Routine" in the new app | M | Port `FOCUS_PARTS`, `FOCUS_POOL`, `focusRoutine()` (app.js:229-282) — logic, not content.json |
| E27 | app.js:4991-4999 | Part 2 "Or pick a ready-made routine": name, description + "N rotating sessions."; toast "Routine: <name>" | Exercise.kt:88-91: full screen "Choose a plan — It decides which exercises each session has."; name + desc, no session count. The old app calls it **routine**, the new app **plan** | S | none |
| E28 | app.js:329, 3785-3793 | `defaultState` says Mon/Tue/Thu/Fri + Foundation, but `seedGoalPlan` immediately sets **Tue/Thu/Sat + Dumbbell Full Body** on every install | working tree now defaults to the same from `goalPlan` (Training.kt:28-49): **not a gap** once committed | – | – |
| E29 | app.js:5023-5029 | Sheet "Training days": explanation, 7 buttons Mo…Su, "N days per week. Most people do well with 3–4." | Exercise.kt:152-162: inline row of single letters M T W T F S S under "Training days" | S | none |
| E30 | app.js:427-435 | Session choice: sessions rotate by week index since Mon 1 Jan 2024 × number of training days + position of the day | Training.kt:58-63: same formula — **matches** | – | – |
| E31 | app.js:3785-3797 (seedGoalPlan), goalplan.js | For the owner the 14-week plan seeds routine "Dumbbell Full Body" on Tue/Thu/Sat, goal 85 kg at 1 kg/week and a step goal per phase (7,000 / 9,000 / 10,000) | nothing (values arrive only via account import: routineId, trainingDays, goals) | S | goalplan.js constants if the plan card is built |

## 3. Workout session

Old: `app.js:4453-4798` (draft, warm-up, view, actions), `4817-4963` (evaluate, save, summary, timers, beep), actions `5739-5797`. New: `Exercise.kt:213-267` (`WorkoutScreen`), `Training.kt:75-92` (`finish`).

| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| W1 | app.js:5739-5748 | Start: any training day you select on Today (today or a past day; future days disabled); un-started exercises start at stage 1; a **draft** is kept in sessionStorage so a reload resumes the workout | Only today, only once: after a workout is saved, "Start workout" is replaced by "Done for today. Well done." (Today.kt:149, Exercise.kt:143-144); old button reads **"Train again"** and allows a second workout. Progress lives in `remember` state (Exercise.kt:216-219) — lost on process death | S | none |
| W2 | app.js:4552-4622, 4738-4764, 338 | **Guided warm-up** (on by default, switch in Profile): march, arm circles, hip circles + up to 4 moves chosen for the day's exercises (`WARMUP_FOR`); screen "Warm-up — 2 of 6 · about 4 min", segment bar, card with "Timed"/"Reps · each side", name, how-to, big clock or rep count, "Start timer" / "Start 40 s timer (switch sides halfway)" (beep + toast "Switch sides", auto-advance with beep and vibration), "Next: <move>", last one "Start workout"; list of all moves (tap to jump); "Skip"; note "You can turn the warm-up off under Profile → Training." | nothing | M | Port `WARMUPS` (13 moves: name, how, seconds/reps, per side) and `WARMUP_FOR` (app.js:4556-4576) — small tables, could also go in content.json |
| W3 | app.js:4659-4664 | Top bar: ✕ cancel, routine name, **elapsed clock** "12:34 elapsed" (starts after the warm-up), voice on/off button; **segment bar** one per exercise | Header = step name + "Exercise 1 of 2 · set 1 of 3 · target 10 reps", back arrow (Exercise.kt:238). No clock, no segments | S | none |
| W4 | app.js:4665-4671 | **Hero photo** of the exercise with "Pushups · 3 of 10 · Level 2", name, glass **"How to"** button → sheet with "Watch how (video)", numbered steps and **Form cues** (app.js:4793-4797) | **No photo** in the workout; how-to steps are printed at the bottom of the page (Exercise.kt:261-264); no cues, no video | S | cues, videos |
| W5 | app.js:4672-4681 | Set card: "Exercise 1 of 2", "**Set 2 of 3**", "Target 15 reps per side · level 2"; two stat tiles **Target** and **Last set** (the previous set today, or the same set in your last workout, app.js:4711-4716) | Text only in the header; no "Last set" | S | workout history |
| W6 | app.js:4682-4690, 4765-4773 | Big stepper: − / editable number field / +; **holds step by 5 seconds**, reps by 1; label "Reps done" / "Seconds held (, per side)"; range 0–999, value pre-set to the target | Exercise.kt:246-251: − / number / + by 1 for both reps and holds; number is not typeable; pre-set to the target; question "How many reps did you do?" | S | none |
| W7 | app.js:4689, 4911-4935 | **Hold stopwatch**: "Time this hold" → "Stop hold · 23 s"; stopping records the seconds as that set, marks it done, toast "Hold recorded: 23 s", starts the rest | nothing (holds are typed with +/−) | S–M | none |
| W8 | app.js:4691, 5015-5021, 330 | "Rest after this set **90 s**" row with "Change" → sheet "Rest timer": 30 s, 1, 1.5, 2, 3 minutes. **Default 90 s** | **Fixed 60 s** (Exercise.kt:255,257); not configurable; `restSeconds` not imported | S | none |
| W9 | app.js:4649-4655, 4874-4889 | After "Set done" the main button becomes "**Rest 1:27 · Skip**" (m:ss); helper text "Starts a 90 s rest, then moves to set 2." / "Up next: <exercise> · Set 1" / "Last set of the workout."; at 0: **double beep, vibration, toast "Rest over, next set"** | Exercise.kt:239-244: panel "Rest / 47 s / Skip rest" replaces the stepper; **no sound, no vibration**, no helper text; a 60 s rest also starts when moving to the next exercise (same as old) | S | none |
| W10 | app.js:4501-4540, 4781-4782, 4884-4885, 5797 | **Voice coach** (default on, toggle in the session and in Profile): reads "Pushups. Set 1 of 3. 15 reps.", "Set done. Rest 90 seconds.", "10 seconds", "3", "2", "1", "Go. Set 2 of 3…", "Last set done. Great work. Tap finish to save your workout."; also reads warm-up moves | nothing | M (Android TextToSpeech) | none |
| W11 | app.js:4695-4703, 4786-4792, 5793 | **"All sets" list**: every set of the session with ✓ and value; tap a set to jump to it; tap a finished set to redo it; **"+ Add a set"** | Text "Sets so far: 10, 9" (Exercise.kt:260); no jumping back, no extra sets | S–M | none |
| W12 | app.js:4704-4707, 4646-4647 | Footer "5 of 9 sets done" + **"Finish early"** (saves what is done); when all sets are done the main button is "✓ Finish workout" with "Every set is done. Save the workout to check your levels." | The workout saves itself after the last set (Exercise.kt:256); the only other exit is "**Stop without saving**" (Exercise.kt:265) — a half-done workout cannot be saved | S | none |
| W13 | app.js:5749-5754 | Cancel asks "Discard this workout? — Sets you marked will not be saved." [Discard workout] [Keep going] (only if any set is done) | "Stop without saving" and the back arrow leave at once, no question | S | none |
| W14 | app.js:740 (`data-route`), styles | The bottom tab bar is hidden during a workout | Tab bar stays (App.kt:59-75) | S | none |
| W15 | app.js:4817-4834 | **Level rule**: a level is passed when the number of done sets that reach the target is ≥ the level's sets (extra/short sets don't matter); sets `levels[step] = level`; passing level 3 on your *current* step moves you to the next step ("Unlocked <next>") | Training.kt:82-85: passed when you did at least `n` sets and **every** recorded set reaches the target. Equivalent here because the new app always records exactly `n` sets; will diverge once "add a set" exists | S | none |
| W16 | app.js:4836-4852, 334 | Saved as `workouts[]` item { id, at (ISO, date of the selected day + current time), routineName, entries: [{ progId, level, values[], passed }] } — synced, used by history, streak, badges, "Last set", level bars | Training.kt:89-90: `life["w:<day>"] = { at, sets: [{ ladder, step, sets[] }] }` + log `rt:workout` — **a different, non-web format**, one per day (a second workout would overwrite), not in the synced `workouts`/history shape | M | none |
| W17 | app.js:4854-4870 | Summary **sheet "Workout saved"** over Today: celebration (🏆 with a 12-ray burst when you levelled up or earned a badge, else 💪), "You levelled up. Great work!" / "Every session counts. See you next time!"; one row per exercise: ring/✓, name, "15 · 15 · 12 reps — Level 2 complete! Unlocked Full Pushups." / "Target hit" / "Logged — keep at it"; **"New badge(s)"** row; Done | Exercise.kt:222-231: page "Workout done — Saved for Tuesday 22 December." with either "Every set counts. Hit the target in each set to finish a level." or "Level finished" + step names; button "Back to Exercise". No per-exercise results, no unlocked step, no badges, no animation | M | none |
| W18 | app.js:5755-5761 | After finishing you land on **Today** with the summary | you land on the Exercise tab | S | none |
| W19 | app.js:1366-1373 | Rest day: sheet **"10-min mobility"** (9 moves from the warm-up list with times, "Slow and easy, no pain…", **Done** ticks `rt:mobility`) and "Log a walk" (opens Steps) | Text only "A walk or some mobility work helps you recover." (Today.kt:142) | S | WARMUPS |
| W20 | app.js:5762-5776, 4464-4496, 4959-4963 | **Quick log** ("Log sets" on an exercise): sheet "Log <step>" with the level target, one row per set (− / number / + / unit "/side" / ✓), "Add set", "Remove set", "Time a hold", "How to", "Save sets" (saves ticked sets, or every set with a value); saved as a workout named "Quick log", counts for levels/badges; floating rest bar "Rest 1:27 Skip" (app.js:4890-4903) | nothing | M | none |

## 4. Meal tab

Old: `app.js:3008-3135` (plan helpers, recipe sheet), `3839-4147` (day info, dislikes, shifts, top-ups, grocery logic and sheets), `4153-4319` (view), `4321-4417` (actions), food log and add-food sheet `app.js:2265-2580`, data `mealplan.js`, `recipes.js`. New: `ui/Meals.kt` (136 lines), `data/Content.kt`.

### 4.0 The plan itself is not the same plan (verified by running the generator)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML0 | app.js:1622-1640, 3875-3892; mealplan.js:402-421 (`setDislikes`, `setBread`), 423 (`weekPlan`) | The week plan is **generated on the device** from the Monday date **and the user's settings**: foods you don't eat (`hprofile.dislikes`, seeded "cabbage,tea" for the owner, app.js:1636-1638), bread choice (`hprofile.bread`, seeded "durum" ⇒ "½ Dürüm flatbread" wherever the plan had roti, app.js:1637), shifts (evening shift: dinner = the lunch dish and tea dropped from the snack; morning shift: lunch = last night's dinner; meals re-ordered and timed, app.js:3880-3890), grocery stand-ins (`subsFor`, app.js:3034-3059) and "not bought" replacements (`swapBlocked`, app.js:3857-3869) | `content.json` holds plans pre-generated by `tools/export-native.js:15` with **no dislikes and bread = roti** (the generator's defaults), and `Content.meals()` (Content.kt:81-88) reads them as-is. I ran both for the week of 21 Dec 2026: **13 of 28 meal slots differ** from what the web app shows with the owner's settings (e.g. Mon dinner "Chicken curry + Roti + Patta gobhi" in native vs "Chicken curry + ½ Dürüm + Gajar matar" on the web; every snack still has tea). Plans also end at the week of 25 Dec 2028 (114 exported weeks) and before 26 Oct 2026 nothing exists | L (port `weekPlan` + rng/shuffle + pools to Kotlin, ~150 lines of JS) or M (export per-settings variants – not practical) | To generate on device: export `POOLS`, `SEASON`, version cut-over dates/`MAX_*` limits, `GROUPS`, `SWAP`, `ROLE` (mealplan.js:268-498) or port the file. To keep pre-generation: at least export with the owner's dislikes/bread |

### 4.1 Screen frame
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML1 | app.js:4308-4318 | Title **"Meal"**; subtitle "Indian, from German shops · 21 Dec – 27 Dec"; **two tabs "Meals" / "Grocery · N"**; chips **"This week" / "Next week"** ("Next week · ready" from Friday); footer disclaimer "General healthy-eating guidance, not medical advice. If you have diabetes, kidney problems…" | Meals.kt:62 title "Meals", subtitle "x of y kcal eaten · p g protein"; no tabs (grocery is a button at the bottom, Meals.kt:89); **no next-week switch** — the day strip only covers the week of the selected day, which starts as today (Meals.kt:53,63-77), so next week's plan and shopping list cannot be opened; no disclaimer | M | none |
| ML2 | app.js:4225 | From Friday the Grocery tab opens on **next week** automatically | always the selected day's week (Meals.kt:59) | S | none |

### 4.2 Meals tab, top part: day navigator, water, food log, history (old `mealDayPanel`, app.js:4159-4169)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML3 | app.js:4161-4166 | Day navigator (‹ Today ›, "Back to today") that drives the water card and food log for past days | nothing | S | none |
| ML4 | app.js:4209-4220, 4196-4208 | **Water card**: jug drawing with pour animation, "1.25 of 2.5 L" (tap to edit ml), "+ 250 ml" pill, thin progress bar | Not on the Meal tab (the jug tile exists only on Today, Today.kt:205,370-386) | S | none |
| ML5 | app.js:1851-1876 | **Food card** (ring, kcal eaten vs target, macro tiles, "+ Add food", "Scan", "Same as yesterday", logged items with delete) — see T8 | nothing. The new app has **no food log**: "eaten" = ticked plan slots (`rt:meal:<slot>`, Meals.kt:61,85) | L | see ML20-ML33 |
| ML6 | app.js:4168, 4171-4192, 2814-2815 | Row **"History — Calories and protein, last 14 days"** → sheet "Food history": "Last 7 days: about 1,950 kcal a day on the 5 days you logged.", 14 rows (Today / Yesterday / "Mon 14 Dec") with bar vs target (over-target state), kcal and protein, tap = open that day | nothing | M | none |

### 4.3 Meals tab: the plan
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML7 | app.js:4259-4261, 3919-3933 | **Shift row** "Morning shift, 04:00–16:30 — Mon–Fri · meals timed around it" / "No shift this week — Working shifts? Set them and meals are timed around them" → sheet "Shift · week of Mon 21 Dec": three options with full descriptions (Morning shift 04:00–16:30 "Break 09:30–10:00. Breakfast 03:30 at home · lunch in the break · snack 16:45 and dinner 18:30 at home"; Evening shift 13:00–00:30 …; No shift), note "Not set for this week: it follows the rotation…", **Work days** toggles Mo–Su | Shift is chosen on the Care tab only, globally (see C7); the Meal tab ignores it completely | M | none |
| ML8 | app.js:4262-4264, 3903-3918 | **"Foods you don't eat" row** → sheet with chips for Vegetables, Protein, Drinks ("Tea and chai"), and **Bread with meals** ("Dürüm, shop-bought" / "Home-made roti"; "Dürüm: half a flatbread wherever the plan had a roti."); the plan, recipes and grocery list regenerate at once | nothing | M (needs ML0) | `GROUPS` (veg/protein lists) |
| ML9 | app.js:4237-4240, 4270 | Day strip: Mon…Sun buttons each showing the **day's kcal** and "Early"/"Late" on shift days | Meals.kt:64-77: weekday letter + day number, no kcal, no shift mark | S | none |
| ML10 | app.js:4271-4281 | Day card: eyebrow "Today · Tuesday" or date; "2,010 kcal · 128 g protein"; right side "target 2,150 · 135 g"; shift line "**Morning shift**, 04:00–16:30 with travel · break 09:30–10:00"; meals list; shift tip box (SHIFTS[..].tip, app.js:3147,3153); "Using what you bought: x instead of y."; box "**To reach your target, add:** Chicken tikka (150 g), 2 × Roti. About +420 kcal, +38 g protein." (`topUps`, app.js:3936-3947) | Meals.kt:79-88: a bar and a plain list (slot, dish names, kcal, tick, chevron). No day totals card, no target, no shift info, no top-ups | M | none |
| ML11 | app.js:4246-4250, 3135 | Each meal row: slot label + **time and "lunchbox"/note on shift days** ("09:30 · break · last night's dinner · lunchbox"); **every dish is its own link** ("2 × Roti + Dal saag + Salad") opening that dish's recipe; "kcal · g protein"; on today a **"+ Log"** button, or "✓ Logged ✕" which removes the logged meal again | Meal row opens one page with all dishes of the meal (Meals.kt:84,92-111); tick box toggles eaten; protein not shown in the list | S–M | none |
| ML12 | app.js:3014-3019 | Portions read "2 × Roti", "½ Dürüm flatbread", "1½ …" | Content.kt:13: "2 × Roti", "0.5 × Dürüm flatbread" | S | none |
| ML13 | app.js:4251-4258 | Below the day card: the **next two days** as mini cards (day, kcal · g, shift, each meal's text) — tap selects that day | nothing | S | none |
| ML14 | app.js:3950-3970 | "Meal plan · Tuesday" card on the Daily log Food tab with Log buttons, "Plan: X kcal · Y g protein (your target …)", top-up sentence, "Your target is below this plan. Skip a roti at lunch or dinner." | nothing | S (after food log) | none |

### 4.4 Recipe view
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML15 | app.js:3100-3133 | **Recipe sheet per dish**: title = dish; meta "2 servings, 1 bowl each · 620 kcal · 44 g protein · about 25 min"; "Made with turkey mince instead of chicken, from what you bought."; **Ingredients (for N)** — bold amount (rounded to 5 g; "½ tin", "¼ lemon", "3 eggs", app.js:3090-3099) + ingredient + **how to cut it** (", finely chopped", from `PF_CUT` / recipe `cut`); spices line; **Method** numbered, with `{ingredient}` replaced by a friendly name (RECIPE_NAMES app.js:3086) and `{cook:ingredient}` replaced by a cooking time/phrase (`PF_COOK`); tip box | Meals.kt:95-109: one panel per dish with name, "serving · kcal · protein · min" (per single serving, not × portions), "You need" list (amount via Content.kt:98-101: exact grams, "1.5 pieces", no fractions, no cut instructions), "Spices: …", "How to make it" steps where `{ing}` becomes "**250 g chicken**" (amount + lower-cased name, Content.kt:104-107) — different from the old wording; **`{cook:xxx}` placeholders are not handled** (the regex `\{(\w+)\}` does not match the colon, so the raw text "{cook:chicken}" is shown); tip | M | **Export `PF_COOK`, `PF_CUT` (recipes.js:169-221, 482-485) and each recipe's `cut` map**; export script drops them (export-native.js:20) |
| ML16 | app.js:3080-3085, 3106-3121 | A swapped protein borrows the matching dish's method (RECIPE_STYLES) and extra steps are appended for left-over ingredients | no swaps exist | M (after ML25) | – |
| ML17 | (searched app.js for "cooking mode"/"start cooking") | "Start cooking" in the old app is the **Routine step** "Start cooking <meal>" (app.js:3592, see R17); there is **no step-by-step cooking mode screen** in the old app's recipe sheet | – | – | – |

### 4.5 Grocery tab
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML18 | app.js:4285-4289 | Header card: ring "7/23", "**This week, one person**" / "Next week, one person", "Amounts are suggestions, with your daily top-ups. Tap an item to note what you bought or a swap.", "Clear" link (clears every tick of that week) | Meals.kt:123-124: header "Grocery list — Week of 21 Dec. 7 of 23 in the basket." + bar; no Clear | S | none |
| ML19 | app.js:4290-4292 | Section heading with "n / m" count | GroupLabel only (Meals.kt:126) | S | none |
| ML20g | app.js:4015-4051 | Amounts are **rounded for shopping** (whole pieces/tins, next 50 g/ml), shown as "1.5 kg", "750 g", "12 eggs", "6 slices", "1.2 L", and with **shop packs** under it ("4 × 400 g pack", from `ING[id][3]`) | Content.kt:98-101: exact unrounded "1437 g", "12 pieces", "2 tins"; no kg/L, no "eggs"/"slices", no packs | S | **Export the pack info**: `ING[id][3]` = [size, label] is dropped by export-native.js:23 |
| ML21g | app.js:3973-3987, 3936-3947 | List includes the daily **top-ups** needed to reach your calorie/protein target | plan dishes only (Content.kt:91-95) | S (after T4) | none |
| ML22g | app.js:3989-4011, 4018-4025, 4298 | **Leftovers / "Have it"**: what you bought beyond the need in the last 4 weeks (only things that keep: grains, tins, frozen, pantry, Asia shop, eggs, potatoes, onions, lamb leg pieces) is carried over: row shows "500 g left from earlier weeks", amount is reduced, or the row reads **"Have it"** with a disabled, pre-ticked box "Already have it: …" | nothing | M | none |
| ML23g | app.js:4293-4303 | Row = checkbox (tick = bought as suggested, stored `grocery["<monday>|<ing>"] = 1`) + name button that opens the edit sheet + amount; status lines under the name: "Bought 1 kg", "Not bought", "Not bought: the plan uses another dish", "Instead: Turkey mince 400 g", "· meals use x instead" | Row tick only; stored in the planner map as `gro:<monday>` { ing: true } (Meals.kt:119,129) — **different storage** from the web's synced `grocery` map, which `importCloud` does not read (Store.kt:75-95) | S (storage) | none |
| ML24g | app.js:4125-4147, 4384 | **Item sheet**: "Suggested for the week 1.5 kg / 4 × 400 g pack"; "What you bought (g)" field; hint about carry-over ("Bought more than this? What you don't use this week comes off next week's list." / "Fresh food: anything extra isn't carried…"); chips "As suggested", "Not available", "2 × 400 g pack"; Save; "Clear this item" | nothing | M | pack info |
| ML25 | app.js:4141-4144, 4082-4095, 4073-4081, 3034-3059 | **"Bought something else instead?"** — chips of alternatives of the same group (`altsFor`), amount field pre-computed by `swapAmount`, preview box "**Your meals that week:** Palak paneer → Saag chicken …"; saving makes that week's plan, recipes, kcal and grocery list use the stand-in; marking "Not available" without a stand-in auto-picks one of the same kind you are buying (`autoStandIn`, app.js:3022-3030) or swaps the whole meal for another you can cook (`swapBlocked`) | nothing — this is the old app's **"dish swap"** mechanism (there is no separate swap-a-dish button on the plan in the old app; I searched app.js for one) | L | `GROUPS`, `SWAP`, `ROLE`, `POOLS`, `dishWith` naming rules (mealplan.js:468-540) |
| ML26 | app.js:4096-4124 | **"Other…"**: name what you bought ("e.g. Lamb chops, Methi, Halloumi"), amount, optional kcal and protein per 100 g/piece; preview of renamed dishes; registered as a custom ingredient for that week | nothing | M (after ML25) | – |
| ML27 | app.js:4305 | Pantry note at the bottom | same (Meals.kt:132) | – | – |

### 4.6 Add food sheet, barcode, custom and quick foods (old `foodSheet`, app.js:2393-2483) — all missing
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| ML28 | app.js:2437-2441 | Sheet "Add food": meta "to today · 910 kcal left"; **search box** "Search foods and dishes: pizza, kulcha, dal…" (every word must match, app.js:2486-2506); "Scan a barcode" | nothing | L (ML28–ML37 together) | – |
| ML29 | app.js:2442-2443, 2406-2427, 4322-4347 | **My foods** chips ("name · kcal"); tapping one opens a pick panel: name, "kcal · protein · fat/carbs/sugar/salt each", **servings stepper × 0.5 … 10**, live total, "Add to today"; "Edit values" (name, kcal, protein, Save values, "Remove from my foods") | nothing | | **Export starter foods**: `QUICK` (12), `QUICK_DE` (5), `QUICK_DRINKS` (1), `QUICK_OUT` (13) with nutrients from `NUT` (mealplan.js:186-262; seeded by app.js:2509-2531) |
| ML30 | app.js:2444, 2267-2271 | **Dishes from the recipes** (only shown while searching): any of the 92 plan dishes can be logged with servings; nutrients from `dishNut` | nothing | | **Export `NUT` rows / per-dish fat, sat, carbs, sugar, salt** (mealplan.js:186-234) — content.json dishes have only kcal and protein |
| ML31 | app.js:2446, 2398-2402 | **Recent**: last 6 distinct logged foods (not saved ones, not plan meals) | nothing | | – |
| ML32 | app.js:2447, 2428-2436 | **"From today's plan"**: plan meals not yet logged, each with + | nothing | | – |
| ML33 | app.js:2448-2449 | **"Eating out, or not sure?"**: Small 400 / Normal 700 / Big 1,000 kcal | nothing | | – |
| ML34 | app.js:2450-2467, 2850-2875 | **"Other food"** form: Food name; "Add it as" Breakfast/Lunch/Dinner/Snack (marks "(already logged)") or "Just a food, no meal" (required; choosing a meal ticks that plan slot); "Label values are" per serving / per 100 g (+ "You ate (g)"); Calories; "Protein · Eiweiß"; optional label nutrients (Fat · Fett, of which saturates, Carbs · Kohlenhydrate, of which sugar · Zucker, Salt · Salz); "Save to my foods" (checked by default; per-100 g foods saved as "Name (100 g)"); validation messages (app.js:2853-2866); footer "Rough is fine…" | nothing | | – |
| ML35 | app.js:2274-2325, 2373-2392 | **Barcode scan**: camera view with scan line (EAN-13/8, UPC), typed number fallback, lookup in Open Food Facts, messages ("Looking it up…", "Not in Open Food Facts yet…", "Found X, but it has no calories listed…", no-connection text), camera-blocked help; result prefills "Other food" per 100 g with the serving size | nothing (no CAMERA permission in the native manifest) | L | none (network call to world.openfoodfacts.org; CameraX + ML Kit barcode) |
| ML36 | app.js:2326-2372, 2476-2481 | **Halal check** on the scanned product: note "Halal" / "Halal: looks fine" / "Halal: check" / "Not halal" with the reasoning text (pork, gelatine, alcohol, carmine, blood; doubtful E-numbers, rennet, flavourings; vegetarian label logic) | nothing | M | port the two regex tables app.js:2328-2350 |
| ML37 | app.js:2547-2562, 2844-2849 | Logging rules: each add shows toast "Added X · N kcal" with **Undo**; delete with Undo; "Same as yesterday" copies all of yesterday's items; a plan meal is logged as "Breakfast: <dishes>" (max 120 chars) and that prefix is what marks the slot done everywhere (`planLogged`, app.js:958) | – | | – |
| ML38 | app.js:2565-2580 | Sheet "Food today": "3 items · 1,240 kcal", list with time of day and delete, "+ Add food" | nothing | S | – |
| ML39 | app.js:1794-1812, 1839-1842 | Sheet **"Nutrients"**: Protein (aim), Fat (max), of which saturates (max), Carbs (about), of which sugar (max), Salt (max) each "v / ref g" with bar and over state; note about items without details; "What are these daily amounts?" explanation (EU reference intakes scaled to your kcal target) | nothing | M | per-dish nutrients (ML30) |
| ML40 | app.js:345-346 | Synced state `foods` and `meals` | not imported (Store.kt:75-95) | S | none |

## 5. Care tab

Old: `app.js:3174-3363` (view, products), `3768-3780` (sheets), `care.js`, `care-products.js`; actions `app.js:2925-2942` and the `stock-*`/`dm-*` actions in ACTIONS. New: `ui/Care.kt` (81 lines), `data/Care.kt`.

### 5.1 Structure and behaviour
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| C1 | app.js:3225-3256 | Title "Care"; subtitle "Morning shift today · timed around it" or "Your routines, timed around your shifts"; **5 tabs: Skin, Teeth, Hair, Home, Products** (segmented control, deep link `#/care/<tab>`) | Care.kt(ui):43 header "Care / n of m routines done today." + one bar; **no tabs**: every routine of the day in one long list of fully expanded panels | M | `kind` is already exported (export-native.js:36) but uses care.js `kindOf` (Skin/Hair/Beard/Teeth/Home labels), not the tab grouping `CARE_KIND` (app.js:3224: teeth/whiten → teeth; hair/beard → hair; laundry, bathroom, kitchen, floors, monthly → cleaning; rest → skin). Port that rule or export it |
| C2 | app.js:3250-3254 | Each routine tab: section **"Today"** with "n of m done" and tick rows (time, title, sub, chevron); empty text "Nothing for hair today." (+ " Laundry and cleaning are on the weekend." on Home); section **"Other days"** listing every other routine of that kind (not tickable, opens its sheet) sorted by time of day | Only today's routines are shown; routines of other days/shifts cannot be viewed at all (data/Care.kt `all` is private, :15) | S–M | none (all routines are already in content.json) |
| C3 | app.js:3771-3780 | Tapping a routine opens a **sheet**: "03:15 · sub", the steps as a tick list, the routine's **note** box (e.g. "No heavy night cream: …", care.js `note`), button "Done" / "Mark as not done" | No sheet; steps are always printed inline as "1. Name" + text (Care.kt(ui):73-76) | S | **`note` is not exported** (export-native.js:36 takes at/title/sub/kind/steps/products only) → add `note` |
| C4 | app.js:3178-3193, 3195-3203, 2936-2942 | **Steps tick one by one** (bitmask in log field `cs:<routine>`); the routine becomes done when all steps are ticked; ticking the routine ticks every step; row shows "2/4" | Only the whole routine can be ticked (Care.kt(ui):63); no per-step state | M | none |
| C5 | app.js:3177, 3189 | Care done is stored as log field **`care:<id>` = 1** | Stored as **`rt:care:<id>`** (Care.kt(ui):63, Routine.kt:34,41). Different key ⇒ ticks imported from the account do not show as done, and when two-way sync arrives the two apps will not see each other's care ticks | S (rename) | none |
| C6 | app.js:3192 | Toasts: "<Routine>: done", "All done for today", and 1.6 s later "Running low: <products>" | none | S | none |
| C7 | app.js:3141-3172, 3919-3935 (shift sheet, see R-section) | Shift is **per week** (`hprofile["shift|<Monday>"]` = morning/evening/off), **alternates automatically** every week from the last week you set, applies only on your **work days** (`shiftDays`, default Mon–Fri, editable), weekends follow dow rules only when not a work day | data/Care.kt:23-24: **one global shift** in `cfg.shift`, default "off", chosen with three chips on the Care screen (Care.kt(ui):45-58, labels "Morning shift / Evening shift / Days off", note "Saturday and Sunday always count as days off."); never alternates; Sat/Sun are hard-coded off (data/Care.kt:30-31) even if they are work days; `hprofile.shift|…` from the account is not imported (Store.kt:77-80) | M | none (import `hprofile` shift keys + shiftDays) |
| C8 | care.js forDay (shift checked first, then dow) | On a shift day that is a Saturday/Sunday work day the shift list is used | data/Care.kt:29-35 checks Sat/Sun first | S | none |
| C9 | app.js:3204-3221, 3768-3770 | "Self-care & home" card / sheet (n of m done, "Morning shift · timed around it" / "Weekend: deeper care, laundry and cleaning" / "Day off") — used by Today's care plant sheet | nothing equivalent (the Care tab itself plays this role) | S | none |
| C10 | app.js:3217 | Kind label chip next to the title (Skin / Hair / Beard / Teeth / Home) | not shown | S | exported `kind` exists |
| C11 | export | Products of a routine are not listed in the old routine view at all (only in Products) | Care.kt(ui):77 prints "You use: a, b, c" under each routine (extra; names only) | – | – |

### 5.2 Products tab (stock and the "dm list") — entirely missing
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| C12 | app.js:3309-3325 | Empty state card "What you own — Add your products once. Each time you tick a routine done, Mizan takes what it uses off the pack, so you see how much is left and what to buy." with buttons **"Add all N from your dm orders"** and "Pick products one by one" | nothing | L (whole feature C12–C19) | **Export `PF_PRODUCTS`** (care-products.js: id → name, brand, size, unit, perUse, kind) and **`PF_PRODUCT_USES`** by product id (the current export only gives product *names* per routine) |
| C13 | app.js:3320-3324, 3281-3288 | Product list: count + "+ Add product"; section **"Running low"**; groups "Skin & teeth", "Hair & beard", "Laundry & cleaning"; each row: name, bar, "120 ml of 150 ml · about 80 uses left" (warn colour when low) | nothing | | |
| C14 | app.js:3262-3275 | Rules: ticking a routine done subtracts `perUse` from each product it uses, un-ticking gives it back; **low** = empty, or < 15 % left, or fewer than 3 uses left | nothing | | |
| C15 | app.js:3296-3308, 3290-3295 | **"dm list"** card (shopping list): everything low + items added by hand; checkbox "Bought … refill to a full pack"; "Copy list" (clipboard); row text "x left" / "not in your products yet" / "· added by you"; empty text "Nothing to buy. Products that run low show up here by themselves…" | nothing | | |
| C16 | app.js:3326-3345 | Sheet "Add a product": search box ("Search: shampoo, Balea, WC…"), chips per group from the catalogue, and "Something else" form: Name, Pack size, Unit (ml/g/pcs/washes/uses), Used each time, Section | nothing | | |
| C17 | app.js:3346-3363 | Product sheet: "Brand · pack 150 ml · about 1.5 ml each use"; − / + stepper (step = size/20 for ml/g), "left · about N uses"; "Used in: <routines>. Ticking one done takes about X off." or "Not in a routine: change the amount here when you use it."; **"New pack (full again)"**, "Put on the dm list"/"Take off the dm list", "Mark as empty", "I don't use this any more" | nothing | | |
| C18 | app.js:343-344 | State `stock` and `careshop` are synced | `importCloud` ignores `stock`/`careshop` (Store.kt:75-95) | S | none |

## 6. Routine tab ("My day")

Old: `app.js:3389-3403` (times), `3532-3689` (`dayTimeline`), `3690-3730` (view), `3731-3766` (prayer + wake/sleep sheets), `prayer.js`, shift data `app.js:3141-3155`. New: `ui/Routine.kt` (77 lines), fixed meal times in `data/Content.kt:111`.

### 6.1 Screen
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| R1 | app.js:3714-3715 | Title **"Routine"**; subtitle "Morning shift: wake 03:00, sleep 20:30 · 6 of 19 done · outside 4°, cloudy · room 21.5°, 48% humidity" or "Day off: wake 07:00, sleep 22:00 · …" | Routine.kt:53 title "Your day", subtitle "Tuesday 22 December. 6 of 12 done."; plus an extra "My day" % panel (Routine.kt:54-60) the old screen does not have | S | none |
| R2 | app.js:3716-3719 | **Preview chips "This day / Off / Early / Late"**: show how another kind of day would go (read-only, dots instead of ticks), with text "How an early-shift day goes. Tap "This day" to tick things off." + link "Set my shifts" | nothing | M | none |
| R3 | app.js:3720-3724 | **Day navigator** (‹ prev, Today/date, next ›, "Back to today"); future days allowed | Today only (Routine.kt:49) | S | none |
| R4 | app.js:3725, 3728 | Row "Add **prayer times** to your day" (until set up) and button "Prayer times · <place>" | nothing | see R20 | |
| R5 | app.js:3727, 3759-3766 | Button "Wake & sleep time on days off" → sheet "Wake & sleep" (Wake up, Sleep time inputs; default 07:00 / 22:00; saved in `hprofile.wake`/`.sleepAt`) | Wake is fixed 07:00 and wind-down fixed 22:30 (Routine.kt:30,37); not editable | S | none |
| R6 | app.js:3729 | Footnote "Shift days use the shift's own times. 7–9 hours of sleep is the target…" | none | S | none |
| R7 | app.js:3696-3711 | Row layout: tick/dot, **time**, title, sub; the next item not yet done (within 30 min of now or later) is highlighted with a **"Next"** badge; done rows dimmed | Routine.kt:61-75: time + tick + title/sub; no "Next" highlight (Today's My day line does compute a next item, Today.kt:123, but simply the first undone one regardless of the clock) | S | none |
| R8 | app.js:3705-3709 | A care routine row shows "2/4" and **unfolds in place** into its step tick list with link "Notes & details" | plain tick row | M (with C4) | none |
| R9 | app.js:3701, 3708 | **Meal rows log the meal** (adds the plan meal to the food log with kcal/protein/nutrients; shows "Logged"; cannot be un-ticked from here, only removed in the food log) | Meal rows toggle a flag `rt:meal:<slot>` (Routine.kt:66) — no food log exists | L (food log) | – |
| R10 | app.js:3702 | Workout row: tick is a link to Today's workout; done only when a workout was really saved that day | Routine.kt:33,66: "Workout" row can be **ticked by hand** (key `workout`) without doing a workout; and it sets the same flag `Training.finish` sets (Training.kt:90) while `didWorkout` reads `w:<day>` — so Routine may say done while Today says not done | S | none |

### 6.2 What is on the timeline (old `dayTimeline`) vs new `routine()`
| # | Where (old) | Old item / rule | New | Size | Data |
|---|---|---|---|---|---|
| R11 | app.js:3398-3403 | Day frame depends on the shift: morning shift wake 03:00 / sleep 20:30; evening shift 09:15 / 01:00; day off = your own wake/sleep (default 07:00 / 22:00). Times after midnight sort at the end of the day | Fixed 07:00 wake; plain string sort of "HH:MM" (Routine.kt:38), so a 00:30 item (e.g. care `e-pm` at 00:30) sorts **first** in the day | M | none |
| R12 | app.js:3538 | "Wake up" — "A big glass of water, open the curtains: daylight sets your body clock." | "Wake up" — "A big glass of water, open the curtains" (Routine.kt:30) | S | none |
| R13 | app.js:3540-3550 | Care routines at their own clock time, or for named times: Morning = wake+10 (+0 teeth, +25 skin, +35 hair), Late morning = wake+210, Midday = wake+330, Afternoon = wake+480, Evening = sleep−120, Bedtime = sleep−25; fixed slots on days off for whiten (wake+210), sun-hair (wake+150), sun-beard (wake+540), monthly (wake+570); m-teeth = wake+5; teeth-night on evening shift = sleep−20 | Routine.kt:34 uses the raw `at` string as the time: routines whose `at` is "Morning", "Midday", "Afternoon", "Evening", "Bedtime" (most day-off and weekend routines) show **the word instead of a clock time** and sort after all "HH:MM" items (letters sort after digits) | M | none |
| R14 | app.js:3551 | Day off: "Shower" — "Balea med Duschgel; finish with 30 s cool water to wake up." (wake+20) | missing | S | none |
| R15 | app.js:3553-3562 | Shift days: "Leave for work" (20/30 min before shift, with packing list text), the shift block ("Morning shift — 04:00–16:30 (with travel) · break 09:30–10:00: eat from your lunchbox, drink water." — info, not tickable), morning shift "Get tomorrow ready" (sleep−60), evening shift "Cook a double portion" (11:00, re-timed by R19) and "Pack your bag" (12:25) | missing | M | none (shift constants app.js:3141-3155 must be ported) |
| R16 | app.js:3572-3596 | Meals: time from the shift (`SHIFTS[sh].at`: morning 03:30 / 09:30 / 16:45 / 18:30, evening 09:30 / 12:15 / 18:30 / 00:15) or on days off Breakfast = wake+60, Lunch = wake+330, Snack = wake+570, Dinner = sleep−180; sub "text · kcal" | Fixed Breakfast 08:00, Lunch 13:00, Snack 16:30, Dinner 19:30 (Content.kt:111) — coincide with the old day-off defaults only for breakfast (07:00+60); old lunch 12:30, snack 16:30, dinner 19:00 | S–M | none |
| R17 | app.js:3581-3593 | **"Start cooking <meal>"** step placed before each home-cooked meal by the longest recipe time of that meal (10–60 min): "About 25 min for <dishes>. The recipe is under Meal."; recipes over 60 min become "Warm up <meal>" 15 min before ("…takes about 3 hours, so cook it the day before and warm it now."); not for packed meals, snacks, the 03:30 breakfast, or the evening-shift lunch; breakfast moves later if cooking would start before wake+5 | missing | M | recipe time is exported (`dishes[id].time`); "pack" flags need the shift port |
| R18 | app.js:3567-3569, 3629, 3622-3628 | Workout: "Workout · <routine name>" — "N exercises, about 35 min, before breakfast. Drink water first." placed **before breakfast** (day off wake+20, evening shift wake+10) or at 16:45 on a morning shift; on a rest day an info row "Rest day: no workout — Next workout: Thursday, about 35 min. Your walk today helps you recover." | "Workout" at fixed **18:00**, sub = ladder names (Routine.kt:33); nothing on rest days | S–M | none |
| R19 | app.js:3597-3621, 3654-3688 | Collision rules: nothing else during the 35-min workout; nothing during cooking (moved to 20 min after the meal); items closer than 5 min are pushed 15 min apart (meals, prayers, workout, cooking and events stay pinned); cooking always before its meal; evening-shift morning is re-planned (shower, hair, breakfast, walk 10–30 min, teeth, cook lunch 40–60 min before 12:15) | none (plain sort) | M–L | none |
| R20 | app.js:3630-3633, 3516-3525 | **"Walk"** — "30 minutes towards 8,000 steps (after a meal is best for blood sugar)." + weather sentence for that hour ("Outside at 19:30: 4°, light rain, 60% chance of rain. Walk indoors, or outside with a rain jacket."); evening in general, after breakfast on an evening shift | missing | S (without weather) / M | weather: Open-Meteo call, uses the prayer place |
| R21 | app.js:3634-3635 | "Wind down" (sleep−45, or sleep−8 on evening shift) — "Screens away, dim lights, lay out tomorrow's clothes and food." (+ room temperature hint) and **"Sleep"** — "Lights out. 9h 00m until you wake." | "Wind down" 22:30 — "Screens off, lights low" (Routine.kt:37); no Sleep row | S | none |
| R22 | life.js:135-136 | Calendar events (info rows "09:00 to 10:00 · from your calendar"); habits at their time or wake+90+20·i min — "Your habit" | Routine.kt:35-36: events "Until 10:00 · from your calendar"; habits at their time or 10:00 + 20 min steps — equivalent apart from wording | S | none |
| R23 | app.js:3638-3653, prayer.js | **Prayer times** (Fajr, Dhuhr, Asr, Maghrib, Isha; Friday Dhuhr shows as "Jumu'ah — Friday prayer at the mosque") computed on the phone from lat/lon/date; sub notes "Until sunrise 08:12", "before you wake: set an alarm", "during your shift: pray in your break", else "<Name> time starts"; tickable (`rt:pray:<k>`) | nothing | M–L | port `prayer.js` (87 lines: methods, city list, calculation). Not content.json material except the city list `PF_PRAYER.CITIES` and `METHODS` |
| R24 | app.js:3737-3753 | Sheet "Prayer times": today's six times for the place, "Use my location", "Or pick a city", "Calculation" method, "Asr" (Hanafi (later) / Shafi'i, Maliki, Hanbali), "Check against your local mosque's timetable…", Save, "Hide prayer times"/"Show prayer times" | nothing | M | as R23 |
| R25 | app.js:3691 | Done rule per item: care → `care:<id>`; meal → a logged meal named "<Slot>: …"; workout → a saved workout that day; everything else → `rt:<key>` | everything → `rt:<key>` (Routine.kt:41) | – | see C5, R9, R10 |
| R26 | app.js:3379 | "My day" count excludes info rows (work block, rest-day note, events) | Routine.kt:44-45 excludes only events (it has no other info rows) | – | – |
| R27 | app.js:3404-3480 | Room thermometer (SwitchBot meter over Bluetooth): reading in the Routine subtitle, Today header, wind-down hint; sheet "Room thermometer" (Find my meter / Read now / pick from meters nearby / advice lines / "Stop using this meter") | nothing | L | none |
| R28 | app.js:3482-3514, 3528-3531 | Weather outside (Open-Meteo) in Routine subtitle and Today header ("Outside 4°, cloudy · Room 21.5°, 48% humidity") | nothing | M | none |

## 7. Daily log / Track (`#/track`) — body, food and "Steps & sleep" tabs, charts, history sheets

Old: `app.js:1558-2811` (data model, view, cards, sheets) + actions `app.js:2813-3006`. **New: nothing.** There is no Daily log screen, no day navigation for logs, no body tab, no trends. The only pieces of this the new app has are the four Today tiles with a plain number dialog for *today only* (Today.kt:173-218) and three goals in Profile.

The new `Store` can already hold every field (the log is a generic `"day|field" -> Float` map, Store.kt:22,113-123) and `importCloud` already brings the whole `hlog` in (Store.kt:82), so imported weight/measurement/body-fat history is on the phone but invisible.

### 7.1 Screen frame
| # | Where (old) | Old app | New | Size | Data |
|---|---|---|---|---|---|
| T1 | app.js:1723-1760 | Screen "Daily log": back link "‹ Today"; **day navigator** card (‹ prev, "Today"/"Wed 16 Dec" + "Back to today" link, next › disabled on today); callout "Set your targets — Add your age, height and goal weight, and Mizan works out a daily calorie and protein target for you." + "Set up targets" (only until sex/age/height are set); 3-tab segmented control **Food / Body / Steps & sleep**; row "Targets & body profile" with sub "2,150 kcal a day · goal 85.0 kg"; footnote about Mifflin–St Jeor / learned target + "Check with a doctor before big changes…" | nothing | M | none |
| T2 | app.js:1088 | Reached from Today via "Daily log" link and "Trends" link in the "Today at a glance" heading | Today.kt has no such heading/links | S | none |
| T3 | app.js:2585, 2181-2200 | Every log editor has a **Date** field (max today), so any past day can be edited; after save the sheet returns to the Trends list if opened from there | NumberDialog edits today only (Today.kt:212-218) | S–M | none |

### 7.2 Targets engine (drives Food ring, protein, nutrients, garden "Food" plant, routine top-ups)
| # | Where (old) | Old app | New | Size | Data |
|---|---|---|---|---|---|
| T4 | app.js:1697-1718 | `targets(day)`: needs sex, age, height and a weight (7-day average or latest). BMR = Mifflin–St Jeor; × activity (default 1.375); adaptive TDEE (T5); losing if goalWeight < weight − 0.2; rate default 0.5 kg/week; kcal = max(floor, tdee − rate×7700/7) rounded to 10; floor 1,500 (male) / 1,200 (female); protein = 1.6 g × (goal weight or weight) | nothing: no calorie target exists. Food panel on Today compares eaten plan kcal with the plan's own total (Today.kt:161) | M | none |
| T5 | app.js:1683-1696, 1705-1707 | Adaptive TDEE: last 21 days, needs ≥10 days with ≥800 kcal logged and ≥6 weigh-ins spanning ≥10 days; tdee = avg intake − slope×7700; clamped to ±25 % of formula; 10–13 days count half | nothing | M | none |
| T6 | app.js:2789-2811, 2780-2788 | Sheet **"Targets & body profile"**: Sex (for the formula), Age (14–100), Height cm (100–250), Goal weight kg (30–300), "Activity outside logged workouts" (5 options app.js:1598-1604), "How fast to lose" (0.25/0.5/0.75/1 kg a week, app.js:1605), note "Losing about 0.5–1% … never goes below 1,500 kcal (men) or 1,200 kcal (women).", box "Learn my real burn from my logs" checkbox with explanation of current numbers, "Daily goals": Steps (1000–50000 step 500), Sleep (h, 4–12 step 0.5), Water (L, 0.5–6 step 0.25) | Profile.kt:66-72: four separate rows Water / Steps / Sleep / Goal weight only. No sex, age, height, activity, rate, adaptive toggle | M | none |
| T7 | app.js:1660-1677 | `avg7` (mean of weigh-ins in 7 days) and `weeklyRate` (least-squares slope over 28 days, needs ≥3 weigh-ins over ≥7 days) | nothing (Store.lastWeight only, Store.kt:162) | S | none |

### 7.3 Food tab (also shown on Meal → Food, see section 4)
| # | Where (old) | Old app | New | Size | Data |
|---|---|---|---|---|---|
| T8 | app.js:1851-1876 | Food card: ring with % of target, "1,240 kcal", "of 2,150 · 910 left" / "N over" (warn colour) / "No target yet · Set your target"; four macro tiles Protein, Fat, Sugar, Salt each "v/max g" with bar, over-limit state (app.js:1814-1823); "All nutrients" link; buttons **"+ Add food"** and **"Scan"**; "Same as yesterday · N items, X kcal" button when today is empty and yesterday has food (app.js:1845-1850); list of logged items (name, kcal · protein · fat/carbs/sugar/salt line) each with delete; empty text "No food logged today yet." | nothing | L (with the add-food sheet) | see 4 |
| T9 | app.js:3950-3972 (planCard) | Under the food card: the day's plan card (read in section 4) | – | – | – |

### 7.4 Body tab
| # | Where (old) | Old app | New | Size | Data |
|---|---|---|---|---|---|
| T10 | app.js:1878-1908 | **Weight card**: "Trends" + "Log weight"/"Edit" buttons; big value "92.4 kg today" or "– Not weighed today"; facts "7-day average 92.1 kg", "7.4 kg to goal"/"Goal reached"; trend sentence: "Weigh in on 3 or more days across a week to see your trend." / "Holding steady this month." / "Losing about 0.42 kg a week (last 4 weeks). At this rate you reach your goal around March 2027." | Today weight tile only (Today.kt:176-184): value + "x kg to goal"/"Logged today"/"Last logged" | M | none |
| T11 | app.js:2087-2134, 2137-2169 | **30-day weight chart**: dots = weigh-ins, line = 7-day average, dashed goal line with "Goal 85.0" (shown when within 3 kg of range), 3 y-ticks, x labels first date / "Today", legend, tap/drag crosshair with tooltip "Wed 16 Dec · 92.4 kg · avg 92.1", "Show as table" (Date / Weight / 7-day avg); placeholder texts "Your 30-day chart appears after two weigh-ins." / "One more weigh-in and your 30-day chart appears here." | nothing | M | none |
| T12 | app.js:1938-1967 | **"Body fat & muscle" card** (smart scale): sub "Latest · change since first reading (16 Nov)"; tiles Body fat %, Fat mass kg (computed = weight × bf%), Muscle mass kg, Visceral fat, plus any of BMI, Fat-free weight, Subcutaneous fat, Body water, Skeletal muscle, Bone mass, Protein, BMR, Metabolic age that have values; each with +/− change coloured good/bad; chart (T13); advice text incl. visceral > 12 note; empty text "Log body fat %, muscle mass and visceral fat from your smart scale…"; buttons Trends / Log | nothing | M | none |
| T13 | app.js:1969-1987 | Body-fat chart (≥2 readings) with muscle mass as second line, date labels, legend | nothing | S–M | none |
| T14 | app.js:2658-2682 | Sheet **"Body fat & muscle"**: Date; Weight, Body fat, Muscle mass, Visceral fat with limits (app.js:1577-1581) and grey "last value" placeholders; collapsible "More from the scale" with 9 more fields (app.js:1583-1593); Save; "See all dates" | nothing | M | none |
| T15 | app.js:2638-2653 | Sheet "Body fat & muscle trends": chart + list of every reading date with chips, tap to edit, "+ Add for another date" | nothing | S | none |
| T16 | app.js:2684-2761 | **"Share to Mizan"**: share a scale app's report image to the Android app; text is read on the phone and the body sheet opens prefilled ("Read from the report you shared. Check the numbers…"); "Numbers wrong or missing? Copy what the app read" | nothing (no share target in the native manifest — not verified line by line; no code for it in `data/` or `ui/`) | L (OCR via ML Kit + parser port) | none |
| T17 | app.js:2068-2084, 2001-2020 | **Measurements card**: body figure in the middle, 6 tiles left (Neck, L-Bicep, Chest, Abdomen, L-Thigh, L-Calf) and 6 right (Shoulders, R-Bicep, Waist, Hip, R-Thigh, R-Calf), each "value cm" + change since first entry (green when smaller); forearm tiles appear once used; selected tile highlights a band on the figure; texts "Latest, and change since your first entry. Tap one to update it." / "Measure every week or two, same time of day. Waist keeps going down…"; buttons Trends / Log | nothing | M–L | none |
| T18 | app.js:2022-2039 | **Waist–hip ratio** box (needs waist + hips): value, Healthy/Raised/High (men 0.90/1.00, women 0.80/0.85), 3-colour bar with marker, "Waist ÷ hip. For men, under 0.90 is the healthy range (WHO). Waist-to-height: 0.52, aim for under 0.50." | nothing | S | none |
| T19 | app.js:2048-2066 | Sheet for **one measurement**: big number, ruler slider ±20 cm in 0.1 steps, "Exact (cm)" field, Date, per-part hint (app.js:2042-2045), "Last time: 96.0 cm on …", Confirm, "Remove this entry"; default start values app.js:2046 | nothing | M | none |
| T20 | app.js:2764-2777 | Sheet "Measurements" (all 14 fields app.js:1567-1574 on one date, placeholders = last values, how-to-measure paragraph, Save, "See all dates") | nothing | S–M | none |
| T21 | app.js:2622-2635 | Sheet "Measurement trends": every date newest first with chips ("Waist 96.0"), tap to edit, "+ Add for another date" | nothing | S | none |

### 7.5 "Steps & sleep" tab and Trends
| # | Where (old) | Old app | New | Size | Data |
|---|---|---|---|---|---|
| T22 | app.js:1910-1935 | Three tiles Steps / Sleep / Water ("value", "of goal", thin bar), buttons "+ Glass of water" and "Trends" | Today tiles only | S | none |
| T23 | app.js:2203-2248 | Sheet **"Trends"**: tabs Weight / Steps / Sleep / Water; facts "7-day average", "30-day average", "Goal X met on N of M logged days" (weight: 7-day avg, 30-day change, to goal, "Weighed N of 30 days"); 30-day **bar chart** with dashed goal line (weight uses the line chart); note "Tap a day to add or change it. Sleep counts on the day you woke up."; list of the last 30 days (value green when goal met, "watch" chip when the value came from Health Connect, "Not logged"), each opens the editor for that date; "+ An older date" | nothing | M | none |
| T24 | app.js:2185-2191 | Editors: Steps (step 100, hint "Copy the total from your phone's health app or your watch."), Water in ml (step 50, hint "A glass is about 250 ml, a bottle 500 ml."), Weight (30–350 kg, prefilled with the last weight, hint "Weigh yourself in the morning…the 7-day average shows the real trend."); each with "Remove this entry" and "See all days" | NumberDialog (Today.kt:423-448): no hints, no remove button (empty field = remove), weight max 300 (old 350), weight field not prefilled with last weight when today is empty (Today.kt:214 passes today's value only) | S | none |
| T25 | app.js:2599-2612 | **Sleep sheet**: separate Hours (0–16) and Minutes (0–59) fields, text "How long you slept the night before today, counted on the day you woke up.", link to Health Connect when nothing came from the watch | One decimal "hours" field, 0–24 (Today.kt:216) — 7 h 30 min must be typed as 7.5 | S | none |

## 9. More tab and the planner screens

Old: `life.js` (whole file). New: `ui/More.kt`. This is the area closest to parity; data keys are identical (`j:`, `ev:`, `hab:`, `g:`, `b:`, `m:`, `v:`, `n:`, `r:`, `areas`, `cfg.budget`). Gaps below are all the differences I found.

| # | Where (old) | Old app | New app | Size | Data needed |
|---|---|---|---|---|---|
| M1 | life.js:44-45 | More subtitle "Journal, goals, books, money, notes and settings" | More.kt:131 "Journal, goals, books, money and notes" | S | none |
| M2 | life.js:49 | Calendar row sub (no events): "Appointments and plans, shown in your Routine" | More.kt:135 "Appointments and plans" | S | none |
| M3 | life.js:50 | My habits row sub: "N of your own in My day" / "Add your own, like reading or calling family"; opens a **sheet** (life.js:122-131) with intro text "Workout, food, water, steps, sleep and care are already tracked. Add anything else you want to do every day.", status notes ("X added. It is in My day from today.", "Habit removed.", "Give the habit a name first.") | More.kt:136 "N habit(s) of your own" / "Add your own, like reading"; a full **screen** (More.kt:252-270) with tick rows (extra vs old), no intro text, no status notes; sub "Any time"/"At 08:00" (old: "any time"/"at 08:00") | S | none |
| M4 | life.js:65 | Profile row sub when no name: "Training, targets, appearance, data" | More.kt:150 "Your name, goals, appearance, data" | S | none |
| M5 | life.js:55-61 icons | Library = sprout, Money = chart, Vision = star, Notes = edit, Breathe = cloud | Material icons MenuBook, Savings, StarBorder, StickyNote2, Air (More.kt:140-147) – different glyphs, not a functional gap | S | none |
| M6 | life.js:90-91 | Journal: **month mood calendar** card (title "December 2026", M T W T F S S grid, each day button coloured by its mood, selected day outlined, future days disabled, tap = jump to that day) | nothing (More.kt:157-213 has only prev/next arrows and "Recent entries") | M | none |
| M7 | life.js:92 | Recent entries sub-line: first 60 chars of text, else first good thing, else mood name | More.kt:208: text first line, else mood name (good things ignored); entries list (More.kt:164) only counts entries with mood or text, old `jHas` (life.js:15) also counts entries that only have good things | S | none |
| M8 | life.js:17-21, 85 | Journal entry with only energy set is kept; entry deleted from the map when it becomes empty; text saved debounced 500 ms | More.kt:163 `save()` always writes the object (never deletes an empty `j:` entry); every keystroke writes SharedPreferences (Store.kt:144-149) | S | none |
| M9 | life.js:423 | Tapping a mood shows toast "Feeling good: noted" and pops the face | No toast (Today.kt:135, More.kt:181). The new app has **no toast/snackbar at all** anywhere (old app confirms nearly every action with a toast, many with Undo) | M (app-wide snackbar helper) | none |
| M10 | life.js:34 | Today mood card link reads "Today's entry" once the journal has text/good things, else "Write a few lines" | Today.kt:300 always "Write a few lines" | S | none |
| M11 | life.js:100,104 | Calendar rows: start time in a time column, title, "until HH:MM"; subtitle ends "They show in your Routine at their time." | More.kt:230 title + "09:00 to 10:00", no time column; subtitle lacks the Routine sentence (More.kt:225) | S | none |
| M12 | life.js:429 | Event validation also: "Pick a day, a start and an end time." | More.kt:243 only name + end-before-start | S | none |
| M13 | life.js:372-406 | Toasts after every planner action: "Goal added", "Goal removed", "Book added", "Finished. Well done.", "Started", "Book removed", "Entry added", "Entry deleted", "Limit saved", "Card added", "Card removed", "Note deleted", "Event saved/added/deleted" | none | S (after M9) | none |
| M14 | life.js:375 | Goal counter clamps 0 … target × 10 | More.kt:306 no upper limit; More.kt:303 reads value/target as Int (old allows any number up to 100000, same in practice) | S | none |
| M15 | life.js:186 | Goal date "By 3 Mar 2027 · Area" | More.kt:296 same idea via `niceDate` (format not verified against Kit.kt) | – | none |
| M16 | life.js:247 | Money entry day cannot be in the future (`max=today`); validation "Pick a day." | More.kt:400 any date | S | none |
| M17 | life.js:237 | Money figures are large numerals (`num-lg`) | titleMedium (More.kt:377) – smaller | S | none |
| M18 | life.js:261-272, 397-402 | **Vision board pictures**: card = picture (or blank tone block) + caption; add sheet has "Picture (optional)" file input, "The picture is made smaller before it is saved." (max 420 px, JPEG 0.7, stored as data URL in `v:<id>.img`); subtitle "Pictures and words for the year you want."; empty text "An empty board. Add a photo or a few words…" | Text-only cards with a tone stripe (More.kt:412-435); subtitle "Words for the year you want."; imported cards that have `img` show no picture | M | none (image picker + decode of the data URL already in synced data) |
| M19 | life.js:278-290 | Notes: one page = "New note" button, the open note's editor card (title placeholder "Untitled", body placeholder "Write here. Saved as you type."), then "All notes" list below (only when >1), newest first, current marked | More.kt:440-458: list page and a separate editor page with header "Note / Saved as you type." – different structure, same data | S | none |
| M20 | life.js:299,304 | Sunday reset "Average mood" = **rounded** average, "No entries" when none; tile label "Your habits done, last 7 days"; "Saved as you type." under the three inputs | More.kt:480 uses `.toInt()` (truncates, so 2.6 shows "Okay" where old shows "Good"), "–" when none; label "Habits done, 7 days"; no "Saved as you type." | S | none |
| M21 | life.js:324-325 | Life areas: coloured dot before each label; under each slider "Goals: <titles of goals tied to this area>"; footer "Tie a goal to an area when you add a goal." (link to Goals) | More.kt:508-511 plain label + slider only | S | none |
| M22 | life.js:139, app.js:1066 | The first 3 habits each get their own **plant in the Today garden** (label = first word, max 8 chars) | Today.kt:111-118 has only the 6 fixed plants | S | none |
| M23 | life.js:142-154, 346-363 | One-time import from the old separate planner page (`mizan_planner_v1` in localStorage) | n/a on Android native (not needed) | – | – |

## 10. Profile and settings (`app.js:1482-1543` vs `ui/Profile.kt`)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| P1 | app.js:1492-1496 | Account card on top: avatar initial, name or "Add your name", live sync line ("Synced 2 min ago", "Offline: changes are saved on this device", "Not signed in · back up & sync") | "Name" row and a separate "Sign in / email" row | S | – |
| P2 | app.js:1470-1480 | Account sheet: Name (40 chars), **Email** ("never uploaded"), Back up & sync card | name only (24 chars); no local email | S | – |
| P3 | app.js:1500 | Row **Routine** (current name) → routine sheet (E26/E27) | on Exercise tab only | S | – |
| P4 | app.js:1501, 5023-5029 | Row **Training days** ("Tue, Thu, Sat") → sheet; refuses to remove the last day ("Keep at least one training day") | toggles on Exercise tab; all days can be switched off | S | – |
| P5 | app.js:1502, 5015-5021 | Row **Rest timer** (30 s…3 min, default 90) | nothing (fixed 60 s) | S | – |
| P6 | app.js:1503 | Row **Room thermometer** (SwitchBot) | nothing | L | – |
| P7 | app.js:1504-1505 | **Warm-up** switch | nothing | S (with W2) | – |
| P8 | app.js:1506-1507 | **Voice coach** switch | nothing | S (with W10) | – |
| P9 | app.js:1508-1509 | **Reminder** row + switch ("Daily at 18:00") | nothing (N1) | M | – |
| P10 | app.js:1514 | **Calorie target** row ("2,150 kcal · losing 1 kg a week") → targets sheet | nothing (T4, T6) | M | – |
| P11 | app.js:1515 | **Goals** summary row ("85.0 kg · 9,000 steps · 7h 30m · 2.5 L") | four separate rows; limits differ: goal weight 30–300 (same), steps 1000–50000, sleep 4–12, water 0.5–6 (same ranges); no step increments | – | – |
| P12 | app.js:1516-1517 | **Meal plan reminder** row + switch (default ON, Fridays 18:00) | nothing (N2) | M | – |
| P13 | app.js:1518-1519 | **Water reminder** row + switch, configurable every 1/1.5/2/3/4 h, From, Until, shows the times | Profile.kt:~75: on/off only, fixed every 2 h 09–21 | S | – |
| P14 | app.js:1523-1526 | Theme picker Garden / Graphite / Light / Dark | present (matches) | – | – |
| P15 | app.js:1531 | **Galaxy Watch & Samsung Health** row ("Health Connect · synced …") → health sheet | "Health Connect" toggle row only (H1) | S | – |
| P16 | app.js:1532 | **Home screen widget** row → preview + "Add widget" pin button | nothing | S | – |
| P17 | app.js:1537 | "Install Mizan app" (browser only) | n/a | – | – |
| P18 | app.js:1538 | "Download this device's data from before the reset" (after a synced reset) | nothing | S | – |
| P19 | app.js:1539, 1545-1549 | **Export or import data** sheet: download JSON backup, **Import** (replace, or merge when signed in; error "That file doesn't look like a Mizan backup") | Export only, as **text in a share intent** (Profile.kt:~100), in a different `mizan-native` format the web app cannot import; no import. Large exports may exceed intent limits | M | – |
| P20 | app.js:1540, 1550-1556, 5119-5146 | **Help & privacy** → Help & FAQ, Privacy & Terms | nothing (H-section 14) | S | copy FAQ/privacy text |
| P21 | ACTIONS 'reset' | Confirm "Reset everything?" with "Export a backup first"; keeps theme; reseeds starter foods; reset also propagates to synced devices | Similar confirm; no export link; theme reset to Garden; local only (B5) | S | – |

## 11. Account and sync (`sync.js`, `sync-core.js`, app.js:5186-5266 vs `ui/Account.kt`, `data/Cloud.kt`)
| # | Where (old) | Old app | New app | Size | Data |
|---|---|---|---|---|---|
| A1 | sync.js, save() app.js:393-399 | **Two-way automatic sync** with merge | read-only, manual "Bring my data now" (Cloud.kt) | L | port sync-core merge rules (tools/test-merge.js is a test oracle) |
| A2 | app.js:5236-5268 | Email **magic link** (`pulsefit://login` deep link opens the app and signs in), 6–10 digit code as fallback; creates an account for a new email | code only, `create_user=false` (no sign-up); field takes ≤ 8 digits (old allows 10) | S–M | – |
| A3 | app.js:5673, sync.js:241 | `sync-google` action exists (I found no button that triggers it) | nothing | – | – |
| A4 | app.js:5186-5197 | Status lines (syncing, offline, paused cloud, "Sign in again to sync", "This account can't sync") | error message text after an action only | S | – |
| A5 | accountCard | "Sync now", "Sign out" (with confirm), **"Delete cloud data"** | Sign out without confirm; no delete | S | – |
| A6 | Store.importCloud (new) vs app.js:322-355 | Synced state includes workouts, joined, foods, meals, grocery, stock, careshop, videos, restSeconds, voice, warmup, reminders, hprofile (sex/age/height/activity/rate/dislikes/bread/shifts/wake/sleepAt/prayer), focus routine | importCloud (Store.kt:80-110) takes only name/theme, 4 goals, hlog, life, current, levels, routineId (not `focus:`), trainingDays. Also the old app's "goalPlanSeeded"/shift data are ignored | M | – |

## 12. Notifications and reminders (app.js:5031-5097, 5548-5595, 6106-6189 vs `data/Reminders.kt`)
| # | Old app | New app | Size |
|---|---|---|---|
| N1 | **Workout reminder** on training days at your time (default 18:00, off), skipped once trained; title "Time to train", body "Pushups and Leg Raises today. A few sets is all it takes!" | nothing | M |
| N2 | **Weekly meal-plan reminder** (default on, Fri 18:00), title "Groceries for next week" / "This week's groceries", tap opens the plan; "Add to my calendar" .ics in browser | nothing | S–M |
| N3 | Water: interval 1–4 h, from/until, up to 24 a day, text "1.25 of 2.5 L so far today. Have a glass now." / "Nothing logged yet today. Start with a glass, your goal is 2.5 L." | every 2 h 09–21; same texts minus ", your goal is…"; uses inexact repeating alarm starting next full hour (so times are not 09:00, 11:00…) | S |
| N4 | Three Android channels (workout high, water, mealplan) with vibration | one "water" channel | S |
| N5 | Reminder sheets show permission state, "Send a test notification", "Deliver reminders on time" (exact alarms) | only asks POST_NOTIFICATIONS on enabling; no status, no test | S |
| N6 | Prayer times and routine steps have no notifications in the old app either (checked plannedNotifications) | – | – |
| N7 | Reschedules on every save, 28 days ahead | reschedules water on app start/boot only; MainActivity handles toggle | – |

## 13. Widget, Health Connect, app update, share target, Bluetooth
| # | Where (old) | Old app | New app | Size |
|---|---|---|---|---|
| WG1 | android/…/StreakWidget.java, app.js:5477-5489 | Widget: **day streak** (big), "Done today ✓" / "Today: Pushups + Squats" / "Rest day · streak safe" / "Start today", detail "N kcal left · N steps", "Open Mizan to see today" when stale | "Mizan · My day": "X of Y done", bar, water. No streak/session/kcal/steps; no stale-date handling (refreshes itself every 30 min) | S |
| WG2 | app.js:5503-5516 | Widget sheet with preview, "Add widget" (pin), count of placed widgets | nothing | S |
| H1 | app.js:5311-5385 | Imports the **last 14 days**: steps, sleep (awake stages excluded, counted on wake day, multiple sessions summed), weight, **body fat**, active calories, **workouts**; never overwrites typed values | today only; steps/sleep/weight; overwrites (B1) | M |
| H2 | app.js:5309, 5438-5475 | Progress ring while reading, "Sync now", "Health Connect permissions", "Stop using Health Connect", per-type troubleshooting (sleep/body fat not allowed, Samsung Health steps), auto re-sync if older than 5 min | tap row to connect/disconnect; one status line | M |
| U1 | app.js:877-932, UpdateBridgePlugin.java | In-app update check and install | nothing (needed before stage 8 replaces the main download) | M |
| S1 | ShareBridgePlugin.java, app.js:2684-2761 | "Share to Mizan" smart-scale report image (T16) | nothing | L |
| BT1 | BleBridgePlugin.java, app.js:3404-3480 | SwitchBot room meter (R27) | nothing | L |
| S8 | native/PLAN.md stage 8 | Upgrading from the old APK keeps data in the web view | New app has its own applicationId `io.github.idarkdeveloper.mizan`, separate storage: without sign-in there is **no way to move local data** from the old app (no import of the web backup) | M |

## 14. First run, help, data seeding
| # | Where (old) | Old app | New app | Size |
|---|---|---|---|---|
| F1 | app.js:1628-1640 | Seeds: evening shift week of 23 Nov 2026 (alternating), work days Mon–Fri, dislikes cabbage+tea, dürüm bread | none of these seeded (affects plan, care, routine) | S |
| F2 | app.js:2509-2531 | Seeds ~31 "My foods" (Indian, German everyday, drinks, eating out) | no food log | with ML29 |
| F3 | app.js:3785-3796 | Seeds goal 85 kg, 1 kg/week, Dumbbell Full Body Tue/Thu/Sat, phase step goal | seeds goal weight, days, routine, steps once (uncommitted); no rate | S |
| F4 | app.js:5119-5126 | **FAQ** (6 questions: stages, where to start, streak, log single exercise, data storage, medical) | nothing | S |
| F5 | app.js:5139-5146 | **Privacy & Terms** text | nothing (Health Connect "rationale" intent just opens the app, AndroidManifest.xml) — Play/Health Connect expect a privacy explanation | S |
| F6 | app.js (ACTIONS intro-sheet) | "How Mizan works" tip | nothing | S |

## 15. Priority list: what a daily user notices first
1. **Food logging is gone**: no add food, barcode, quick foods, calorie target or macros (T4, T8, ML28–ML39, TD22–TD24).
2. **The meal plan differs** from the web one (roti vs dürüm, cabbage/tea, shifts) and there is no next week (ML0, ML1, ML7, ML8).
3. **Data does not flow back** and only part is imported; a focus routine, history, foods and stock are lost (A1, A6, E26).
4. **Routine times are wrong**: no shift timing, words instead of times, no cooking steps, walk, sleep or prayer times (B4, R11–R23).
5. **Shift handling**: global, no alternation, meals ignore it (C7, R15, F1).
6. **Workout session**: fixed 60 s rest, no sound/vibration/voice, no warm-up, no photo, can't finish early or add sets, no hold timer (W2, W4, W7–W12).
7. **No history or Progress**: streak means something else, no badges, mastery view, weight chart (E17–E25, TD4, T10–T11).
8. **Health Connect overwrites typed values** and reads only today (B1, H1).
9. **Reminders**: no workout or meal-plan notification (N1, N2).
10. Today: week strip not tappable, plan card not tappable, smaller workout card, no banners (TD7, TD13–TD18).
11. Daily log / body tracking screens missing (section 7).
12. Grocery: no packs, kg rounding, "Have it", item sheet or substitutions (ML20g–ML26).
13. Care: no tabs, per-step ticks, products/stock/dm list (C1–C18).
14. Recipes: unrounded amounts, no cut/cook wording, raw `{cook:…}` text (B3, ML15).
15. Exercise detail: no videos, form cues, "make this current", swap, log sets (E9–E12, E14).
16. Widget shows different things (WG1); no in-app update (U1).
17. No toasts/undo, confirms or sheets; fonts differ (G1–G4).
18. Planner polish: journal mood calendar, vision pictures (M6, M18).

## Data/content still to export from the web app
`cues` per progression · `PF_VIDEOS` + `PF_CLIPS`/mp4 · sketches · `WARMUPS`/`WARMUP_FOR` · `FOCUS_PARTS`/`FOCUS_POOL` · care `note` (and the care tab grouping) · `PF_PRODUCTS` + product ids per routine · recipe `cut`, `PF_CUT`, `PF_COOK` · ingredient pack sizes `ING[id][3]` · per-dish nutrients (`NUT`) · starter food lists · meal-plan generator inputs (`POOLS`, `SEASON`, `GROUPS`, `SWAP`, `ROLE`) or a Kotlin port · shift constants `SHIFTS` · prayer cities/methods · FAQ and privacy text · fonts.

## Not determined
Nothing was run on a device, so visual spacing and runtime behaviour (notification timing, Health Connect, widget) are from code only. Files in `native/` were changing during the audit; re-check B-items and TD17/TD19 against the final commit.
