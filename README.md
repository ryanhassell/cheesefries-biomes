# Cheesefries' Biomes

## Local port for Minecraft Java 26.4.1

This source builds a local test jar with the Preview 5 version number. Use Java 25, Fabric Loader 0.20.1 and Fabric API 0.170.0+26.4.1. Keep this set separate from the 26.3 jars with the same filenames. Use a fresh test world. Existing saves have not been tested on this port.

The 69 custom biomes sit alongside the vanilla palette. Cold underground locations can resolve to `minecraft:ice_caves`. The presets do not restore the former custom Ice Caves biome.

The release notes and download links below describe earlier public versions.

Explore 69 custom biomes on finite planets. Follow blackwater rivers into wetlands, look for kelp forests along cold coasts, or descend into crystal caves and underground lakes.

The included planet presets enable the custom palette automatically. Add Mobs to enable habitat-specific animal spawns. With Biomes alone on the base pair, the custom biomes keep their vanilla spawn entries.

## Retiring the Ice Caves biome in 0.5.0

All four planet sizes now use 69 custom biomes. Ice Caves has been removed from the presets and Overworld biome list. The other 69 definitions are unchanged. Glaciers and ice shelves remain.

**Start a new generation 243 planet.** This set still targets Minecraft Java 26.3. It removes custom content and does not add the vanilla 26.4 biome. Keep generation 242 worlds on Core 0.12.0 and World Generator 0.13.0, with Biomes 0.4.3 and Mobs 0.56.0 if installed. Keep older worlds on their original versions. Back up saves and use matching client and server versions.

## Biome support for generation 242 in 0.4.3

This release pairs the existing 70-biome palette with Core 0.12.0 and World Generator 0.13.0. All biome definitions are unchanged.

**Start a new generation 242 planet.** Keep generation 241 worlds on Core 0.11.0 and World Generator 0.12.0, with Biomes 0.4.2 and Mobs 0.55.0 if installed. Keep older worlds on their original versions. Back up your worlds and install matching versions on the client and server.

## Biome compatibility for generation 241 in 0.4.2

The 70-biome palette now works with Core 0.11.0 and World Generator 0.12.0. This update changes the required versions and keeps the existing biome definitions.

**Start a new generation 241 planet.** Keep generation 240 saves on Core 0.10.1 and World Generator 0.11.1, with Biomes 0.4.1 and Mobs 0.54.1 if installed. Keep older worlds on their original versions. Back up your worlds and install matching versions on the client and server.

## Biome compatibility in 0.4.1

This build requires Core 0.10.1 and World Generator 0.11.1. The 70 biomes and their distribution stay the same. New tests check every planet size against the same biome mapping and verify that installing Mobs changes only spawn rules in the optional biome pack.

## The 70-biome palette for generation 240 in 0.4.0

**Start a new generation 240 planet.** Keep generation 239 saves on Core 0.9.1 and World Generator 0.10.1 with Biomes 0.3.3 and Mobs 0.52.0 if installed. Keep older saves on their original versions.

This compatibility update pairs the existing 70 biomes with the new terrain generator. Warm riverbanks can expose clay. Install Mobs to see wildlife use the new habitats.

<details>
<summary>Earlier releases and save compatibility</summary>

## Generation 239 world loading fix

When a planet loaded a volcanic crater, terrain workers could wait on one another indefinitely. Core 0.9.1 lets workers finish sampling before they share the result. This applies to crater lakes and lava pools. Terrain generation stays at 239 and existing generation 239 saves are supported.

## Sealed basin compatibility in 0.3.2

You can keep playing generation 239 planets created with [Core 0.8.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.8.0), [World Generator 0.9.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.9.0), [Biomes 0.3.1](https://github.com/ryanhassell/cheesefries-biomes/releases/tag/v0.3.1) and [Mobs 0.22.1](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.22.1). Back up the world and update the installed mods together. Keep generation 238 and earlier saves on their original versions.

This compatibility release matches the sealed basin builds. Biome placement, terrain and textures are unchanged.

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

</details>

## Previous release installation for 0.5.0

**Start a new generation 243 planet.** This set still targets Minecraft Java 26.3. It removes custom content and does not add the vanilla 26.4 biome. Keep generation 242 worlds on Core 0.12.0 and World Generator 0.13.0, with Biomes 0.4.3 and Mobs 0.56.0 if installed. Keep older worlds on their original versions. Back up saves and use matching client and server versions.

Download [`cheesefries-biomes-0.5.0.jar`](https://github.com/ryanhassell/cheesefries-biomes/releases/download/v0.5.0/cheesefries-biomes-0.5.0.jar) and place it in the instance’s `mods` folder. Remove the previous jar and any old combined Realistic Worldgen jar.

Requires [Core 0.13.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.13.0) and [World Generator 0.14.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.14.0). [Mobs 0.57.0](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.57.0) is optional. Use Minecraft Java Edition **26.3**, Java **25**, Fabric Loader **0.19.5** and Fabric API **0.160.5+26.3**.

Open **Create New World → World** and choose a Planet type. Medium is the default. For a dedicated server use a fresh level name and set `level-type=realistic_worldgen:small` in `server.properties`. The other supported suffixes are `medium`, `large` and `very_large`.

## Compatibility

Custom biome placement is for planet presets. The biome pack does not convert existing chunks. Some biomes share ambient sounds.

## Build from source

With JDK 25, run `./gradlew build` or `.\gradlew.bat build` on Windows. The installable jar is in `build/libs/`. The build runs the tests and checks the packaged Fabric metadata.

Use the local 26.4.1 dependency jars for this preview. Pass `-PlocalMods=/absolute/path/to/jars` to Gradle. The preview dependencies are not published.

## Related mods

[Core 0.13.0](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.13.0) · [World Generator 0.14.0](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.14.0) · [Mobs 0.57.0](https://github.com/ryanhassell/cheesefries-mobs/releases/tag/v0.57.0)

Released under the [MIT license](LICENSE).
