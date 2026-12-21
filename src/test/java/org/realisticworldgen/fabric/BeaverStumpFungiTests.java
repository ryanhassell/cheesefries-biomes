package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BeaverStumpFungiTests {
    private static final BlockPos ROOT = new BlockPos(-8, 145, 8);

    static ProtoChunk bed(BiomeSurvey survey) {
        var chunk = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                PalettedContainerFactory.create(survey.biomes), null);
        var forest = survey.biomes.get(Biomes.OLD_GROWTH_SPRUCE_TAIGA).orElseThrow();
        chunk.fillBiomes((x, y, z) -> forest);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        for (int x = -8; x < 8; x++) for (int z = -8; z < 8; z++)
            chunk.setBlockState(ROOT.offset(x, -1, z), Blocks.PODZOL.defaultBlockState(), 0);
        return chunk;
    }

    @Test void sparsePairsAvoidChipsLogAndRegrowth() throws IOException {
        var chunk = bed(new BiomeSurvey(BiomePackTests.ROOT));
        // Occupy every cardinal cell as after repeated gnawing, including the fall direction.
        for (var side : Direction.Plane.HORIZONTAL)
            chunk.setBlockState(ROOT.relative(side), Blocks.OAK_SLAB.defaultBlockState(), 0);
        chunk.setBlockState(ROOT, Blocks.OAK_LOG.defaultBlockState(), 0);
        for (var fall : Direction.Plane.HORIZONTAL) {
            int count = 0, brown = 0;
            for (int seed = 0; seed < 2048; seed++) {
                var pair = BeaverStumpFungi.plan(chunk, ROOT, fall, seed);
                if (pair == null) continue;
                assertEquals(pair, BeaverStumpFungi.plan(chunk, ROOT, fall, seed));
                assertEquals(pair.first().relative(fall.getOpposite()), pair.second());
                assertEquals(2, ROOT.distManhattan(pair.first()));
                assertEquals(3, ROOT.distManhattan(pair.second()));
                assertTrue(chunk.getBlockState(pair.first()).is(Blocks.AIR));
                assertTrue(chunk.getBlockState(pair.second()).is(Blocks.AIR));
                if (pair.cap().is(Blocks.BROWN_MUSHROOM)) brown++;
                else assertTrue(pair.cap().is(Blocks.RED_MUSHROOM));
                count++;
            }
            assertTrue(count > 340 && count < 480);
            assertTrue(brown > count * .4 && brown < count * .6);
        }
    }

    @Test void existingBlocksWinEvenAfterPlanning() throws IOException {
        var chunk = bed(new BiomeSurvey(BiomePackTests.ROOT));
        var border = new WorldBorder();
        var level = (LevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getWorldBorder" -> border;
                    case "getBlockState" -> chunk.getBlockState((BlockPos) args[0]);
                    case "getRawBrightness" -> 15;
                    case "setBlock" -> {
                        var pos = (BlockPos) args[0];
                        assertTrue(chunk.getBlockState(pos).is(Blocks.AIR));
                        chunk.setBlockState(pos, (BlockState) args[1], 0);
                        yield true;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var pair = new BeaverStumpFungi.Pair(ROOT.south().west(), ROOT.south(2).west(),
                Blocks.RED_MUSHROOM.defaultBlockState());
        chunk.setBlockState(pair.second(), Blocks.CHEST.defaultBlockState(), 0);
        pair.plant(level);
        assertTrue(chunk.getBlockState(pair.first()).is(Blocks.AIR));
        assertTrue(chunk.getBlockState(pair.second()).is(Blocks.CHEST));
        chunk.setBlockState(pair.second(), Blocks.AIR.defaultBlockState(), 0);
        pair.plant(level);
        pair.plant(level);
        assertEquals(pair.cap(), chunk.getBlockState(pair.first()));
        assertEquals(pair.cap(), chunk.getBlockState(pair.second()));
        assertTrue(chunk.getBlockState(ROOT.above()).is(Blocks.AIR));
    }

    @Test void refusesIncompletePairsBordersAndStructures() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var chunk = bed(survey);
        int seed = 0;
        while (seed < 128 && BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed) == null) seed++;
        var pair = BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed);
        assertNotNull(pair);
        for (var block : List.of(Blocks.CHEST, Blocks.WATER, Blocks.FERN,
                Blocks.RED_MUSHROOM, Blocks.OAK_PLANKS)) {
            chunk.setBlockState(pair.second(), block.defaultBlockState(), 0);
            assertNull(BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed));
            assertTrue(chunk.getBlockState(pair.first()).is(Blocks.AIR));
            assertTrue(chunk.getBlockState(pair.second()).is(block));
        }
        chunk.setBlockState(pair.second(), Blocks.AIR.defaultBlockState(), 0);
        chunk.setBlockState(pair.first().below(), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        assertNull(BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed));
        chunk.setBlockState(pair.first().below(), Blocks.PODZOL.defaultBlockState(), 0);
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var forest = survey.biomes.get(Biomes.OLD_GROWTH_SPRUCE_TAIGA).orElseThrow();
        chunk.fillBiomes((x, y, z) -> z > ROOT.getZ() ? plains : forest);
        assertNull(BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed));
        chunk.fillBiomes((x, y, z) -> forest);
        assertEquals(pair, BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed));
        for (int i = 0; i < 128; i++)
            assertNull(BeaverStumpFungi.plan(chunk, ROOT.east(7), Direction.WEST, i));
        var structure = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        chunk.addReferenceForStructure(structure, 0L);
        assertNull(BeaverStumpFungi.plan(chunk, ROOT, Direction.NORTH, seed));
    }
}
