# Stack

The idea comes from the article [ratfactor.com/stack](https://ratfactor.com/stack/).

A to-do app for Android that works like a pile of sticky notes. You only ever see the
note on top. Finish it and fling it onto the done pile; anything urgent gets stuck on top.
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
| Tap the pad | Write a note, then **Stick on top** or **Tuck under** the whole stack |
| Tap a note (top task, a note in **Spread out**, or the top project) | Edit it in place; it keeps its position. Saving it empty asks whether to throw it away |
| Fling the top note sideways | Done: it goes on the done pile (Undo in the snackbar) |
| Hold the top note | Lift it into the spread-out stack and drop it anywhere |
| Hold a note in **Spread out**, or grab its handle | Drag to reorder; drop on **Done** or **Throw away** |
| Hold **Hold to open the box** for 0.7 s | Open the project box to reorder projects |
| Tap the done pile | Search finished notes, copy one back onto the stack, or delete one for good (asks first) |

TalkBack users get the same actions as custom accessibility actions on each note
(Move up, Move down, Move to top, Done, Throw away), and the box opens with a single tap.

The ⋮ menu has the gesture map, a way to bring back the sample notes, and **Start fresh**.

### Home-screen widgets

- **Stack: top task** (2×2): the top task with a Done button and a + to write a new one.
- **Stack: current project** (2×1, resizable): the top project in its box, on one line that fades out when it's too long; tap to open the box. Made taller, the project gets room to wrap.

Widgets are drawn by the launcher, which can only use system fonts. So the widgets'
text is drawn inside the app with the app's own fonts (Caveat and Inter) into images
the widget shows, each with the text as its content description. `WidgetTextTest` checks
they match the font files pixel for pixel.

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

Open the APK on the phone and allow installs from that source. All builds are signed
with the debug key in `app/debug.keystore`, so a new build installs over the old one
and keeps your notes.

## Emulator tests

`.github/workflows/emulator.yml` runs the device tests in `app/src/androidTest` on an
Android 14 emulator (Pixel 7 profile) on every push to `main`. They use the real on-screen keyboard,
real swipes and holds, and pin both widgets to the real home screen. Each step saves a
screenshot, and the whole run is screen-recorded. Results go to the `emulator-output`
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
| `data/StackRepository.kt` | Single source of truth for the app and widgets; saves JSON to app storage |
| `ui/StackApp.kt` | App bar, navigation between views, snackbar, the drag tracker |
| `ui/DeskScreen.kt`, `WriteScreen.kt`, `FanScreen.kt`, `ProjectsScreen.kt`, `DoneScreen.kt`, `GesturesScreen.kt` | One file per view in the design |
| `ui/Reorder.kt` | The lifted-note drag: where it lands, which drop zone it's over |
| `widget/` | Glance home-screen widgets; `WidgetText.kt` draws their text with the app's fonts |

Built with Kotlin, Jetpack Compose and Glance. Fonts: Caveat and Inter, under the SIL Open
Font License (`licenses/`).
