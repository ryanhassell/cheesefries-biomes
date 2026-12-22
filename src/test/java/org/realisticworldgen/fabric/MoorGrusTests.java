package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Lithology.Unit;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class MoorGrusTests {
    private static final BlockPos HEAD = new BlockPos(-9, 144, 8);

    @Test void onlyAShelteredGraniteRunOnFreshMoorGround() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json"));
        var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
        var plot = new Plot(survey, true);
        var unbanked = new Plot(survey, false);
        int hits = 0;
        long chosen = -1;
        for (long seed = 0; seed < 1024; seed++) {
            assertNull(MoorGrus.find(source, unbanked, seed));
            var pair = MoorGrus.find(source, plot, seed);
            if (pair == null) continue;
            assertEquals(new MoorGrus.Rill(HEAD, HEAD.east()), pair);
            assertEquals(pair, MoorGrus.find(source, plot, seed));
            hits++;
            chosen = seed;
        }
        System.out.println("GRUS seeds=1024 hits=" + hits + " selectedSeed=" + chosen);
        assertTrue(hits > 5 && hits < 70, "patch count " + hits);
        var rill = MoorGrus.find(source, plot, chosen);
        // The bootstrap fixture uses vanilla falling gravel in place of the registered granite variant.
        var gravel = Blocks.GRAVEL.defaultBlockState();
        rill.lay(plot, Unit.GRANITE, Unit.GNEISS, gravel);
        rill.lay(plot, Unit.SANDSTONE, Unit.GRANITE, gravel);
        assertEquals(0, plot.writes);
        rill.lay(plot, Unit.GRANITE, Unit.GRANITE, gravel);
        assertEquals(2, plot.writes);
        assertTrue(plot.getBlockState(HEAD).is(Blocks.GRAVEL));
        assertTrue(plot.getBlockState(HEAD.east()).is(Blocks.GRAVEL));
        assertNull(MoorGrus.find(source, plot, chosen));

        for (var cover : List.of(Blocks.FERN, Blocks.MOSS_CARPET, Blocks.SNOW, Blocks.WATER, Blocks.CHEST)) {
            var occupied = new Plot(survey, true);
            occupied.cover(HEAD.east().above(), cover.defaultBlockState());
            assertNull(MoorGrus.find(source, occupied, chosen));
        }
        var gap = new Plot(survey, true);
        gap.cover(HEAD.below(), Blocks.AIR.defaultBlockState());
        assertNull(MoorGrus.find(source, gap, chosen));
        var edge = new Plot(survey, true);
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
        edge.fillBiomes((x, y, z) -> x < -8 ? plains : moor);
        assertNull(MoorGrus.find(source, edge, chosen));
        var structure = new Plot(survey, true);
        structure.addReferenceForStructure(VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value(), 0L);
        assertNull(MoorGrus.find(source, structure, chosen));
        var open = new Plot(survey, true);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var data = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = data.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertEquals(rill, MoorGrus.find((PlanetBiomeSource) survey.decode(data).getBiomeSource(), open, chosen));
            slots.addProperty("moor_delta_claims", false);
            assertNull(MoorGrus.find((PlanetBiomeSource) survey.decode(data).getBiomeSource(), open, chosen));
            slots.remove("moor_delta_claims");
            assertNull(MoorGrus.find((PlanetBiomeSource) survey.decode(data).getBiomeSource(), open, chosen));
            slots.addProperty("moor_delta_claims", true);
            slots.remove("heather_moor");
            assertNull(MoorGrus.find((PlanetBiomeSource) survey.decode(data).getBiomeSource(), open, chosen));
            slots.addProperty("heather_moor", "minecraft:plains");
            assertNull(MoorGrus.find((PlanetBiomeSource) survey.decode(data).getBiomeSource(), open, chosen));
        }
    }

    private static final class Plot extends ProtoChunk {
        int writes = -1;
        Plot(BiomeSurvey survey, boolean banks) {
            super(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            var moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
            fillBiomes((x, y, z) -> moor);
            setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = -16; x < 0; x++) for (int z = 0; z < 16; z++) {
                int y = 144 + (x < -10 ? 1 : x >= -6 ? -1 : 0) + (banks && Math.abs(z - 8) >= 2 ? 1 : 0);
                var p = new BlockPos(x, y, z);
                cover(p.below(), Blocks.DIRT.defaultBlockState());
                cover(p, Blocks.GRASS_BLOCK.defaultBlockState());
            }
            Heights.top(this, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, -8, 8);
            writes = 0;
        }
        void cover(BlockPos p, BlockState state) { super.setBlockState(p, state, 0); }

        @Override public BlockState getBlockState(BlockPos p) {
            if (writes >= 0) assertEquals(getPos().pack(), ChunkPos.pack(p));
            return super.getBlockState(p);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            assertTrue(getBlockState(p).is(Blocks.GRASS_BLOCK));
            writes++;
            return super.setBlockState(p, state, flags);
        }
    }
}
