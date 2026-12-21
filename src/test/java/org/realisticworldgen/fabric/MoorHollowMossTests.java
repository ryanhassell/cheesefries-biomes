package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MoorHollowMossTests {
    @Test void mossFollowsHollowsAndStaysOnTheMoor() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var hollow = new Plot(survey, (x, z) -> x < -10 || x > -6 ? 145 : 144);
        var flat = new Plot(survey, (x, z) -> 144);
        var incline = new Plot(survey, (x, z) -> 144 + (x >> 2));
        var ravine = new Plot(survey, (x, z) -> x < -10 || x > -6 ? 148 : 144);
        var edge = new Plot(survey, (x, z) -> x < -10 || x > -6 ? 145 : 144);
        edge.chunk.fillBiomes((x, y, z) -> x >= -8 ? edge.moor : edge.other);
        int hits = 0, tiles = 0, margin = 0;
        for (int seed = 0; seed < 256; seed++) {
            hollow.run(seed);
            if (!hollow.writes.isEmpty()) hits++;
            tiles += hollow.writes.size();
            assertTrue(hollow.writes.size() <= 5);
            for (var p : hollow.writes.keySet()) {
                assertEquals(145, p.getY());
                assertTrue(p.getX() >= -10 && p.getX() <= -6);
            }
            edge.run(seed);
            margin += edge.writes.size();
            assertTrue(edge.writes.keySet().stream().allMatch(p -> p.getX() >= -8));
            for (var refused : List.of(flat, incline, ravine)) {
                refused.run(seed);
                assertTrue(refused.writes.isEmpty());
            }
        }
        assertTrue(hits > 100 && hits < 180, "hits " + hits);
        assertTrue(tiles > 300 && tiles < 600, "tiles " + tiles);
        assertTrue(margin > 0 && margin < tiles);
    }

    @Test void narrowCutsDrainTheFloorUnlessARaisedLipIntervenes() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        int seed = 252; // First moss candidate at (-8, 24) in chunk (-1, 1).
        for (int offset : new int[]{-2, -1, 1, 2}) {
            // The end samples still rise at +/-3. Between them a stream cuts
            // through the flat floor either one or two steps from the centre.
            var across = new Plot(survey, (x, z) -> x + 8 == offset ? 141 : Math.abs(x + 8) > 2 ? 145 : 144);
            var along = new Plot(survey, (x, z) -> z - 24 == offset ? 141 : Math.abs(z - 24) > 2 ? 145 : 144);
            across.run(seed);
            along.run(seed);
            assertTrue(across.writes.isEmpty(), "x offset " + offset);
            assertTrue(along.writes.isEmpty(), "z offset " + offset);
        }
        var sheltered = new Plot(survey, (x, z) -> x == -6 ? 141 : x == -7 || Math.abs(x + 8) > 2 ? 145 : 144);
        sheltered.run(seed);
        assertTrue(sheltered.writes.containsKey(new BlockPos(-8, 145, 24)));
    }

    @Test void rejectsStructuresCoveredGroundAndStaleHeightmaps() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var plot = new Plot(survey, (x, z) -> z < 22 || z > 26 ? 145 : 144);
        int seed = 0;
        while (seed < 64 && plot.writes.size() < 2) plot.run(seed++);
        var first = Map.copyOf(plot.writes);
        assertTrue(first.size() >= 2);
        plot.run(--seed);
        assertEquals(first, plot.writes);
        plot.run(seed, new BoundingBox(-16, 126, 16, -1, 130, 31));
        assertTrue(plot.writes.isEmpty());
        plot.run(seed, new BoundingBox(0, 144, 16, 15, 145, 31));
        assertEquals(first, plot.writes);
        plot.denied = true;
        plot.run(seed);
        assertTrue(plot.writes.isEmpty());
        plot.denied = false;
        for (var cover : List.of(Blocks.CHEST, Blocks.FERN, Blocks.WATER, Blocks.SNOW, Blocks.OAK_PLANKS,
                Blocks.SHORT_GRASS, Blocks.MOSS_CARPET)) {
            plot.cover = cover;
            plot.run(seed);
            assertTrue(plot.writes.isEmpty(), cover.toString());
        }
        plot.cover = Blocks.AIR;
        for (var floor : List.of(Blocks.FARMLAND, Blocks.STONE, Blocks.OAK_PLANKS, Blocks.GRAVEL)) {
            plot.floor = floor;
            plot.run(seed);
            assertTrue(plot.writes.isEmpty(), floor.toString());
        }
        plot.floor = null;
        for (int y : List.of(144, 145)) {
            plot.chunk.fillBiomes((x, by, z) -> by == y ? plot.other : plot.moor);
            plot.run(seed);
            assertTrue(plot.writes.isEmpty());
        }
    }

    private static final class Plot {
        final Holder<Biome> moor, other;
        final ProtoChunk chunk;
        final Map<BlockPos, BlockState> writes = new HashMap<>();
        Block cover = Blocks.AIR, floor;
        boolean denied;

        Plot(BiomeSurvey survey, IntBinaryOperator height) {
            moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
            other = survey.biomes.get(Biomes.PLAINS).orElseThrow();
            chunk = new ProtoChunk(new ChunkPos(-1, 1), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            chunk.fillBiomes((x, y, z) -> moor);
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = -16; x < 0; x++) for (int z = 16; z < 32; z++)
                chunk.setBlockState(new BlockPos(x, height.applyAsInt(x, z), z), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        }

        BlockState read(BlockPos p) {
            assertEquals(chunk.getPos().pack(), ChunkPos.pack(p));
            if (p.getY() == 144 && floor != null) return floor.defaultBlockState();
            var original = chunk.getBlockState(p);
            if (p.getY() == 145 && original.isAir()) return writes.getOrDefault(p, cover.defaultBlockState());
            return original;
        }

        final WorldGenLevel level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> read((BlockPos) args[0]);
                    case "isEmptyBlock" -> read((BlockPos) args[0]).isAir();
                    case "ensureCanWrite" -> !denied;
                    case "setBlock" -> {
                        var p = ((BlockPos) args[0]).immutable();
                        var state = (BlockState) args[1];
                        assertTrue(read(p).is(Blocks.AIR));
                        assertTrue(state.is(Blocks.MOSS_CARPET));
                        assertNull(writes.put(p, state));
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });

        void run(long seed, BoundingBox... boxes) {
            writes.clear();
            MoorHollowMoss.place(level, chunk, seed, List.of(boxes));
        }
    }
}
