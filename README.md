# Resource Pack Optimizer

Resource Pack Optimizer makes resource packs load much faster and keeps the game playable while they load. Instead of the red loading screen you get a small bar at the top of the screen.

For Fabric, Minecraft 1.21 to 26.4.1. It only runs on your side, so servers don't need it.

![Changing packs in a world: Vanilla vs Resource Pack Optimizer](https://cdn.modrinth.com/data/obeVHS2b/images/380b169855f58eb2cb17ca1ea0a07734ab00643c.gif)

## Benchmarks

| | Vanilla | Resource Pack Optimizer |
|---|---|---|
| Turn a pack on in a world, first time | 3.06 s | **0.53 s** |
| Turn it on again | 3.06 s | **0.22 s** |
| Turn it off | 3.04 s | **0.22 s** |
| Time you can't play | 3.06 s | **0.02 s** |
| Turn a pack on in the main menu, first time | 3.08 s | **0.41 s** |
| Join a server with a pack, first time | 3.28 s | **1.38 s** |
| Join it again | 3.21 s | **0.61 s** |
| Leave it | 3.06 s | **0.24 s** |

<sub>Resource Pack Optimizer 1.5.0 on Minecraft 26.2 with the Prime 32x pack (about 2,600 textures) and no other mods. Medians of 3 to 18 runs, measured from clicking Done, Join or Disconnect until the pack is fully loaded. "First time" means nothing was saved from that pack yet. Vanilla is the same setup with the mod's changes turned off. Server times include joining the world, and the server ran on the same PC. i5-13600K, RTX 3060 Ti, NVMe SSD, 4 GB for the game.</sub>

## Joining the same server again

![Joining the same server again: Vanilla vs Resource Pack Optimizer](https://cdn.modrinth.com/data/obeVHS2b/images/f5d00f8802d3c7703caea44d71557deeb084deac.gif)

## Older packs

![A pack made for Minecraft 1.8.9 on Minecraft 26.2, without and with Resource Pack Optimizer](https://cdn.modrinth.com/data/obeVHS2b/images/ea102d70211ac5706b42efd8911e0d2784ef6570.png)

Packs made for older versions, back to 1.8.9, load as if they were made for yours. Renamed and moved textures, old GUI sheets, models, sounds and language files are translated while loading. The pack file itself isn't changed. Things that have no match in your version use the default look. Server packs are left as they are.

<sub>Bare Bones for 1.8.9 on Minecraft 26.2.</sub>

## What it does

- Keeps moving, looking around and menus working while packs load
- Only loads what changed. Textures, models, fonts, shaders, sounds and chunks are kept when their files are the same
- Chunks stay as they are when a pack only changes how textures look
- When chunks do have to be rebuilt, the old ones stay visible and all of them switch in one frame (Minecraft 1.21.6 and newer)
- Loads textures, models, fonts and languages on all CPU cores, and uploads them in small steps so the game doesn't freeze
- Remembers loaded textures and compiled shaders on disk, so restarting the game skips what didn't change
- Skips the pack check and the reload when a server sends the packs you already have
- No built-in wait or fade on the loading screen
- Music and sounds keep playing if the pack doesn't change them
- Can be turned on and off from Mod Menu without restarting the game

## Other mods

Tested with Fabric API and Sodium on every version group from 1.21 to 26.4.1, and on 26.2 with a pack of 63 mods including Sodium Extra, ImmediatelyFast, ModernFix, MoreCulling, FerriteCore and Entity Texture Features.

With Sodium, the switch in one frame works on Minecraft 26.2 with Sodium 0.9.4. On other versions chunks that have to be rebuilt disappear for a moment, like without this mod.

If another mod changes the same part of the game, that part loads the normal way and the rest stays fast. The log then has a line starting with `Not reusing` that names the mod.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.19.5 or newer.
2. Put the file for your version in your `mods` folder. There is nothing to set up, and Fabric API is not needed.

| Minecraft | Java | File |
|---|---|---|
| 26.1 to 26.4.1 | 25 | `resource-pack-optimizer-1.5.0+mc26.x.jar` |
| 1.21 to 1.21.11 | 21 | `resource-pack-optimizer-1.5.0+mc1.21.x.jar` |

## Build

You need JDK 25 and JDK 21.

```
./gradlew build
```

The two jars end up in `build/release`. Every group of Minecraft versions has its own module in `ranges`, and code used by several of them is in `common` and `shared`.

## Test

`./gradlew build` also runs the unit tests. They load the real game classes of every version and check that each mixin finds its target.

```
python testing/ingame.py 1.21.1 26.4
```

starts the built jars in the real game, changes packs in a world and compares screenshots. Without versions it runs all of them. Add `--mods` to test with Sodium and Fabric API. You need Python 3.10 or newer.

## License

[MIT](LICENSE)
