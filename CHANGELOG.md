# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Recent apps: press Down to take an app off the list, or hold Down to clear the list. The apps
  themselves are left as they are.
- Settings › Home Screen › Start on the previous app: Home twice then Select swaps between two
  apps. Off by default.

### Changed

- Recent apps is much faster: moving along the row runs at 60 frames a second instead of 15 to 28
  on a Google TV Streamer. Only the parts of the cards that show are drawn, the home screen
  behind them isn't redrawn, and at rest nothing is.
- Recent apps' pictures load on the first press of Home, take about half the memory, and are let
  go while another app is in front.
- The Baseline Profile covers recent apps, so they are compiled ahead of time.

### Fixed

- Recent apps opened from inside another app could lose the remote to the home screen beneath.

## [1.1.1] - 2026-12-23

### Fixed

- Featured pictures that an app publishes with black bands around them fill the screen.
- Metallic titles stay readable over busy pictures.
- The shade behind a title keeps the picture's colour instead of turning a pale sky gray, and is
  only as wide as the title, so it stays off faces beside it.

## [1.1.0] - 2026-12-23

### Added

- The remote's Menu button works on the home screen: press it for the selected app's menu, or
  hold it for Quick Settings. On Fire TV, where the Home button never reaches Frost, this is the
  way to open Quick Settings.
- Quick Settings has Recent Apps, which also lists the apps opened from Frost when the Home button
  service is off.

### Changed

- Frost stops redrawing when nobody is using the remote: the selected app sways after a move, then
  settles after 8 seconds.
- The app menu, recent apps, More Info, the Sleep Timer list and Settings pages fade in or out
  instead of cutting, and never hold up the remote. Reduce motion now covers all of them.
- Every control answers a press the same way. Descriptions in Settings and the app menu are
  larger, large titles are tighter, and values in Settings no longer shift when selected.
- Solid panels, used where the TV can't blur, are lit from above like the glass.
- Libraries and build tools are updated to their newest stable releases: Compose BOM 2026.12.00
  (Compose 1.13.1), AndroidX Core 1.20.0, Activity 1.13.1, Coil 3.7.0, ZXing 3.6.0 and Gradle
  9.9.4.

### Fixed

- More apps' Featured pictures are sharp: Frost now asks their image servers for a full-screen
  picture instead of stretching the small one they publish.
- Shows whose app supplies no title art get it from TMDB, with a matching picture, when "Look up
  details online" is on and a TMDB key is set. Before, their title was set in plain type.
- Details are found for series that an app publishes as a movie.
- Shows with title art only in their original language use it, if it's in the same script as the
  title on screen.
- Pale titles stay readable over pale pictures: a soft shade darkens the corner behind them, only
  as much as they need.
- With solid panels, the dock no longer turns see-through while it slides.
- Choosing Not now in the Home button message goes back to the apps, not the full-screen show.

### Security

- The build-only floors for Bouncy Castle (1.87), Guava (33.8.0), Apache HttpClient (4.5.14),
  Apache Commons Lang (3.22.0), jose4j (0.9.7) and Wire (7.2.2) are raised to their newest
  patched releases.

## [1.0.4] - 2026-12-12

### Fixed

- Opening Frost from the TV's app list no longer closes it straight away. Frost flashed and
  vanished whenever its home screen wasn't already open, such as the first time after installing
  or after a restart.

### Security

- The build raises the versions of Bouncy Castle, Guava, Apache HttpClient, Apache Commons Lang,
  jose4j, JDOM and Wire that the Android Gradle plugin, Android Lint, Macrobenchmark and Truth
  bring in, to versions without the published advisories. They come from the build, test and
  profiling tools, not from the app's own dependencies.

## [1.0.3] - 2026-12-10

### Added

- Settings › Show Details shows the TMDB logo with the TMDB notice, as TMDB's terms require.
- Settings › Open-source licenses includes the full Apache License 2.0 text.

### Fixed

- Restoring a damaged backup file no longer closes Settings; it shows "Restore failed".
- Picking a very large file to restore no longer runs out of memory.
- A full disk after a crash no longer stops Frost from starting.
- Recommendations appear once TMDB can be reached, without leaving the home screen.
- Resume links from other apps can no longer pass on access to Frost's files.

## [1.0.2]

First public release.
