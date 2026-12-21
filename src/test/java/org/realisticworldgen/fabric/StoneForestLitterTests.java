package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class StoneForestLitterTests {
    private static final BlockPos GAP = new BlockPos(-1, 144, 6);
    private static final Identifier FOREST = Identifier.parse("realistic_worldgen:stone_forest");
    private static BiomeSurvey survey;
    private static PlanetChunkGenerator generator;
    private static long seed;

    @BeforeAll static void load() throws IOException {
        survey = new BiomeSurvey(ROOT);
        generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
        var bed = new Bed();
        for (seed = 0; seed < 1000; seed++) if (bed.run(generator, seed) != null) return;
        fail("No reachable litter");
    }

    @Test void litterVariesButAlwaysLeavesAFlatApproach() {
        var states = new HashSet<BlockState>();
        var bed = new Bed();
        for (int i = 0; i < 512; i++) {
            var litter = bed.run(generator, i);
            if (litter == null) continue;
            assertTrue(litter.is(Blocks.LEAF_LITTER));
            assertTrue(bed.getBlockState(GAP.west()).isAir());
            assertNull(bed.run(generator, i));
            bed.setBlockState(GAP, Blocks.AIR.defaultBlockState(), 0);
            assertEquals(litter, bed.run(generator, i));
            bed.setBlockState(GAP, Blocks.AIR.defaultBlockState(), 0);
            states.add(litter);
        }
        assertEquals(16, states.size());
        for (var floor : List.of(Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK)) {
            bed.setBlockState(GAP.below(), floor.defaultBlockState(), 0);
            bed.setBlockState(GAP.north(), Blocks.AIR.defaultBlockState(), 0);
            bed.setBlockState(GAP.north().above(), Blocks.JUNGLE_LEAVES.defaultBlockState(), 0);
            assertNotNull(bed.run(generator, seed));
            bed.setBlockState(GAP, Blocks.AIR.defaultBlockState(), 0);
        }
    }

    @Test void noRockNoOccupiedCellNoArtificialHedge() {
        for (var obstruction : List.of(Blocks.WATER, Blocks.BAMBOO, Blocks.FERN, Blocks.VINE,
                Blocks.MOSS_CARPET, Blocks.CHEST, Blocks.RED_MUSHROOM, Blocks.LEAF_LITTER)) {
            for (var pos : List.of(GAP, GAP.west())) {
                var bed = new Bed();
                bed.setBlockState(pos, obstruction.defaultBlockState(), 0);
                assertNull(bed.run(generator, seed));
                assertTrue(bed.getBlockState(pos).is(obstruction));
            }
        }
        for (var leaf : List.of(Blocks.AIR.defaultBlockState(), Blocks.SPRUCE_LEAVES.defaultBlockState(),
                Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true),
                Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true))) {
            var bed = new Bed();
            bed.setBlockState(GAP.north(), leaf, 0);
            assertNull(bed.run(generator, seed));
        }
        for (var pos : List.of(GAP.below(), GAP.west().below())) {
            var bed = new Bed();
            bed.setBlockState(pos, Blocks.CALCITE.defaultBlockState(), 0);
            assertNull(bed.run(generator, seed));
        }
    }

    @Test void protectsBoundariesStructuresAndSavedPalettes() throws IOException {
        var forest = survey.biomes.get(FOREST).orElseThrow();
        var karst = survey.biomes.get(Identifier.parse("realistic_worldgen:tower_karst")).orElseThrow();
        for (var other : List.of(GAP, GAP.below(), GAP.north(), GAP.west(), GAP.west().below())) {
            var bed = new Bed();
            bed.fillBiomes((x, y, z) -> other.equals(new BlockPos(x, y, z)) ? karst : forest);
            assertNull(bed.run(generator, seed));
        }
        var protectedBed = new Bed();
        var mine = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        protectedBed.addReferenceForStructure(mine, 0L);
        assertNull(protectedBed.run(generator, seed));
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(new Bed().run(survey.decode(preset), seed));
            slots.remove("stone_forests");
            assertNull(new Bed().run(survey.decode(preset), seed));
            slots.addProperty("stone_forests", "minecraft:jungle");
            assertNull(new Bed().run(survey.decode(preset), seed));
        }
    }

    private static final class Bed extends ProtoChunk {
        boolean watching;
        BlockState placed;

        Bed() {
            super(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            var forest = survey.biomes.get(FOREST).orElseThrow();
            fillBiomes((x, y, z) -> forest);
            setPersistedStatus(ChunkStatus.BIOMES);
            setBlockState(new BlockPos(-8, 143, 8), Blocks.STONE.defaultBlockState(), 0);
            setBlockState(GAP.below(), Blocks.MOSS_BLOCK.defaultBlockState(), 0);
            setBlockState(GAP.west().below(), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
            setBlockState(GAP.north(), Blocks.OAK_LEAVES.defaultBlockState(), 0);
            Heights.top(this, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, -8, 8);
        }

        BlockState run(PlanetChunkGenerator g, long worldSeed) {
            placed = null;
            watching = true;
            StoneForestLitter.place(g, this, worldSeed);
            watching = false;
            return placed;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            if (watching) assertEquals(getPos().pack(), ChunkPos.pack(p));
            return super.getBlockState(p);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            if (watching) {
                assertNull(placed);
                assertEquals(GAP, p);
                assertTrue(getBlockState(p).isAir());
                placed = state;
            }
            return super.setBlockState(p, state, flags);
        }
    }
}
