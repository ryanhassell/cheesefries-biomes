package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class StonyDesertBloomTests {
    private static final Identifier BLOOM = Identifier.parse("realistic_worldgen:stony_desert_bloom");
    // Worldgen has already laid the pavement and dry grass. Appending after the two
    // monster rooms leaves their seeds and the entire vegetation order intact.
    private static final int STEP = GenerationStep.Decoration.UNDERGROUND_STRUCTURES.ordinal();

    @Test void onlyStonyDesertGainsOneSurfaceSampleAndAllExistingSeedsStayPut() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var desert = survey.biomes.get(Identifier.parse("realistic_worldgen:stony_desert")).orElseThrow();
        var neighbor = survey.biomes.get(Identifier.parse("realistic_worldgen:hyperarid_desert")).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                    .resolve(PRESETS + size + ".json")));
            generator.validate();
            var possible = List.copyOf(generator.getBiomeSource().possibleBiomes());
            assertTrue(possible.contains(desert), size);
            for (var biome : possible) {
                long entries = generator.getBiomeGenerationSettings(biome).features().stream()
                        .flatMap(HolderSet::stream).filter(f -> f.is(BLOOM)).count();
                assertEquals(biome == desert ? 1 : 0, entries, size + " " + biome.unwrapKey());
            }
            var local = generator.getBiomeGenerationSettings(desert).features().get(STEP);
            var bloom = local.stream().filter(f -> f.is(BLOOM)).findFirst().orElseThrow().value();
            var with = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> generator.getBiomeGenerationSettings(b).features(), true);
            var without = FeatureSorter.buildFeaturesPerStep(possible, b -> {
                var stages = new ArrayList<>(generator.getBiomeGenerationSettings(b).features());
                if (b == desert) stages.set(STEP, HolderSet.direct(local.stream().filter(f -> !f.is(BLOOM)).toList()));
                return stages;
            }, true);
            for (int i = 0; i < without.size(); i++) {
                var expected = new ArrayList<>(without.get(i).features());
                if (i == STEP) expected.add(bloom);
                assertEquals(expected, with.get(i).features(), size + " step " + i);
            }

            var hit = sample(generator, bloom, Blocks.SAND, Blocks.AIR, pos -> desert);
            assertNotNull(hit, size);
            assertEquals(hit, sample(generator, bloom, Blocks.SAND, Blocks.AIR,
                    pos -> pos.equals(hit) ? desert : neighbor));
            assertNull(sample(generator, bloom, Blocks.SAND, Blocks.AIR,
                    pos -> pos.equals(hit) ? neighbor : desert));
            for (var ground : List.of(Blocks.GRAVEL, Blocks.STONE, Blocks.RED_SAND, Blocks.DIRT, Blocks.TERRACOTTA))
                assertNull(sample(generator, bloom, ground, Blocks.AIR, pos -> desert));
            for (var cover : List.of(Blocks.SHORT_DRY_GRASS, Blocks.TALL_DRY_GRASS,
                    Blocks.DEAD_BUSH, Blocks.WATER, Blocks.CHEST))
                assertNull(sample(generator, bloom, Blocks.SAND, cover, pos -> desert));
        }
    }

    private static BlockPos sample(PlanetChunkGenerator generator, PlacedFeature bloom, Block ground, Block cover,
                                   Function<BlockPos, Holder<Biome>> biome) {
        var origin = new BlockPos(-6512, generator.getMinY(), -1440);
        var result = new AtomicReference<BlockPos>();
        var samples = new AtomicInteger();
        var random = RandomSource.create(99L);
        var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getMinY" -> generator.getMinY();
                    case "getMaxY" -> generator.getMinY() + generator.getGenDepth() - 1;
                    case "getHeight" -> {
                        if (args == null) yield generator.getGenDepth();
                        assertEquals(1, samples.incrementAndGet());
                        assertEquals(Heightmap.Types.WORLD_SURFACE, args[0]);
                        yield 168;
                    }
                    case "getRandom" -> random;
                    case "getBiome" -> biome.apply((BlockPos) args[0]);
                    case "getBlockState" -> switch (((BlockPos) args[0]).getY()) {
                        case 167 -> ground.defaultBlockState();
                        case 168 -> cover.defaultBlockState();
                        default -> Blocks.AIR.defaultBlockState();
                    };
                    case "setBlock" -> {
                        var pos = ((BlockPos) args[0]).immutable();
                        assertEquals(168, pos.getY());
                        assertEquals(origin.getX() >> 4, pos.getX() >> 4);
                        assertEquals(origin.getZ() >> 4, pos.getZ() >> 4);
                        assertEquals(Blocks.CACTUS_FLOWER.defaultBlockState(), (BlockState) args[1]);
                        assertNull(result.getAndSet(pos));
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });
        new FeaturePlacer(level, generator).placeWithBiomeCheck(bloom, random, origin);
        assertEquals(1, samples.get());
        return result.get();
    }
}
