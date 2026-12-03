# Grid Gym — Train Your Brain

(Formerly MINDGRID; the repository keeps its original name.)

A free, offline Android brain-training puzzle game with **16 puzzle types** and **endless,
procedurally generated levels**. Every puzzle is generated on the phone from a seed and checked by a solver
before you see it, so levels never run out and are never impossible.

* Kotlin · Jetpack Compose (Material 3) · MVVM · Room · DataStore · Coroutines/Flow
* Android 10+ (minSdk 29), targets Android 16 (targetSdk 36)
* No ads, no accounts, no tracking. Everything works offline; the only network use is Google Play's
  billing library for the optional upgrade.

## Download

The latest APK is published by CI on every push to `main`, after the tests and an emulator run on
Android 10 and Android 15 pass:
**[Releases → latest → `grid-gym.apk`](../../releases/latest)**.

1. Open the link on your phone and download `grid-gym.apk`.
2. When Android asks, allow *Install unknown apps* for your browser, then install.
3. Updates install over the previous version and keep your progress (the sideload APK keeps the
   original app ID `com.mindgrid.app` and CI's debug key; see *Signing* below).

The same release has screenshots: `screenshots.zip` (renders of every screen and board, light and dark)
and `device-screenshots.zip` (the Android 15 emulator run: every game at level 1 and at Insane,
landscape, dark theme). They are also on the [`ci-artifacts`](../../tree/ci-artifacts) and
[`ci-device-35`](../../tree/ci-device-35) branches.

## Games

| Path Puzzles | Number Puzzles | Logic & Strategy |
|---|---|---|
| **Dot Connect**: join coloured pairs; fill the board from Normal | **Mini Sudoku**: 4×4 → 6×6 → 9×9, X-Sudoku at the top | **N-Queens**: classic, open board, and colour-region boards |
| **Waypoints**: one path through 1…N; walls, shapes, must-visit cells, time attack | **Classic Sudoku**: 9×9 rated by the hardest technique needed | **Light Up**: light every cell with bulbs (Akari) |
| **Number Trail**: trace numbers in order; odd/even/descending/rocks/move limit/countdown/memory/hidden-number variations | **Number Path**: a route whose numbers add up to the target | **Nonogram**: reveal generated pixel art |
| **One Line**: trace the figure in one stroke (double and one-way lines) | **2048**: reach the goal tile; every level is checked by a solver bot | **Memory Grid**: recall patterns and sequences |
| **Maze Logic**: keys, doors and fog | **Quilt**: divide the grid into rectangular patches (Shikaku variant) | **Pattern Logic**: Raven-style matrices and number sequences |
| | | **Color Sort**: sort colours into tubes |

Every game has its own endless career (Beginner → Easy → Normal → Medium → Hard → Expert → Master →
Insane, then Insane forever) plus free play at any difficulty. Each game also has a daily puzzle, its own
statistics and a tutorial. On top of that there are 3 featured dailies, a weekly challenge, XP and
player levels, 31 achievements, personal bests, colour themes unlocked by level, dark/light mode,
haptics, synthesised sound effects, hints that explain their reasoning (two per puzzle), undo/redo, pause,
autosave, a read-only review of the finished board, and shareable puzzle codes. Share on the results
card sends a picture of the board with the result and the code.

### Rule notes

* **Quilt** uses the rules of LinkedIn's *Patches*, a Shikaku variant (renamed to avoid LinkedIn's game
  names; *Zip* became **Waypoints** for the same reason). You divide the grid into rectangles, each
  holding exactly one clue. The number is the area, and the icon fixes the
  shape (square, wide, tall or any). Some clues show only a shape. On Hard and above, grey holes act as
  obstacles.
* **Number Trail**: the board is full of numbers and every step goes to a neighbouring cell, diagonals
  included. A random arrangement can't be traced, so the generator places the sequence along a hidden
  king-move path.
* **N-Queens** includes the classic problem (with pre-placed queens and restricted squares in special
  challenges), the open problem (any valid arrangement), and a colour-region variant (one queen per row,
  column and region; queens may not touch).

## Build from source

Requirements: **JDK 17 or 21** and the **Android SDK** (Android Studio Ladybug or newer installs it).
The build uses Gradle 9.7.1 (wrapper), AGP 9.5, Kotlin 2.4.21 and compileSdk 37.1.

```bash
git clone https://github.com/ratnesh-lord/mindgrid.git
cd mindgrid
# point Gradle at your SDK if ANDROID_HOME isn't set:
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

./gradlew :app:assembleDebug          # debug APK
./gradlew engineTests                 # puzzle engine tests (pure JVM)
./gradlew :app:testDebugUnitTest      # app tests: Room, save/resume, touch, screenshots (Robolectric)
```

Or open the folder in Android Studio and press **Run**.

### APK outputs

| Command | Output |
|---|---|
| `./gradlew :app:assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` (id `com.mindgrid.app.debug`) |
| `./gradlew :app:assembleRelease` | `app/build/outputs/apk/release/app-release.apk` (minified with R8) |
| `./gradlew :app:bundleRelease` | `app/build/outputs/bundle/release/app-release.aab` (for Google Play) |

Install a built APK with `adb install -r app/build/outputs/apk/release/app-release.apk`.

### Signing

Two signing paths, and nothing secret is committed:

* **Sideload APK** (`assembleRelease`): signed with the debug key, application ID `com.mindgrid.app`. CI
  caches its debug key, so each new APK updates the previous install in place.
* **Google Play App Bundle** (`bundleRelease -PplayUpload`): application ID
  `io.github.ratnesh_lord.gridgym`, signed with your **upload key**. Google Play re-signs it with the app
  signing key it manages (Play App Signing). The build fails if `-PplayUpload` is given without the key.

```bash
export UPLOAD_KEYSTORE_PATH=/path/to/upload-keystore.p12   # PKCS12, key alias "upload"
export UPLOAD_KEYSTORE_PASSWORD=...
./gradlew :app:bundleRelease -PplayUpload
```

In CI, add two repository secrets (Settings → Secrets and variables → Actions):
`UPLOAD_KEYSTORE_BASE64` (`base64 -w0 upload-keystore.p12`) and `UPLOAD_KEYSTORE_PASSWORD`. CI then
attaches `grid-gym-play.aab` to the `latest` release. Never commit the keystore.

## Continuous integration

`.github/workflows/android.yml` runs on every push:

1. compiles the debug APK;
2. runs the engine tests: thousands of generated puzzles verified for solvability and, where the puzzle
   type needs it, a unique solution; rule validation; determinism; duplicate detection; difficulty rising
   with tier;
3. runs the app tests on Robolectric: Room persistence, statistics, saving and restoring a game in
   progress, finishing a career level through the ViewModel, touch tests that solve Dot Connect, Number
   Trail, N-Queens and Mini Sudoku with real drags and taps, and screenshot renders of every screen and
   board;
4. builds the release APK (R8-minified), and the upload-key-signed App Bundle for Google Play when the
   upload key secrets are set; runs lint, printing any findings in the log;
5. installs that release APK on Android 10 and Android 15 emulators and drives the real UI
   (`scripts/device/smoke.sh`): every screen, every game at career level 1 and at free-play Insane,
   swipes on a 2048 board, a shared puzzle code, solving a Mini Sudoku and sharing the result picture,
   an unfinished game surviving a process kill, the dark theme, and rotation mid-game. It records
   start-up time, generation times, memory and frame stats,
   and fails on any crash, ANR or missing screen. Results and screenshots go to the `ci-device-29` and
   `ci-device-35` branches;
6. if everything passed, replaces the `latest` release with the new APK, the Play bundle (if built) and
   screenshots.

For a longer soak test of the generators: `./gradlew :engine:catalog:test -Dmindgrid.scale=50`.

## Project structure

```
app/                     Android app (Compose UI, ViewModels, Room, DataStore, sound, haptics)
engine/core/             Seeded RNG, grids, paths, fingerprints, progression, interfaces
engine/catalog/          The 16 game modes, categories, tutorials, daily/weekly/career specs
engine/<game>/           One pure-Kotlin module per game: generator, solver, rules, hints
docs/DESIGN.md           Architecture, data models, generation algorithms, navigation, roadmap
```

See **[docs/DESIGN.md](docs/DESIGN.md)** for the architecture, data models, generation algorithms,
navigation flow and roadmap.

## Monetisation

One optional, one-time purchase, **Grid Gym Plus** (Google Play product ID
`grid_gym_plus`). It's cosmetic only: every colour theme straight away plus two exclusive themes
(Royal, Sakura). No ads, no pay-to-win; puzzles, hints and levels are the same for everyone. The
upgrade card only appears when Google Play offers the product, so sideloaded builds never show it.

Publishing steps (Play Console, testing, the in-app product, store listing) are in
**[docs/PLAY_STORE.md](docs/PLAY_STORE.md)**; the listing text and graphics are in [store/](store/), and
the privacy policy is [PRIVACY.md](PRIVACY.md).

## Not included (by design or for later)

* **Global leaderboard**: needs a backend, so it isn't built. Share codes let friends play the exact same
  puzzle and compare times.
* **Cloud sync**: progress is included in Android Auto Backup (restored on a new phone signed in to the
  same Google account). A dedicated sync service is on the roadmap.

## Licences

Code: all rights reserved by the repository owner unless a licence file is added. Font: Poppins, SIL
Open Font License 1.1 (`licenses/Poppins-OFL.txt`).
