package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.ForestMushroomTests.Plot;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;
import static org.realisticworldgen.fabric.ForestMushroomTests.*;

class TropicalUnderstoryTests {
    private static final Identifier TALUS = Identifier.parse("realistic_worldgen:tepui_talus");

    @Test void onlyTheForestedTepuiBandOptsIn() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var talus = survey.biomes.get(TALUS).orElseThrow();
        var woods = TagKey.create(Registries.BIOME, Identifier.parse("cheesefries_biomes:mushroom_woods"));
        assertTrue(talus.is(woods));
        assertFalse(ForestMushrooms.heavyFloor(talus));
        for (var name : List.of("tepui_summit", "tepui_wall")) {
            var other = survey.biomes.get(Identifier.parse("realistic_worldgen:" + name)).orElseThrow();
            assertFalse(other.is(woods));
            assertTrue(new Plot(survey, 0, other.key(), 3).run(opportunity(0), WET).isEmpty());
        }
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            assertTrue(survey.decode(preset).getBiomeSource().possibleBiomes().contains(talus));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            slots.remove("tepui_talus");
            var legacy = survey.decode(preset);
            legacy.validate();
            assertFalse(legacy.getBiomeSource().possibleBiomes().contains(talus));
        }
    }

    @Test void dampTalusPocketsRespectGradeCoverAndStructures() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        long seed = opportunity(0);
        var floor = talus(survey, Blocks.PODZOL, 3);
        var first = floor.run(seed, WET);
        assertFalse(first.isEmpty());
        assertEquals(first, floor.run(seed, WET));
        assertTrue(floor.run(seed, new ForestMushrooms.Stand(144, .54, 1)).isEmpty());
        assertTrue(floor.run(seed, new ForestMushrooms.Stand(146, .8, 1)).isEmpty());
        assertTrue(talus(survey, Blocks.PODZOL, 2).run(seed, WET).isEmpty());
        for (var block : List.of(Blocks.MOSS_BLOCK, Blocks.STONE, Blocks.COARSE_DIRT))
            assertTrue(talus(survey, block, 3).run(seed, WET).isEmpty());
        var structure = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        floor.addReferenceForStructure(structure, 0L);
        assertTrue(floor.run(seed, WET).isEmpty());
    }

    private static Plot talus(BiomeSurvey survey, Block ground, int layers) {
        var plot = new Plot(survey, 0, survey.biomes.get(TALUS).orElseThrow().key(), 0);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            var p = new BlockPos(x, 144, z);
            plot.setBlockState(p, ground.defaultBlockState(), 0);
            for (int i = 0; i < layers; i++)
                plot.setBlockState(p.above(5 + i), Blocks.JUNGLE_LEAVES.defaultBlockState(), 0);
        }
        return plot;
    }
}
