package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class MoorHeatherTests {
    // The empty step between surface structures and ores leaves the existing
    // spring, vegetation and top-layer seeds intact, including on older saves.
    private static final int STEP = GenerationStep.Decoration.STRONGHOLDS.ordinal();
    private static final Identifier HEATHER = Identifier.parse("realistic_worldgen:moor_heather");

    @Test void onlyTheMoorGainsAFeatureAndExistingSeedsStayPut() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var generator = survey.decode(preset);
            generator.validate();
            var possible = List.copyOf(generator.getBiomeSource().possibleBiomes());
            assertTrue(possible.contains(moor));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            slots.remove("moor_delta_claims");
            var legacy = survey.decode(preset);
            legacy.validate();
            assertEquals(possible, List.copyOf(legacy.getBiomeSource().possibleBiomes()));
            slots.remove("heather_moor");
            var omitted = survey.decode(preset);
            omitted.validate();
            assertFalse(omitted.getBiomeSource().possibleBiomes().contains(moor));
            for (var biome : possible) {
                long entries = generator.getBiomeGenerationSettings(biome).features().stream()
                        .flatMap(HolderSet::stream).filter(f -> f.is(HEATHER)).count();
                assertEquals(biome == moor ? 1 : 0, entries, size + " " + biome.unwrapKey());
            }
            var with = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> generator.getBiomeGenerationSettings(b).features(), true);
            var without = FeatureSorter.buildFeaturesPerStep(possible, b -> {
                var steps = new ArrayList<>(generator.getBiomeGenerationSettings(b).features());
                if (b == moor) steps.set(STEP, HolderSet.direct(List.of()));
                return steps;
            }, true);
            var patch = generator.getBiomeGenerationSettings(moor).features().get(STEP).get(0);
            assertTrue(patch.is(HEATHER));
            assertEquals(without.size(), with.size());
            for (int i = 0; i < without.size(); i++) {
                var expected = new ArrayList<>(without.get(i).features());
                if (i == STEP) expected.add(patch.value());
                assertEquals(expected, with.get(i).features(), size + " step " + i);
            }
        }
    }

    @Test void clustersStayOnOpenMoorSoilAfterTheLastOffset() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
        var moor = survey.biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
        var bog = survey.biomes.get(Identifier.parse("realistic_worldgen:peat_bog")).orElseThrow();
        var patch = generator.getBiomeGenerationSettings(moor).features().get(STEP).get(0).value();
        for (long seed : List.of(847L, 99L, 42L)) {
            var plot = new Plot(generator, moor, bog, patch);
            // Allow placements from adjacent chunks to cross the edge in both
            // directions. Count only the inner six by six chunks of the plot.
            plot.run(seed, 8);
            plot.plants.keySet().removeIf(p -> p.getX() < -48 || p.getX() >= 48 || p.getZ() < -48 || p.getZ() >= 48);
            int n = plot.plants.size();
            assertTrue(n >= 256 * 36 * .40 && n < 256 * 36 * .50, "plants " + n);
            assertEquals(3, plot.plants.values().stream().distinct().count());
            long flowering = plot.plants.values().stream().filter(s -> s.is(Blocks.ALLIUM)
                    || s.hasProperty(HeatherBlock.STAGE) && s.getValue(HeatherBlock.STAGE) == HeatherBlock.Stage.FLOWERING).count();
            assertTrue(flowering > n * .15 && flowering < n * .40, "flowering stems " + flowering);
            long adjacent = plot.plants.keySet().stream().filter(p -> plot.plants.containsKey(p.north())
                    || plot.plants.containsKey(p.south()) || plot.plants.containsKey(p.east())
                    || plot.plants.containsKey(p.west())).count();
            assertTrue(adjacent > n * .78, "isolated stems " + (n - adjacent));
        }
        var edge = new Plot(generator, moor, bog, patch);
        edge.inside = pos -> pos.getX() < -7;
        edge.run(847, 2);
        assertFalse(edge.plants.isEmpty());
        for (var floor : List.of(Blocks.PODZOL, Blocks.DIRT, Blocks.COARSE_DIRT)) {
            var plot = new Plot(generator, moor, bog, patch);
            plot.floor = floor;
            plot.run(99, 1);
            assertFalse(plot.plants.isEmpty());
        }
        for (var floor : List.of(Blocks.STONE, Blocks.SAND, Blocks.ICE, Blocks.MUD)) {
            var plot = new Plot(generator, moor, bog, patch);
            plot.floor = floor;
            plot.run(847, 1);
            assertTrue(plot.plants.isEmpty());
        }
        for (var cover : List.of(Blocks.WATER, Blocks.FERN, Blocks.CHEST, Blocks.SNOW)) {
            var plot = new Plot(generator, moor, bog, patch);
            plot.cover = cover;
            plot.run(847, 1);
            assertTrue(plot.plants.isEmpty());
        }
    }

    private static class Plot {
        final PlanetChunkGenerator generator;
        final Holder<Biome> moor, bog;
        final PlacedFeature patch;
        final Map<BlockPos, BlockState> plants = new HashMap<>();
        Predicate<BlockPos> inside = p -> true;
        Block floor = Blocks.GRASS_BLOCK, cover = Blocks.AIR;

        Plot(PlanetChunkGenerator generator, Holder<Biome> moor, Holder<Biome> bog, PlacedFeature patch) {
            this.generator = generator;
            this.moor = moor;
            this.bog = bog;
            this.patch = patch;
        }

        void run(long seed, int width) {
            var random = new WorldgenRandom(new XoroshiroRandomSource(0));
            var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                    new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getHeight" -> {
                            if (args == null) yield generator.getGenDepth();
                            assertEquals(Heightmap.Types.WORLD_SURFACE_WG, args[0]);
                            yield 144;
                        }
                        case "getMinY" -> generator.getMinY();
                        case "getMaxY" -> generator.getMinY() + generator.getGenDepth() - 1;
                        case "getRandom" -> random;
                        case "getBiome" -> inside.test((BlockPos) args[0]) ? moor : bog;
                        case "getBlockState" -> {
                            var pos = (BlockPos) args[0];
                            yield plants.getOrDefault(pos, (pos.getY() < 144 ? floor : cover).defaultBlockState());
                        }
                        case "setBlock" -> {
                            var pos = ((BlockPos) args[0]).immutable();
                            assertEquals(144, pos.getY());
                            assertTrue(inside.test(pos));
                            assertSame(Blocks.AIR, cover);
                            assertNull(plants.put(pos, (BlockState) args[1]));
                            yield true;
                        }
                        default -> throw new AssertionError(method);
                    });
            var placer = new FeaturePlacer(level, generator);
            for (int i = 0; i < width; i++) for (int j = 0; j < width; j++) {
                int x = 16 * (i - width / 2), z = 16 * (j - width / 2);
                random.setFeatureSeed(random.setDecorationSeed(seed, x, z), 0, STEP);
                placer.placeWithBiomeCheck(patch, random, new BlockPos(x, generator.getMinY(), z));
            }
        }
    }
}
