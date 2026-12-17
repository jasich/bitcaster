---
name: test-on-device
description: Build BitCaster and check a change on a connected Android device or an emulator. Use after changing the app, or when someone wants BitCaster running on their device.
---

# Test BitCaster on a device

## Install

1. Run `adb devices -l`. If more than one is listed, ask which to use and pass `-s <serial>` every time. If the device isn't listed, ask the user to turn on USB debugging.
2. Build and install, replacing only BitCaster Dev:

```sh
scripts/fetch-cores.sh
./gradlew :app:assembleDebug            # add -Pemulator for an x86_64 emulator
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <serial> shell am start -n dev.bitcaster.app.dev/dev.projectx.arcade.MainActivity
```

Never run `adb uninstall` or `pm clear` on `dev.bitcaster.app`. Ask before doing it to `dev.bitcaster.app.dev`, because the user may have games there too.

## Check

Use [Robot Hop](../../../demo/README.md), the test game in `demo/`. It shows which buttons are held and has counters for checking saves. For `adb push`, use a file name without spaces. Cover what your change could affect:

- Import a game and a ZIP
- Play, leave the app, come back and resume from the top cartridge
- Save, load and restart from the pause menu
- Portrait and landscape, with NES and Game Boy
- Casting: in an emulator, **Developer options → Simulate secondary displays** can stand in for a TV
- `adb -s <serial> logcat -d -b crash` shows no new crash

Look at screenshots of the result. Don't rely on the build passing.

An emulator can't show how tilt, Active Play, vibration or a real TV feel. Ask the user to try those, and tell them exactly what to look for.

## Report

Say which device and Android version you used, what you checked, what you saw and what is still untested.
