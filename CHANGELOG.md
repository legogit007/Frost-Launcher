# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- Libraries and build tools are updated to their newest stable releases: Compose BOM 2026.12.00
  (Compose 1.13.1), AndroidX Core 1.20.0, Activity 1.13.1, Coil 3.7.0 and Gradle 9.9.4.

### Security

- The build-only floors for Bouncy Castle (1.87), Guava (33.8.0), Apache HttpClient (4.5.14),
  Apache Commons Lang (3.22.0), jose4j (0.9.7) and Wire (6.4.7) are raised to their newest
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
