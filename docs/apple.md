# BitCaster on Apple devices

There's no iPhone, iPad or Mac version yet. This is a starting point for anyone who wants to build one.

It would be a new app based on this one. The Android screens and LibretroDroid, the library that runs the cores, don't work on Apple devices.

**Found a better way? Use it.** This page is a suggestion, not a set of rules. The firm parts only apply to a version you want merged here: the same cores, no commercial games and never losing a save. If you have a better idea for one of those, tell us in [Discussions](https://github.com/lockinflow-sudo/bitcaster/discussions) first.

## What carries over

| Part | On Apple devices |
| --- | --- |
| Emulator cores | FCEUmm and Gambatte also build for iOS. See [below](#use-the-same-cores) |
| Button layout | Translate `PadLayout.kt` to Swift. It's plain math, with tests in `ArcadeTest.kt` |
| Tilt, jumps and steps | Translate `Tilt.kt`, `ActivePlay.kt`, `JumpProfile.kt` and `PaceProfile.kt`, along with their tests |
| Design and icon | Reuse from `design/` |
| Screens, video, sound, import and saves | Write new |
| Casting | Write new. AirPlay can show the game on the TV while the phone shows the controls |

Code is in `app/src/main/java/dev/projectx/arcade/`.

## Use the same cores

To be merged here, an Apple version needs to use FCEUmm and Gambatte at the exact commits in [cores.md](cores.md), built from source. Don't download whatever build is newest.

- Games behave the same on every device, and saves have the best chance of moving between them.
- Everyone can see exactly which code is in the app.
- Updates happen on purpose: change the commit for Android and Apple together, then test both.

If a core needs a fix to build for Apple, keep the change small and include it in the repo. In your own fork, the choice is yours.

## Where to start

Fork the repo and work in an `ios/` folder, without changing the Android app. Start small:

1. Import a `.nes` file. [Robot Hop](../demo/README.md), our test game, is a good first one.
2. Play it with on-screen controls and sound.
3. Save, close the app and resume.

Get that working on a real iPhone before adding Game Boy, AirPlay, tilt or Active Play.

Using a coding agent? Try:

> Fork lockinflow-sudo/bitcaster and read AGENTS.md and docs/apple.md. Build a native iPhone version in Swift in an `ios/` folder, without changing the Android app. Do the three starting steps first and get them working on my iPhone.

## Keep the same promises

- No commercial games included, and no links to any.
- No internet access unless a feature needs it.
- Limit the size of imports. `GameImport.kt` shows how.
- Never lose a save. `Session.kt` and `CoreGate.kt` show the cases that went wrong on Android.

## Sharing it

A shared version must follow the [GPL-3.0](../LICENSE) and the cores' own licenses, which includes sharing its source. GPL apps have run into trouble with App Store terms before, so look into that before planning a release there.

Tell us if you're working on this in [Discussions](https://github.com/lockinflow-sudo/bitcaster/discussions), so people can help.
