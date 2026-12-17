# Smartwatches as controllers

This is an idea for a future version. BitCaster can't use a watch yet.

The goal is to play with the phone on a table or casting to a TV: jog in place to run, and flick your wrist to jump.

## What we know so far

We tried a T60 fitness watch, which normally pairs with the GloryFit app.

- **Jumping can work.** In its camera shutter mode, the watch sends a Bluetooth message when you shake it. Ordinary arm swings can set it off too, and it seemed to need about three seconds before it could send another.
- **Running lags.** The watch reports a running step total in batches, not each step as it happens, so starting and stopping are delayed.
- **Tilt isn't available.** We found no raw motion data.

These results are for one model. Other watches will need their own support.

## How to help

Open a [discussion](https://github.com/lockinflow-sudo/bitcaster/discussions) with your watch's make and model, and whether it can run its own apps. A watch that runs apps, such as one with Wear OS, could probably send motion directly, which may work much better.

Bluetooth logs can contain health data and device addresses. Remove them before posting.
