# Cheesefries' Biomes

## Local generation 239 preview 0.3.2-beta.1

Use the preview set together on a disposable copy of a generation 239 planet. Install Core 0.9.0-beta.1 and World Generator 0.10.0-beta.1. Biomes 0.3.2-beta.1 and Mobs 0.22.2-beta.1 are optional compatibility builds. Their content is unchanged.

Sealed basin water is experimental and off by default. Add `-Drwg.flood.backwater=true` to the server or single-player JVM to test it. For cleanup remove the flag, reopen with the same preview jars and revisit any flooded areas so their chunks can drain. Keep the original save on the public builds.

The controlled fill and cleanup tests passed. Across four surveyed worlds over 100 days each, natural weather filled no complete layer in the 15 sealed basins. The largest rise reached 27.45% of the first layer.

The following instructions describe the last public release.

Explore 70 custom biomes on finite planets. Follow blackwater rivers into wetlands, look for kelp forests along cold coasts, or descend into crystal caves and underground lakes.

The included planet presets enable the custom palette automatically. Add Mobs to enable habitat-specific animal spawns. With Biomes alone on the base pair, the custom biomes keep their vanilla spawn entries.

## Cave current compatibility in 0.3.1

You can keep playing generation 239 planets created with [Core 0.7.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.7.0), [World Generator 0.8.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.8.0), [Biomes 0.3.0](https://github.com/ryanhassell/cheesefries-biomes/releases/tag/v0.3.0) and [Mobs 0.22.0](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.22.0). Back up the world and update the installed mods together. Keep generation 238 and earlier saves on their original versions.

This compatibility update pairs the existing biome pack with the cave current release. Biome placement and textures are unchanged.

## Generation 239 support in 0.3.0

Generation 239 introduced a terrain change. To keep playing a generation 238 planet, keep its original mods in a separate installation. The last generation 238 releases were [Core 0.6.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.6.0), [World Generator 0.7.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.7.0), [Biomes 0.2.13](https://github.com/ryanhassell/cheesefries-biomes/releases/tag/v0.2.13) and [Mobs 0.21.3](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.21.3). Use the same optional mods that were installed when you created the planet.

This release pairs the 70-biome palette with generation 239. The new generator changes the placement of volcanoes and the snow on their slopes. The biome definitions and habitat rules are unchanged.

## Storm sound compatibility in 0.2.13

This patch pairs the existing biomes with World Generator 0.7.0 and Core 0.6.0. Biome placement and habitat rules are unchanged.

## Landspout compatibility in 0.2.12

This release pairs the existing biomes with Core 0.6.0 and World Generator 0.6.0 for landspouts. Biome placement and habitat rules are unchanged.

## Weather compatibility in 0.2.11

This update pairs the existing biomes with Core 0.5.0 and World Generator 0.5.1 for a gradual start to storm rain. Biome placement and habitat rules are unchanged.

## Weather network compatibility in 0.2.10

This build pairs the 70 existing biomes with Core 0.4.0 and World Generator 0.5.0 for smoother distant storms. Biome placement and habitat rules are unchanged.

Use matching versions on the client and server. Earlier versions use a different channel and will miss weather updates.

## Weather compatibility in 0.2.9

This build matches Core 0.3.0 and World Generator 0.4.2 for the low-cloud correction. All 70 biomes keep their terrain, habitats and sounds.

## World Generator compatibility in 0.2.8

Use this build with World Generator 0.4.1 for daylight cloud shadows and improved cloud transitions. All 70 biomes keep their existing terrain, habitat rules and sounds.

## World Generator compatibility in 0.2.7

Use this build with World Generator 0.4.0 for fog beneath low clouds. The 70 biomes keep their existing terrain, habitat rules and sounds.

## World Generator compatibility in 0.2.6

This build pairs Biomes with World Generator 0.3.3 for local rain and snow checks across biome boundaries. The 70 biomes keep their terrain, habitat rules and sounds.

## World Generator compatibility in 0.2.5

Use this build with World Generator 0.3.2 for the sunbeam fix. All 70 biomes retain their terrain, habitat rules and sounds.

## World Generator compatibility in 0.2.4

This patch pairs Biomes with World Generator 0.3.1. All 70 biomes keep their existing terrain, weather, sounds and spawn rules.

## World Generator compatibility in 0.2.3

Use this build with World Generator 0.3.0 to hear the new storm and volcano sounds in the custom biomes. All 70 biomes keep their existing placement and spawn rules.

## Planet loading in 0.2.2

This build pairs all 70 custom biomes with the oasis loading fix in Core 0.2.1 and World Generator 0.2.2. Biome placement and spawn rules are unchanged.

## Compatibility update in 0.2.1

This build pairs the 70 custom biomes with World Generator 0.2.1. Biome placement and terrain generation are unchanged. Mobs adds the lion family.

## Install 0.3.1

Existing generation 239 planets are supported. Install matching versions on the client and server. Keep your previous installation for older saves.

Download [`cheesefries-biomes-0.3.1.jar`](https://github.com/ryanhassell/cheesefries-biomes/releases/download/v0.3.1/cheesefries-biomes-0.3.1.jar) and place it in the instance’s `mods` folder. Remove the previous jar and any old combined Realistic Worldgen jar.

Requires [Core 0.8.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.8.0) and [World Generator 0.9.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.9.0). [Mobs 0.22.1](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.22.1) is optional. Use Minecraft Java Edition **26.3**, Java **25**, Fabric Loader **0.19.5** and Fabric API **0.160.5+26.3**.

Open **Create New World → World** and choose a Planet type. Medium is the default. For a dedicated server use a fresh level name and set `level-type=realistic_worldgen:small` in `server.properties`. The other supported suffixes are `medium`, `large` and `very_large`.

## Compatibility

Custom biome placement is for planet presets. The biome pack does not convert existing chunks. Some biomes share ambient sounds.

## Build from source

With JDK 25, run `./gradlew build` or `.\gradlew.bat build` on Windows. The installable jar is in `build/libs/`. The build runs the tests and checks the packaged Fabric metadata.

Gradle fetches the matching Cheesefries dependencies from their GitHub releases. For local development, put their versioned jars in one folder and pass `-PlocalMods=/absolute/path/to/jars` to Gradle.

## Related mods

[Core 0.8.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.8.0) · [World Generator 0.9.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.9.0) · [Mobs 0.22.1](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.22.1)

Released under the [MIT license](LICENSE).
