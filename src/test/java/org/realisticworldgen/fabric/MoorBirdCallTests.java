package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Year;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class MoorBirdCallTests {
    @Test void springMorningLeavesTwilightAndStormsToWorldgen() {
        long last = -2000;
        int calls = 0;
        for (long tick = 0; tick < 20 * 24000; tick += 20) {
            int day = (int) (tick % 24000);
            if (!MoorBirdCall.due(tick, day, (float) Year.SPRING, 0, 0)) continue;
            assertTrue(day >= 200 && day < 4200);
            assertTrue(tick - last >= 1200);
            last = tick;
            calls++;
            for (double season : List.of(Year.SUMMER, Year.AUTUMN, Year.WINTER))
                assertFalse(MoorBirdCall.due(tick, day, (float) season, 0, 0));
            assertFalse(MoorBirdCall.due(tick, day, (float) Year.SPRING, .3F, 0));
            assertFalse(MoorBirdCall.due(tick, day, (float) Year.SPRING, 0, .2F));
            assertFalse(MoorBirdCall.due(tick, 12500, (float) Year.SPRING, 0, 0));
        }
        assertTrue(calls >= 16 && calls <= 40, "calls in 20 peak spring mornings: " + calls);
    }

    @Test void moorAndBogAreSeparateOptIns() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
            assertTrue(source.moorDeltaClaimsEnabled() && source.hasHeatherMoor() && source.hasPeatBogs());
            slots.addProperty("moor_delta_claims", false);
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).moorDeltaClaimsEnabled());
            slots.remove("moor_delta_claims");
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).moorDeltaClaimsEnabled());
            slots.addProperty("moor_delta_claims", true);
            var moor = slots.remove("heather_moor");
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).hasHeatherMoor());
            slots.add("heather_moor", moor);
            slots.remove("peat_bogs");
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).hasPeatBogs());
        }
    }

    @Test void acrossSignedSeamNeedsLoadedExposedBogAndMoorListener() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var moor = survey.biomes.get(MoorBirdCall.MOOR).orElseThrow();
        var bog = survey.biomes.get(Identifier.parse("realistic_worldgen:peat_bog")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(128, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, heights, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, heights, palette, null);
        west.fillBiomes((x, y, z) -> moor);
        east.fillBiomes((x, y, z) -> bog);
        west.setPersistedStatus(ChunkStatus.BIOMES);
        // FEATURES keeps the live WORLD_SURFACE heightmap current when we add and remove the roof.
        east.setPersistedStatus(ChunkStatus.FEATURES);
        MoorBirdCall.Loaded both = (x, z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        var feet = new BlockPos(-2, 145, 8);
        var lawn = new BlockPos(6, 144, 8);
        // Distinct vanilla stand-ins for green and red sphagnum and peat under vanilla bootstrap.
        east.setBlockState(lawn, Blocks.MOSS_BLOCK.defaultBlockState(), 0);
        assertNull(call(both, feet));
        east.setBlockState(lawn.below(), Blocks.PODZOL.defaultBlockState(), 0);
        assertEquals(lawn.above(), call(both, feet));
        assertNull(call((x, z) -> x == 0 ? null : both.get(x, z), feet));
        assertNull(call(both, feet.above(5)));
        east.setBlockState(lawn, Blocks.NETHERRACK.defaultBlockState(), 0);
        assertEquals(lawn.above(), call(both, feet));
        east.setBlockState(lawn.above(2), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(call(both, feet));
        east.setBlockState(lawn.above(2), Blocks.AIR.defaultBlockState(), 0);
        assertEquals(lawn.above(), call(both, feet));
        east.fillBiomes((x, y, z) -> plains);
        assertNull(call(both, feet));
        east.fillBiomes((x, y, z) -> bog);
        west.fillBiomes((x, y, z) -> bog);
        assertNull(call(both, feet));
    }

    @Test void exposedHeatherOnlyFillsASilentSlotAndYieldsToABog() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var moor = survey.biomes.get(MoorBirdCall.MOOR).orElseThrow();
        var bog = survey.biomes.get(Identifier.parse("realistic_worldgen:peat_bog")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(128, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, heights, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, heights, palette, null);
        for (var chunk : List.of(west, east)) {
            chunk.fillBiomes((x, y, z) -> moor);
            chunk.setPersistedStatus(ChunkStatus.FEATURES);
        }
        var feet = new BlockPos(-2, 145, 8);
        var shrub = feet.east(8);
        var lawn = feet.west(8).below();
        MoorBirdCall.Loaded both = (x, z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        // Distinct vanilla stand-ins for heather, peat and moss under vanilla bootstrap.
        east.setBlockState(shrub, Blocks.BUSH.defaultBlockState(), 0);
        east.setBlockState(shrub.below(), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(select(both, feet, 0));
        east.setBlockState(shrub.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        assertNull(call(both, feet));
        var grouse = new MoorBirdCall.Call(shrub, true);
        assertEquals(grouse, select(both, feet, 0));
        assertNull(select((x, z) -> x == -1 ? west : null, feet, 0));
        assertNull(select(both, feet.below(4), 0));
        east.setBlockState(shrub.above(2), Blocks.SNOW.defaultBlockState(), 0);
        assertNull(select(both, feet, 0));
        east.setBlockState(shrub.above(2), Blocks.AIR.defaultBlockState(), 0);
        east.fillBiomes((x, y, z) -> plains);
        assertNull(select(both, feet, 0));
        east.fillBiomes((x, y, z) -> moor);
        west.fillBiomes((x, y, z) -> plains);
        assertNull(select(both, feet, 0));
        west.fillBiomes((x, y, z) -> x < -6 ? bog : moor);
        west.setBlockState(lawn, Blocks.MOSS_BLOCK.defaultBlockState(), 0);
        assertEquals(grouse, select(both, feet, 0));
        west.setBlockState(lawn.below(), Blocks.PODZOL.defaultBlockState(), 0);
        for (long time = 0; time < 2000; time += 20)
            assertEquals(new MoorBirdCall.Call(lawn.above(), false), select(both, feet, time));
        west.setBlockState(lawn, Blocks.AIR.defaultBlockState(), 0);
        assertEquals(grouse, select(both, feet, 0));
    }

    private static MoorBirdCall.Call select(MoorBirdCall.Loaded loaded, BlockPos feet, long time) {
        return MoorBirdCall.select(loaded, feet, time, Blocks.MOSS_BLOCK, Blocks.NETHERRACK, Blocks.PODZOL, Blocks.BUSH);
    }

    private static BlockPos call(MoorBirdCall.Loaded loaded, BlockPos feet) {
        return MoorBirdCall.source(loaded, feet, 1200L, Blocks.MOSS_BLOCK, Blocks.NETHERRACK, Blocks.PODZOL);
    }
}
