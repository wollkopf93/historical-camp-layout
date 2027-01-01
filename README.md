# Lagerplaner – Historical Camp Layout

Plan your reenactment or medieval market camp before you get there. Lay out Saxon tents, round tents,
wedge tents and sun sails on a to-scale plot, see right away where guy ropes cross or an entry is blocked,
or let the **auto setup** draft the whole camp for you. The **camp overview** keeps your whole season in one place,
as a list and a calendar. Sign in if you like, to keep your camps the same on all your devices and **plan together with your
group**. Runs on **Android** and **desktop** (Windows, macOS, Linux).

🌐 **Website:** [wollkopf93.github.io/historical-camp-layout](https://wollkopf93.github.io/historical-camp-layout/) (English / Deutsch)
· ⬇️ **Download:** [latest release](https://github.com/wollkopf93/historical-camp-layout/releases/latest)

![Desktop: camp with a selected sun sail and its properties](docs/screenshots/desktop-selection.png)

<p align="center">
  <img src="docs/screenshots/android-camps.png" width="270" alt="Android: overview of all camps, with the next one on top">
  &nbsp;
  <img src="docs/screenshots/android-selection.png" width="270" alt="Android: camp on the phone with a selected tent">
  &nbsp;
  <img src="docs/screenshots/android-auto-setup.png" width="270" alt="Android: auto setup with live preview">
</p>

## Features

### Camp overview

Every camp of the season, as a list and a calendar, with place, dates and notes. The next camp is counted down.

Enter who comes along: your regular group and guests, for all nights or just one, each in a tent. The calendar shows who is at
which camp, and on the desktop a table has the whole year. Names stay out of exported files unless you include them.
Say whose each tent is, and it is planned as soon as one of its owners comes. Children and adults are counted separately.

![Desktop: overview of all camps as a list and a calendar](docs/screenshots/desktop-camps.png)

- Camps go from draft to applied to settled (or declined).
- Start a new camp from an earlier plan, or keep typical setups as templates. Plans with a fitting number of tents come first.
- For the application to a market: an A4 sheet as PDF with people, tents, fire pits, width and depth including guy ropes,
  your contact details and a sketch to scale. The sketch alone is there as PNG, the details as text to copy.
- Export all camps, templates and your own tent types as one file, for example to Google Drive, and import it on another device. Importing adds what is missing, asks before replacing a camp that differs, and never deletes anything.

### Devices and groups

From version 1.1.0. Optional: without signing in, the app works as it always did and your camps stay on your device.

<p align="center">
  <img src="docs/screenshots/android-group.png" width="270" alt="Android: a group with its members and shared camps">
</p>

- Sign in with Google on your phone and your computer, and your camps stay the same on both.
- Make a group and invite others with a link. You choose which camps to share; everybody in the group sees only those.
- Plan at the same time: what the others change shows up on your plan after a few seconds.
- Leads decide who may plan and who only looks on, and can take people out of the group.
- Without a connection you keep planning; the changes are sent later. Everybody keeps a copy on their own device.
- Camps are stored with Google Firebase in Frankfurt. The [privacy policy](https://wollkopf93.github.io/historical-camp-layout/privacy.html) says what that means for you and how to delete
  your account.

### Auto setup

Three steps from an empty plot to a finished camp, with a preview that updates live.

![Desktop: auto setup, choosing the arrangement with live preview](docs/screenshots/desktop-auto-setup.png)

1. **Tents:** which ones, and what else: sun sails, fire pit, combat area, lanes. The types you use most come first.
2. **Site:** size and visitor side. Size not known yet? The app finds the smallest area that fits.
3. **Suggestion:** the best arrangements for your site to choose from: U-shape, horseshoe, full or half circle, along the
   edges or spread evenly. Walkway width, gaps and the order of the tents are under the details.

On a desktop all of it is on one page.

Combine sun sails into one big roof: side by side, one behind the other or four as a block. A tap on a seam opens or closes
it. Joined sails keep a gap for the poles in their loops, and guy ropes at both ends of the seam.

Drag sun sails and open areas to another spot right in the preview. If not everything fits, walkways shrink step by step
and the lowest-priority tents are left out, and it tells you which ones.

### Planning to scale

- Plot size in metres, with a measure tool to check distances.
- Plots don't have to be rectangles: drag the corners of the outline and add new ones. Tents and the auto setup keep to the lines.
- 52 tent and sun sail presets (Saxon, Viking, knight, cone, merchant, sun sails), searchable by name, size or ropes and filterable. Drag them onto the plot.
- Every tent has guy ropes and a door. You can change their length, angle and anchor point, or add and remove ropes.
- Move, rotate, duplicate, group and lock tents. Undo and redo for every step.
- While you move a tent, guide lines show where it lines up with others, and the gaps to its nearest neighbours in metres.
- Pick several tents with a frame, or move the selection exactly with the arrow keys (0.5 m, with Shift 0.1 m).
- Give every tent and sail its cloth color, plain or striped.
- Create your own tent types from the tent list.

### Checks while you plan

- **Collisions:** tent bodies or ropes that run into other tents and tents beyond the edge of the plot are marked red.
- **Warnings:** blocked entries, walkways narrower than your setting, tents closer to a fire than you allow (2 m unless you change it) and tents on the auto setup's free areas are marked orange.
- Draw your own no-go zones, for example for trees, paths or a neighbour's space. Tents inside them are marked red.
  Each zone can be named, moved, resized, given a free shape and deleted, or turned into an open area that only warns.

### Sharing and more

- Export the layout as PNG, or as a project file to open on another device without an account. On Android, send either straight to another app.
- "About Lagerplaner" at the end of the camp overview: version, feedback, privacy and the licenses of everything the app uses.
- A short intro on first start, a start card for an empty plan, and a legend for the red and orange marks.
- English and German, light and dark theme, keyboard shortcuts on desktop.

## Install

Get the file for your device from the [latest release](https://github.com/wollkopf93/historical-camp-layout/releases/latest).
Versions up to 1.0.3 have no macOS and Linux files.

| Device | File |
|---|---|
| Android 10 or later | `Lagerplaner-<version>.apk` |
| Windows | `Lagerplaner-<version>.msi` |
| Mac with Apple silicon (M1 or later) | `Lagerplaner-<version>-macos-arm64.dmg` |
| Mac with an Intel processor | `Lagerplaner-<version>-macos-x64.dmg` |
| Debian 12, Ubuntu 22.04 or later (64-bit Intel/AMD) | `lagerplaner_<version>_amd64.deb` |

**macOS blocks the app the first time.** It is not signed with an Apple developer certificate or checked by Apple
(notarized), so macOS cannot tell you who made it. To open it anyway:

1. Open the DMG, drag Lagerplaner to Applications and open it. Close the warning, without moving the app to the bin.
2. Go to **System Settings > Privacy & Security**, scroll down and click **Open Anyway** next to Lagerplaner.
3. Confirm with **Open** and your password. From then on it opens normally; a new version may ask again.

Only do this for a file you downloaded from this repository's releases page. Macs managed by a company or school may not allow it.

On Linux, install the package with `sudo apt install ./lagerplaner_<version>_amd64.deb`.

### Updates

The desktop app looks for a new release on GitHub at each start and offers to install it. It downloads the installer, checks
its checksum, installs it and restarts. Windows and Linux ask for administrator rights. Versions up to 1.0.3 cannot do
this yet, so install the next version by hand once. The Android app does not update itself this way.

The update notice and the GitHub release say what is new. That comes from [CHANGELOG.md](./CHANGELOG.md): add a line in German and
English under "Next" with every change people notice. Pushing a `v*` tag publishes them and moves them under the version's own
heading on `develop`. Without entries the release only has GitHub's link to the changes.

## Run from source

Needs JDK 21 (`JAVA_HOME`).

Desktop:

```shell
./gradlew :composeApp:run
```

Android (debug APK in `androidApp/build/outputs/apk/debug/`):

```shell
./gradlew :androidApp:assembleDebug
```

On Windows use `.\gradlew.bat` instead of `./gradlew`.

## Project structure

- [composeApp](./composeApp/src): the shared Compose Multiplatform app.
  - [commonMain](./composeApp/src/commonMain/kotlin): UI, geometry and collision engine, auto layout.
  - [androidMain](./composeApp/src/androidMain/kotlin) and [jvmMain](./composeApp/src/jvmMain/kotlin): storage, file export and other platform code.
- [androidApp](./androidApp/src/main): the thin Android shell (`MainActivity`, manifest, icons). AGP 9 no longer
  allows the Android application plugin in a Kotlin Multiplatform module, so `composeApp` is a library and
  `androidApp` packages it.

- [firebase](./firebase): what syncing needs on the server, and how to try it out locally.

Tests: `./gradlew :composeApp:jvmTest`.

### Visual regression

[VisualRegression.kt](./composeApp/src/jvmTest/kotlin/de/voculupo/historicalcamplayout/VisualRegression.kt) and its tests show every
screen and dialog once, without an emulator, and compare it with its image in `composeApp/src/jvmTest/golden`. The phone screens are
the phone layout on the desktop test host, so system bars and the keyboard are not in them.

There is one set of images for all systems; the comparison forgives that they smooth letters differently, and with that shifts of
up to 4 pixels. In CI, [visual.yml](.github/workflows/visual.yml) compares them on Windows for every push; the other workflows skip
it. The images are in [Git LFS](https://git-lfs.com): install it, then run `git lfs install` and `git lfs pull` once.

```shell
./gradlew :composeApp:jvmTest --rerun --tests '*VisualRegressionTest*'
```

All screens of the run are then on one page, `composeApp/build/visual-gallery/all-screens.html`; the summary of the CI run links to
it. When a screen differs, it is at the top with before, after and the difference. After a wanted change, make new images, look at
them and commit them:

```shell
UPDATE_GOLDEN=1 ./gradlew :composeApp:jvmTest --rerun --tests '*VisualRegressionTest*'
```

## Screenshots

The screenshots are rendered by
[ReadmeScreenshots.kt](./composeApp/src/jvmTest/kotlin/de/voculupo/historicalcamplayout/ReadmeScreenshots.kt)
(the Android ones show the phone layout on the desktop test host, no emulator needed),
which also writes the sample camp to `docs/screenshots/sample-project.json`:

```shell
SCREENSHOT_DIR=docs/screenshots ./gradlew :composeApp:jvmTest --tests '*ReadmeScreenshots*'
```

The website uses smaller WebP copies in `docs/screenshots/web/` (1600 px wide for desktop, 560 px for Android,
quality 80). Pushing a `v*` tag re-renders everything and commits it to `develop`
([screenshots.yml](.github/workflows/screenshots.yml)); locally, `python .github/scripts/web_screenshots.py docs/screenshots` makes the WebP copies.
