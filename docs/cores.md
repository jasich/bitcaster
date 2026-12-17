# Emulator cores

BitCaster runs games with two libretro cores. They aren't stored in the repo. `scripts/fetch-cores.sh` downloads them from our `cores-1` release and checks them against [cores.sha256](../scripts/cores.sha256).

| Core | Plays | Source | License |
| --- | --- | --- | --- |
| FCEUmm | NES | [libretro-fceumm at `fb919fb`](https://github.com/libretro/libretro-fceumm/tree/fb919fb6fa881aaa6279b765d480220579e5c606) | GPL-2.0 or later |
| Gambatte | Game Boy, Game Boy Color | [gambatte-libretro at `b14881d`](https://github.com/libretro/gambatte-libretro/tree/b14881d382d251c75dcf465ccc9e0f1e1bb39ca9) | GPL-2.0 |

The files are unmodified builds from the [libretro buildbot](https://buildbot.libretro.com/nightly/android/latest/). The commits above come from the version text inside each file. BitCaster loads them through [LibretroDroid 0.14.0](https://github.com/Swordfish90/LibretroDroid/tree/0.14.0), which is GPL-3.0.

## Updating a core

1. Download the new builds for `arm64-v8a` and `x86_64`.
2. Test importing, playing, saving and resuming on a device.
3. Publish them, with their source, in a new `cores-N` release. Name each file `<abi>-<library>.so`.
4. Update `scripts/cores.sha256`, the address in `scripts/fetch-cores.sh` and the commits above together.

Never change the files in an existing release. Older versions of BitCaster depend on them.
