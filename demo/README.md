# Robot Hop

A small game for testing BitCaster, made for this project. There's one version for NES and one for Game Boy Color, and they play the same.

![Robot Hop on NES and Game Boy Color](../docs/images/robot-hop.png)

**Download:** [NES version](https://raw.githubusercontent.com/lockinflow-sudo/bitcaster/main/demo/Robot%20Hop.nes) · [Game Boy Color version](https://raw.githubusercontent.com/lockinflow-sudo/bitcaster/main/demo/Robot%20Hop.gbc)

Then tap **+ Add** in BitCaster and pick the file from your downloads.

In the GitHub app, use the links above. The app can't download files from the file list. If a link doesn't start a download, hold it and open it in your browser.

| Button | What it does |
| --- | --- |
| Left, Right | Walk |
| B | Hold to run |
| A | Jump |
| Select | Change the robot's color |
| Start | Turn the music on or off |

## What to check

- **Buttons:** each name at the top lights up while you hold that button. Try two or three at once.
- **Sound:** you should hear a steady tune, plus a sound when you jump or collect a gem.
- **Save and Load:** save, collect another gem, then load. **GEMS** goes back to what it was.
- **Resume:** leave the app, close it and resume. The robot should be where you left it.
- **The game's own save:** choose **Restart game**. **GEMS** goes back to 0 and **BEST** stays. Loading an older save also brings back the **BEST** from that save.

## Change it

The source is in [src](src). You need Python 3, [cc65](https://cc65.github.io) and [RGBDS](https://rgbds.gbdev.io). We used RGBDS 1.0.4.

```sh
demo/src/build.sh
```

`art.py` draws the graphics and sets the notes, `nes.s` is the NES game and `gbc.asm` is the Game Boy Color game. If you change how the game plays, change both.

The Game Boy Color file leaves out Nintendo's logo, so it runs in BitCaster but won't start on a real Game Boy Color.

Robot Hop is licensed under [GPL-3.0](../LICENSE), like the rest of BitCaster.
