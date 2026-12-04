# Stack

The idea comes from the article [ratfactor.com/stack](https://ratfactor.com/stack/).

A to-do app for Android that works like a pile of sticky notes. You only ever see the
note on top. Finish it, crumple it up and throw it onto the done pile; anything urgent gets stuck on top.
Projects live in a separate cardboard box, where only the top one shows.

| Desk | Writing a note | Spread out | Project box | Done pile |
|---|---|---|---|---|
| ![](screenshots/1-desk.png) | ![](screenshots/2-write.png) | ![](screenshots/3-fan.png) | ![](screenshots/4-projects.png) | ![](screenshots/5-done.png) |

The screenshots are rendered by the UI tests (`StackUiTest`) on a 390×844dp phone, the
same frame as the design.

## Handling the stack

Every gesture has a visible button too, so nothing depends on knowing it.

| Gesture | Does |
|---|---|
| Tap the pad | Write a note, then **Stick on top** or **Tuck under** the whole stack. Notes have no length limit; long ones are written smaller |
| Tap **Voice** (next to the pad) | Dictate a new note: it opens and starts listening straight away, like the mic widget |
| Tap a note (top task, a note in **Spread out**, or the top project) | Edit it in place; it keeps its position. Saving it empty asks whether to throw it away |
| Drag the top note | It crumples up the further you pull it; bring it back and it smooths out again |
| Let go of it far out, or throw it (any direction) | Done: it balls up, flies off and lands on the done pile (Undo in the snackbar). The **Done** button does the same |
| Hold the top note | Lift it into the spread-out stack and drop it anywhere |
| Hold a note in **Spread out**, or grab its handle | Drag to reorder; drop on **Done** or **Throw away** |
| Hold **Hold to open the box** for 0.7 s | Open the project box to reorder projects |
| Tap the done pile | Search finished notes, copy one back onto the stack, or delete one for good (asks first). Each note there is smoothed out again, with the creases it got when it was crumpled |
| Tap the mic on a note you're writing | Dictate it: the words appear on the note as you say them. Tap again to stop |

TalkBack users get the same actions as custom accessibility actions on each note
(Move up, Move down, Move to top, Done, Throw away), and the box opens with a single tap.

| Starting to crumple | Balled up, ready to throw | Smoothed out on the done pile |
|---|---|---|
| ![](screenshots/1e-crumpling.png) | ![](screenshots/1f-crumpled.png) | ![](screenshots/5-done.png) |

The paper rustles as it crumples and whooshes when thrown. ⋮ → **Paper sounds** turns that off.
The sounds play at media volume and stay quiet while the phone is on silent or vibrate. They're
synthesised by `scripts/make_sounds.py` (no recordings), into `app/src/main/res/raw/`.

The ⋮ menu has the gesture map, **Voice input**, the **Sync file**, **Paper sounds** and **Erase all notes**, which asks before it deletes anything.

### Home-screen widgets

- **Stack: top task** (2×2): just the sticky with the top task and a Done button. Tap the task to open the app.
- **Stack: current project** (2×1, resizable): the top project in its box, on one line that fades out when it's too long; tap to open the box. Made taller, the project gets room to wrap.
- **Stack: new note** (1×1): a small sticky with a plus. Opens a new note with the keyboard up.
- **Stack: dictate a note** (1×1): a small sticky with a mic. Opens a new note and starts listening straight away; the keyboard stays down so you can watch the words land. Then **Stick on top** or **Tuck under** as usual.

![](screenshots/9b-quick-note-widgets.png)

Dictation uses the phone's default voice input (asks for the microphone the first time). On a phone
without one it falls back to the phone's voice-typing screen, and failing that says so and raises
the keyboard.

⋮ → **Voice input…** picks another speech-to-text app just for Stack, e.g. an on-device one like
Marmalade STT so your voice never leaves the phone. It lists every installed recognition service
(listens inside Stack, words land on the note) and every app with its own listening screen.

![](screenshots/11-voice-input.png)

Widgets are drawn by the launcher, which can only use system fonts. So the widgets'
text is drawn inside the app with the app's own fonts (Caveat and Inter) into images
the widget shows, each with the text as its content description. `WidgetTextTest` checks
they match the font files pixel for pixel.

### Sync file (MEGA, Dropbox, …)

| Setting it up | Linked |
|---|---|
| ![](screenshots/10-sync-file.png) | ![](screenshots/10b-sync-file-linked.png) |

⋮ → **Sync file…** keeps the notes in a file you choose through Android's file picker, so a sync
app can carry it to your other devices:

- **MEGA**: create the file in a folder on the phone (e.g. `Documents/Stack`), then add that folder to Sync in the MEGA app.
- **Dropbox**: pick Dropbox in the file picker if it's listed, or keep the file in a phone folder that a Dropbox sync app keeps in step.
- **Other devices**: **Use an existing file** and pick the same file. If the phone already has notes, you choose to combine them with the file's or replace them.

Every change is written to the file, and the file is read again whenever Stack comes to the front.
If both sides changed since they last matched, the changes are merged note by note
(`model/StackMerge.kt`), so a note added on one phone isn't lost to an edit on another. A file that
isn't Stack's is never written over. The file is indented JSON:

```json
{
  "v": 1,
  "tasks": [{ "id": 11, "text": "Buy wall anchors" }],
  "projects": [],
  "doneTasks": [{ "id": 3, "text": "Charge the drill", "doneAt": 1795000000000 }],
  "doneProjects": []
}
```

The widgets show what the phone has; they catch up with other devices the next time Stack is opened.

### Handwriting

All handwriting (notes, headings, widgets) is in **Caveat**, which has both Latin and
Cyrillic, so English and Russian notes look the same. The design was drawn with Kalam,
which has no Cyrillic; Caveat is drawn at 1.25× the design's sizes to match its scale.
`HandFontTest` checks the font file covers English, Russian and common punctuation, and the
`8-cyrillic-*` screenshots show every view with Russian notes.

## Install on a phone

Every push to `main` runs the tests, builds a debug APK, and publishes it as the
**latest** pre-release (Releases → Latest build → `stack.apk`). The same APK is also
attached to each workflow run as `stack-debug-apk`.

Numbered releases follow [semver](https://semver.org) strictly. To publish one, push a tag
such as `v0.2.0` (or create it under Releases → Draft a new release): CI builds
`stack-0.2.0.apk` and attaches it to release **v0.2.0** with notes listing the merged pull
requests. A tag like `v1.0.0-beta.1` becomes a pre-release; a tag that isn't valid semver
(`v0.01`, `v1.2`) fails the build. See AGENTS.md for when to bump which number.

Open the APK on the phone and allow installs from that source. All builds are signed
with the debug key in `app/debug.keystore`, so a new build installs over the old one
and keeps your notes.

## Emulator tests

`.github/workflows/emulator.yml` runs the device tests in `app/src/androidTest` on an
Android 14 emulator (Pixel 7 profile) on every push to `main`. They use the real on-screen keyboard,
real swipes and holds, and pin both widgets to the real home screen. Each step saves a
screenshot, and the whole run is screen-recorded.

`FrameRateTest` measures how smooth crumpling is, from Android's frame metrics while a real
finger drags the top note out until it's balled up and back, and throws it. It first scrolls the
"How it works" list as a yardstick for the device, then fails if crumpling drops the frame rate
(on a phone: under 50 fps), or the main thread's work per frame goes over 8 ms (p90) / 16 ms (p99),
or a whole frame costs more than about twice an ordinary one. Every frame's timings are saved as
`frame-times-*.txt` in `emulator-output`.

The CI emulator draws in software and scrolls even a plain list at ~15 fps, so smoothness can't
be told apart there: the test saves the numbers and is reported as skipped. To check it, run it
on a phone over USB:

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.stacknotes.FrameRateTest
```

Everywhere, `CrumpleTest` keeps the main thread's part of each crumpling frame (folding the
mesh) under 0.5 ms. The emulator workflow can also be started by hand for one test class
(input `only`, e.g. `app.stacknotes.FrameRateTest`). Results go to the `emulator-output`
artifact and to the `ci/emulator` branch.

## Build locally

Needs JDK 17+ and the Android SDK (platform 36). Point `ANDROID_HOME` at the SDK or put
`sdk.dir=...` in `local.properties`.

```bash
./gradlew :app:testDebugUnitTest    # model, storage and UI tests; writes screenshots/
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:connectedDebugAndroidTest   # device tests, on a connected phone or emulator
```

## Code map

| Path | What |
|---|---|
| `model/StackState.kt` | The piles and every operation on them (pure, unit-tested) |
| `data/StackRepository.kt` | Single source of truth for the app and widgets; saves JSON to app storage and the sync file |
| `data/FileSync.kt` | The sync file: picking, reading and writing it through Android's file picker |
| `model/StackMerge.kt` | Merges this phone's notes with the sync file's, note by note (pure, unit-tested) |
| `ui/StackApp.kt` | App bar, navigation between views, snackbar, the drag tracker |
| `ui/DeskScreen.kt`, `WriteScreen.kt`, `FanScreen.kt`, `ProjectsScreen.kt`, `DoneScreen.kt`, `GesturesScreen.kt` | One file per view in the design |
| `ui/Reorder.kt` | The lifted-note drag: where it lands, which drop zone it's over |
| `ui/Crumple.kt` | Crumpling a note: its creases (seeded by the note's id), the folded mesh on the desk, and the smoothed-out look on the done pile |
| `ui/PaperSounds.kt` | The crinkle and toss sounds, and the setting that turns them off |
| `ui/Voice.kt`, `ui/VoiceScreen.kt` | Dictating a note, and choosing which speech-to-text app does it |
| `ui/SyncScreen.kt` | Setting up the sync file |
| `widget/` | Glance home-screen widgets; `WidgetText.kt` draws their text with the app's fonts; `QuickNoteWidgets.kt` the 1×1 new-note and dictate stickies |

Built with Kotlin, Jetpack Compose and Glance. Fonts: Caveat and Inter, under the SIL Open
Font License (`licenses/`).
