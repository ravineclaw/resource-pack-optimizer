# Resource Pack Optimizer

Download on [Modrinth](https://modrinth.com/mod/resource-pack-optimizer).

A client-side Fabric mod that makes resource pack reloads faster and moves them to the background, so you can keep playing while a pack loads.

![Turning on a pack in a world, vanilla and with the mod](https://cdn.modrinth.com/data/obeVHS2b/images/1bb835012d05c2c4efcadbff86eb8b60821c344f.webp)

| | Vanilla | Resource Pack Optimizer |
|---|---|---|
| Turn a pack on, first time | 3.06 s | 0.53 s |
| Turn it on again | 3.06 s | 0.22 s |
| Turn it off | 3.04 s | 0.22 s |
| Join a server with a pack, first time | 3.28 s | 1.38 s |
| Join it again | 3.21 s | 0.61 s |
| Leave the server | 3.06 s | 0.24 s |

Measured on 26.2 with Prime 32x (2,655 textures), an i5-13600K and an RTX 3060 Ti. Vanilla never goes below 3 seconds because its loading screen has a 1 second minimum and then a 2 second fade, no matter how fast the pack loaded. The server was on the same PC, so there was no download time.

![Joining a server with a pack and leaving it, vanilla and with the mod](https://cdn.modrinth.com/data/obeVHS2b/images/0ee768fb8b70539b3d1f333e4e697ac7640508df.webp)

## How it works

### Reusing what didn't change

Vanilla throws everything away and loads it again on every reload. The mod records which files each loader reads. On the next reload it compares them, and if they are the same it keeps the old result. This is done separately for texture atlases, models, fonts, sounds and single textures, so a pack that only changes sounds doesn't touch the atlases, and your music keeps playing when a pack has no sounds.

Decoded textures and their mipmaps are also cached, in memory (128 to 512 MB, depending on how much the game has) and in `cache/resource_pack_optimizer`. That is why turning a pack on for the second time, or after a restart, is faster than the first time. On 26.3 and newer the compiled shaders are saved there too.

### Loading in the background

What does have to be loaded is decoded, stitched and mipmapped on worker threads. The finished atlas is uploaded to the GPU over several frames instead of all in one. The red screen is replaced by a thin progress bar at the top.

### Chunks

Vanilla rebuilds all chunks after every reload. A chunk mesh stores where each texture is in the block atlas, so the mod keeps textures in the same place when the atlas changes. If the block models are the same and no block texture changed its size, animation or transparency, the chunks stay as they are.

If they have to be rebuilt, the old chunks are drawn with the old atlas until every visible one is ready, and then they all switch in the same frame. This needs 1.21.6 or newer. With Sodium it currently only works on 26.2 with Sodium 0.9.4. On other versions with Sodium the chunks disappear for a moment while they are rebuilt.

## Older packs

Packs made for older versions, back to 1.8.9, are converted to the format of your version while they load. The pack file isn't changed.

![Bare Bones for 1.8.9 on Minecraft 26.2, without and with the mod](https://cdn.modrinth.com/data/obeVHS2b/images/ea102d70211ac5706b42efd8911e0d2784ef6570.png)

The conversion goes through every format change since 1.9. It renames files, cuts old GUI sheets like `icons.png` into the single sprites the game uses now, turns item models into item definitions, and updates sounds and language files.

Some things can't be converted because the game's layout changed too much, for example the creative tabs from 1.12 or horses from before 1.13. Those stay vanilla. Packs sent by a server are never converted.

## Compatibility

Fabric API is not required. The mod is tested with Fabric API and Sodium on versions from 1.21 to 26.4.1, and with a 63 mod profile on 26.2. Iris hasn't been tested with 1.5.0 yet.

If another mod changes code that Resource Pack Optimizer would skip, that part loads the vanilla way and everything else stays fast. The log says which mod it was:

```
Not reusing unchanged atlases between reloads: <mixin> modifies <class>
```

You can turn the mod off in Mod Menu without restarting. Without Mod Menu, set `enabled=false` in `config/resource_pack_optimizer.properties`.

## Building

| Branch | Minecraft | Java |
|---|---|---|
| `26.x` | 26.1 to 26.4.1 | 25 |
| `1.21.x` | 1.21 to 1.21.11 | 21 |

```bash
./gradlew build
```

The jar is written to `build/release/`. It contains one module per group of Minecraft versions. A module is built from its own folder in `ranges/`, plus `common/` and the folders in `shared/` that fit its version.

The build also runs the unit tests, which load the real game classes and check that every mixin finds its target. To test the built jar in the game, run `python testing/ingame.py`, or `python testing/ingame.py --mods` to add Sodium and Fabric API.

## License

[MIT](LICENSE)
