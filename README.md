# Cheesefries' Biomes

Explore 70 custom biomes on finite planets. Follow blackwater rivers into wetlands, look for kelp forests along cold coasts, or descend into crystal caves and underground lakes.

The included planet presets enable the custom palette automatically. Add Mobs to enable habitat-specific animal spawns. With Biomes alone on the base pair, the custom biomes keep their vanilla spawn entries.

## World Generator compatibility in 0.1.1

You can use the same Biomes jar with World Generator 0.1.0 or 0.1.1. Biome definitions, placement and generation are unchanged.

## Install 0.1.1

Download [`cheesefries-biomes-0.1.1.jar`](https://github.com/ryanhassell/cheesefries-biomes/releases/download/v0.1.1/cheesefries-biomes-0.1.1.jar) and place it in the instance’s `mods` folder. Install [Core](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.1.0), [World Generator](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.1.1).

Requires Core 0.1.0. If you play with Mobs on World Generator 0.1.1, use Mobs 0.5.0. Use Minecraft Java Edition **26.3**, Java **25**, Fabric Loader **0.19.5** and Fabric API **0.160.5+26.3**.

Use the same versions and mod selection on the client and dedicated server. Remove the old combined Realistic Worldgen jar. Start a new world and keep its mod selection fixed. Back up any old saves before testing. Migration from development builds is unverified.

Open **Create New World → World** and choose a Planet type. Medium is the default. For a dedicated server use a fresh level name and set `level-type=realistic_worldgen:small` in `server.properties`. The other supported suffixes are `medium`, `large` and `very_large`.

## Compatibility

Custom biome placement is for planet presets. The biome pack does not convert existing chunks. Some biomes share ambient sounds.

## Build from source

With JDK 25, run `./gradlew build` or `.\gradlew.bat build` on Windows. The installable jar is in `build/libs/`. The build runs the tests and checks the packaged Fabric metadata.

Gradle fetches the matching Cheesefries dependencies from their GitHub releases. For local development, put their versioned jars in one folder and pass `-PlocalMods=/absolute/path/to/jars` to Gradle.

## Related mods

[Core](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.1.0) · [World Generator](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.1.1) · [Mobs](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.5.0)

Released under the [MIT license](LICENSE).
