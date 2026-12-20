package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import org.realisticworldgen.fabric.WindCombedGrassBlock.Heading;
import static org.junit.jupiter.api.Assertions.*;

class SteppeLeeBushTests {
    @Test void oldPresetsCanOmitTheSteppe() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var plot = new Plot(survey, Blocks.GRANITE);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = BiomePackTests.read(BiomePackTests.ROOT.resolve("resourcepacks/planet_presets")
                    .resolve(BiomePackTests.PRESETS + size + ".json"));
            assertTrue(survey.decode(preset).getBiomeSource().possibleBiomes().contains(plot.steppe));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(slots.remove("gale_steppe"));
            var legacy = survey.decode(preset);
            legacy.validate();
            assertFalse(legacy.getBiomeSource().possibleBiomes().contains(plot.steppe));
        }
        plot.chunk.fillBiomes((x, y, z) -> plot.other);
        // The common plains path must leave before asking for the planet's wind.
        SteppeLeeBush.place(plot.level, plot.chunk, null, List.of());
        assertTrue(plot.writes.isEmpty());
    }

    @Test void aSingleLowBoulderSheltersOnlyItsDownwindSide() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var bare = new Plot(survey, Blocks.AIR);
        var plot = new Plot(survey, Blocks.GRANITE);
        int hits = 0;
        for (var dir : Heading.values()) {
            int count = 0;
            for (int seed = 0; seed < 256; seed++) {
                bare.run(seed, dir);
                assertTrue(bare.writes.isEmpty());
                plot.run(seed, dir);
                assertTrue(plot.writes.size() <= 1);
                for (var p : plot.writes.keySet()) {
                    assertEquals(145, p.getY());
                    assertTrue(plot.read(p.offset(-dir.dx, 0, -dir.dz)).is(Blocks.GRANITE));
                    count++;
                }
            }
            assertTrue(count >= 25 && count < 110, dir + " " + count);
            hits += count;
        }
        assertEquals(512, hits);
    }

    @Test void respectFootprintsExistingCoverAndHabitatBoundaries() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var plot = new Plot(survey, Blocks.STONE);
        int seed = 0;
        while (seed < 64 && plot.writes.isEmpty()) plot.run(seed++, Heading.E);
        assertEquals(1, plot.writes.size());
        var first = Map.copyOf(plot.writes);
        plot.run(--seed, Heading.E, new BoundingBox(0, 144, 16, 15, 145, 31));
        assertEquals(first, plot.writes);
        for (int x : List.of(-7, -6)) {
            plot.run(seed, Heading.E, new BoundingBox(x, 122, 16, x, 140, 31));
            assertTrue(plot.writes.isEmpty());
        }
        plot.denied = true;
        plot.run(seed, Heading.E);
        assertTrue(plot.writes.isEmpty());
        plot.denied = false;
        for (var cover : List.of(Blocks.CHEST, Blocks.WATER, Blocks.SNOW, Blocks.OAK_PLANKS,
                Blocks.SHORT_DRY_GRASS, Blocks.BUSH)) {
            plot.cover = cover;
            plot.run(seed, Heading.E);
            assertTrue(plot.writes.isEmpty(), cover.toString());
        }
        plot.cover = Blocks.AIR;
        for (var floor : List.of(Blocks.FARMLAND, Blocks.STONE, Blocks.SAND, Blocks.GRAVEL, Blocks.AIR)) {
            plot.floor = floor;
            plot.run(seed, Heading.E);
            assertTrue(plot.writes.isEmpty(), floor.toString());
        }
        plot.floor = null;
        for (int x : List.of(-7, -6)) {
            plot.chunk.fillBiomes((bx, y, z) -> bx == x ? plot.other : plot.steppe);
            plot.run(seed, Heading.E);
            assertTrue(plot.writes.isEmpty());
        }
        var cliff = new Plot(survey, Blocks.GRANITE);
        for (int z = 23; z <= 25; z++) for (int y = 146; y <= 148; y++)
            cliff.chunk.setBlockState(new BlockPos(-7, y, z), Blocks.GRANITE.defaultBlockState(), 0);
        cliff.run(seed, Heading.E);
        assertTrue(cliff.writes.isEmpty());
        for (var wall : List.of(Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, Blocks.IRON_ORE)) {
            var built = new Plot(survey, wall);
            built.run(seed, Heading.E);
            assertTrue(built.writes.isEmpty());
        }
    }

    private static final class Plot {
        final Holder<Biome> steppe, other;
        final ProtoChunk chunk;
        final Map<BlockPos, BlockState> writes = new HashMap<>();
        Block cover = Blocks.AIR, floor;
        boolean denied;

        Plot(BiomeSurvey survey, Block rock) {
            steppe = survey.biomes.get(Identifier.parse("realistic_worldgen:gale_steppe")).orElseThrow();
            other = survey.biomes.get(Biomes.PLAINS).orElseThrow();
            chunk = new ProtoChunk(new ChunkPos(-1, 1), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            chunk.fillBiomes((x, y, z) -> steppe);
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = -16; x < 0; x++) for (int z = 16; z < 32; z++) {
                var p = new BlockPos(x, 144, z);
                chunk.setBlockState(p.below(), Blocks.DIRT.defaultBlockState(), 0);
                chunk.setBlockState(p, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
                if (x >= -9 && x <= -7 && z >= 23 && z <= 25)
                    chunk.setBlockState(p.above(), rock.defaultBlockState(), 0);
            }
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
                        assertTrue(state.is(Blocks.BUSH));
                        assertNull(writes.put(p, state));
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });

        void run(long seed, Heading wind, BoundingBox... boxes) {
            writes.clear();
            SteppeLeeBush.scatter(level, chunk, seed, List.of(boxes), (x, z) -> wind);
        }
    }
}
