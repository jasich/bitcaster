# Help BitCaster work on more devices

You can help without writing code. Trying BitCaster on your device and telling us what happened is useful, even if everything worked.

## Report how your device works

Open a [Device report](https://github.com/lockinflow-sudo/bitcaster/issues/new/choose). Try whatever you can. If you don't have a game handy, use [Robot Hop](demo/README.md), our test game.

- Add a game, play it, close it and resume
- Check that the buttons fit in portrait and landscape
- Cast to a TV
- Connect a controller
- Try tilt, Active Play and vibration

**Please don't attach ROMs, save files or links to ROM downloads.**

## Adjust BitCaster for your device

1. Fork the repo and follow the [build steps](README.md#build-it-yourself).
2. Find the part you want to change:

| What to change | Where |
| --- | --- |
| Button size and position | `PadLayout.kt` |
| Tilt | `Tilt.kt`, `TiltSensor.kt` |
| Jump and step detection | `ActivePlay.kt`, `JumpProfile.kt`, `PaceProfile.kt` |
| Vibration | `Feedback.kt` |
| TV detection and casting | `Tv.kt` |
| Game import and file types | `Games.kt`, `GameFiles.kt` |

These files are in `app/src/main/java/dev/projectx/arcade/`.

3. Try the change on your device, then run the tests:

```sh
./gradlew :app:testDebugUnitTest
```

4. Open a pull request. Say which device you used and what was different before and after.

## Keep other devices working

- Check what a device can do, such as whether it has a sensor, before checking for a model name.
- If people will want different values, add a setting or calibration step.
- If only one model needs a workaround, limit it to that model and explain why in a comment.
- Add a test when you change layout, tilt or movement detection.

## Pull requests

- Keep each one to a single change. It's easier to review and quicker to merge.
- For a new feature or a large change, open an issue or discussion first.
- Say what you tested on a real device and what you couldn't.
- For changes people can see, add before and after screenshots. Use homebrew games in them.
- If a coding agent did the work, name it. Check the change yourself before you send it.

A maintainer reviews every pull request. You can also keep your own version, as the [GPL-3.0 license](LICENSE) allows.

## Smartwatches

We'd like watches to work as controllers. See [what we know so far](docs/smartwatch.md) and tell us which watch you have.
