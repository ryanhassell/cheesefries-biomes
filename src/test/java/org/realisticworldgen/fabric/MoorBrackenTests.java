package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class MoorBrackenTests {
    @Test void existingPlantsAlwaysWinAndDoNotRedirectTheOtherDraws() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
        var open = new Plot(survey, -1, false);
        var expected = open.run(generator);
        assertTrue(expected.size() > 25 && expected.size() <= 44);
        var occupied = expected.iterator().next();
        var gaps = new HashSet<>(expected);
        gaps.remove(occupied);
        // One extra plant arriving from a neighbour may close that gap only.
        for (var cover : List.of(Blocks.BUSH, Blocks.LARGE_FERN, Blocks.CHEST, Blocks.SHORT_GRASS,
                Blocks.SNOW, Blocks.WATER, Blocks.MOSS_CARPET, Blocks.COBBLESTONE)) {
            var plot = new Plot(survey, -1, false);
            plot.setBlockState(occupied, cover.defaultBlockState(), 0);
            assertEquals(gaps, plot.run(generator), cover.toString());
            assertTrue(plot.getBlockState(occupied).is(cover));
        }
        assertTrue(open.run(generator).isEmpty());
    }

    @Test void bothSidesOfASeamAreLocalInEitherOrder() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
        var west = new Plot(survey, -1, false).run(generator);
        var east = new Plot(survey, 0, false).run(generator);
        assertEquals(east, new Plot(survey, 0, false).run(generator));
        assertEquals(west, new Plot(survey, -1, false).run(generator));
        assertTrue(west.stream().anyMatch(p -> p.getX() == -1));
        assertTrue(east.stream().anyMatch(p -> p.getX() == 0));
    }

    @Test void claimsSlotGroundAndStructureGuards() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertFalse(new Plot(survey, 0, false).run(survey.decode(preset)).isEmpty());
            slots.addProperty("moor_delta_claims", false);
            assertTrue(new Plot(survey, 0, false).run(survey.decode(preset)).isEmpty());
            slots.remove("moor_delta_claims");
            assertTrue(new Plot(survey, 0, false).run(survey.decode(preset)).isEmpty());
            slots.addProperty("moor_delta_claims", true);
            slots.remove("heather_moor");
            assertTrue(new Plot(survey, 0, false).run(survey.decode(preset)).isEmpty());
        }
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
        assertTrue(new Plot(survey, 0, true).run(generator).isEmpty());
        var plot = new Plot(survey, 0, false);
        var structure = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        plot.addReferenceForStructure(structure, 0L);
        assertTrue(plot.run(generator).isEmpty());
        var edge = new Plot(survey, 0, false);
        var moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
        var bog = survey.biomes.get(Identifier.parse("realistic_worldgen:peat_bog")).orElseThrow();
        edge.fillBiomes((x, y, z) -> x < 10 ? moor : bog);
        var sites = edge.run(generator);
        assertFalse(sites.isEmpty());
        assertTrue(sites.stream().allMatch(p -> p.getX() < 10));
        var thin = new Plot(survey, 0, false);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            thin.setBlockState(new BlockPos(x, 143 + Math.floorDiv(x, 3), z), Blocks.STONE.defaultBlockState(), 0);
        assertTrue(thin.run(generator).isEmpty());
    }

    private static final class Plot extends ProtoChunk {
        private Set<BlockPos> writes;

        Plot(BiomeSurvey survey, int cx, boolean flat) {
            super(new ChunkPos(cx, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            var moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
            fillBiomes((x, y, z) -> moor);
            setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = 16 * cx; x < 16 * cx + 16; x++) for (int z = 0; z < 16; z++) {
                var p = new BlockPos(x, 144 + (flat ? 0 : Math.floorDiv(x, 3)), z);
                setBlockState(p.below(), Blocks.DIRT.defaultBlockState(), 0);
                setBlockState(p, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
            }
        }

        Set<BlockPos> run(PlanetChunkGenerator generator) {
            Heights.top(this, Heightmap.Types.OCEAN_FLOOR, getPos().getMinBlockX(), 0);
            writes = new HashSet<>();
            MoorBracken.place(generator, this, 847L);
            var result = writes;
            writes = null;
            return result;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            if (writes != null) assertEquals(getPos().pack(), ChunkPos.pack(p));
            return super.getBlockState(p);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            if (writes != null) {
                assertTrue(state.is(Blocks.FERN));
                assertTrue(getBlockState(p).is(Blocks.AIR));
                assertTrue(writes.add(p.immutable()));
            }
            return super.setBlockState(p, state, flags);
        }
    }
}
