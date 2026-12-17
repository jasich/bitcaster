# Playing with BitCaster

How the controls and settings work. To install the app and add games, start with the [README](../README.md).

## Active Play

Turn on **Active Play** in the home or pause settings. Hold the phone securely near your chest and wait a moment for the accelerometer to settle. The live preview shows detected actions without sending them to the game.

Open **Calibration wizard** while Active Play is on. Hold the phone steady in your playing position, then record two low and two high jumps. Walk, jog and run in place for six seconds each after the countdown. Keep the phone moving with you. The wizard checks for a steady pace and replays the samples through the movement detector to select step sensitivity. If the speeds overlap, go back and repeat the affected stage.

Try the live test, then choose **Save calibration** to apply your neutral position for this screen orientation, jump profile, measured paces, run threshold, momentum and step sensitivity. Canceling or leaving the app discards the draft. The profile is shared across games on this phone. Tilt must be enabled for steering, Motion uses the jump profile, and Automatic uses the run threshold. Walking and jogging both move without the run button in Automatic mode. The wizard keeps your existing modes and button mappings.

- Jump or make a quick upward lift followed by a stop to press A. **Jump hold** starts on Motion, which presses immediately on detected takeoff. BitCaster measures the push just before takeoff and uses sustained airtime to refine the button hold (100, 300 or 700 ms). Choose High or Short for a fixed hold. The preview labels the last button hold as low, medium or high. Actual jump height depends on the game.
- If jump heights feel reversed, tap **Calibrate jump height** in Motion mode. Hold the phone as you do in a game and follow the prompts for two low hops and two higher jumps, pausing at least one second between them. BitCaster remembers your two takeoff scores, even if the lower hop produces the stronger phone movement. If the scores overlap, the previous calibration stays in place. **Reset jump calibration** restores automatic detection.
- For NES Super Mario Bros., use A for jump and B for run. Build speed before jumping. Try High for consistent high jumps or Motion for hops and longer jumps. If A or B was assigned to both actions, the run button automatically moves to the other button.
- **Use platformer controls** sets jump to A, jump hold to Motion, run to B, step direction to Right and run mode to Automatic. It keeps sensitivity, threshold and momentum settings.
- **Automatic** uses three steady steps to measure running pace. At step sensitivity 6–10, two gentle steps or a quick pair of moderate steps can start walking without pressing the run button. Walk slowly or tilt to walk. Two consecutive fast step intervals engage B. The default threshold is 175 steps/min, with release below 167. Existing settings at the old 150 default switch to 175 once. You can still select 150. Use the live pace readout and adjust **Run threshold** to suit your stride.
- **Always run** adds the run button while moving, including steering with tilt or the touch D-pad. **Manual** leaves the run button to you. You can also hold the on-screen button to run at any pace in Automatic.
- **Step direction** applies while stepping with the phone level. Choose Manual to steer exclusively with tilt or touch. **Momentum** defaults to 500 ms. Slow strides get enough time for the next step. Jumping from rest leaves the D-pad neutral unless you steer. Walking or running in place before takeoff carries your pace into the jump. Keep stepping after landing to continue moving.
- Jump and run use separate buttons. Choosing a button already in use swaps the assignments. Raise sensitivity for missed actions or lower it for false triggers.

Active Play starts off. It uses the phone accelerometer and works alongside tilt on the phone and while casting. Settings apply across games. A finger on the D-pad takes priority over automatic movement.

## Tilt controls

Open the gear on the home screen or **Pause → Settings** during a game. Turn on **Tilt controls**, hold the phone at your usual angle, and tap **Set neutral position**. BitCaster remembers that angle separately for each screen rotation. Until you set it, the starting angle on each resume acts as neutral.

Lower an edge to move that way. The live preview shows the measured angles and the D-pad direction. Increase sensitivity for smaller movements or increase the dead zone if your hands drift. By default, each axis presses at 11° and releases at 5°. You can invert vertical movement or restrict tilt to left and right.

Touching the D-pad temporarily overrides tilt. A, B, Start and Select still work while tilting, including when playing on TV. Tilt starts off. Enhanced gyroscope tracking uses Android’s game rotation vector when available. The fallback uses the gravity sensor or accelerometer.

## Controller feedback

Open **Settings → Controller feedback** on the home screen or while paused. Enable **Rumble**, adjust the intensity (initially 65%), and tap **Test vibration**. On phones without amplitude control, the pulse timing changes with intensity. **Button feedback** controls the touch D-pad and game buttons independently and follows Android’s touch feedback settings.

- **Native game rumble** follows player one's rumble signals in supported games. Each sustained vibration is capped at five seconds per strength change.
- **Experimental impact detection** looks for a brief bright or red flash that returns to the previous scene. It samples only the game surface while playing, including on TV, and stores no recordings. It can react to unrelated flashes, miss damage, and use extra battery. It starts off. Native rumble takes priority.

## Game slot and shelf

- Swipe the controller carousel or tap a neighboring system to choose All systems, NES or Game Boy. Game Boy includes Game Boy Color. Search covers all systems, including the cartridge in the slot.
- **PRESS TO RESUME** shows the newest autosave for your selected system, or the most recent one overall in All systems. It appears only after a game has an autosave.
- **SHELFED** counts the remaining games, sorted alphabetically. Press a cartridge to start with its battery save. Use **⋮** to continue an older autosave or delete a game and its saves after confirmation.
- Use **+ Add** to import a game or ZIP containing multiple games. The original files stay on the phone.
