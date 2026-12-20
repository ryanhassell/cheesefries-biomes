package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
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

class StoneForestBambooTests {
    private static final int STEP = GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
    private static final Identifier LIGHT = Identifier.parse("minecraft:bamboo_light");

    @Test void lightBambooSharesTheExistingSeedAndStaysOffRockAndOccupiedGround() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var forest = survey.biomes.get(Identifier.parse("realistic_worldgen:stone_forest")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                    .resolve(PRESETS + size + ".json")));
            var possible = List.copyOf(generator.getBiomeSource().possibleBiomes());
            assertTrue(possible.contains(forest));
            var plants = generator.getBiomeGenerationSettings(forest).features().get(STEP);
            var entries = plants.stream().filter(f -> f.is(LIGHT)).toList();
            assertEquals(1, entries.size(), size);
            var bamboo = entries.getFirst().value();
            assertTrue(bamboo.feature().is(Identifier.parse("minecraft:bamboo_no_podzol")));

            // The entry is shared with Tower Karst. Verify that removing just this
            // reference leaves every existing placement in exactly the same slot.
            var with = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> generator.getBiomeGenerationSettings(b).features(), true);
            var without = FeatureSorter.buildFeaturesPerStep(possible, b -> {
                var stages = new ArrayList<>(generator.getBiomeGenerationSettings(b).features());
                if (b == forest) stages.set(STEP, HolderSet.direct(plants.stream().filter(f -> !f.is(LIGHT)).toList()));
                return stages;
            }, true);
            for (int i = 0; i < without.size(); i++)
                assertEquals(without.get(i).features(), with.get(i).features(), size + " step " + i);

            int index = with.get(STEP).indexMapping().applyAsInt(bamboo);
            int roots = 0;
            for (int chunk = 0; chunk < 128; chunk++) {
                var origin = new BlockPos(-7376 + chunk * 16, generator.getMinY(), -1584);
                if (!grow(generator, bamboo, index, origin, forest, Blocks.COARSE_DIRT, Blocks.AIR)) continue;
                roots++;
                assertFalse(grow(generator, bamboo, index, origin, forest, Blocks.CALCITE, Blocks.AIR));
                assertFalse(grow(generator, bamboo, index, origin, forest, Blocks.MOSS_BLOCK, Blocks.FERN));
                assertFalse(grow(generator, bamboo, index, origin, forest, Blocks.COARSE_DIRT, Blocks.WATER));
                assertFalse(grow(generator, bamboo, index, origin, plains, Blocks.COARSE_DIRT, Blocks.AIR));
            }
            assertTrue(roots >= 16 && roots <= 48, size + " roots " + roots);
        }
    }

    private static boolean grow(PlanetChunkGenerator generator, PlacedFeature bamboo, int index,
                                BlockPos origin, Holder<Biome> biome, Block floor, Block cover) {
        var random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        random.setFeatureSeed(random.setDecorationSeed(847L, origin.getX(), origin.getZ()), index, STEP);
        Map<BlockPos, BlockState> placed = new HashMap<>();
        var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getMinY" -> generator.getMinY();
                    case "getMaxY" -> generator.getMinY() + generator.getGenDepth() - 1;
                    case "getHeight" -> {
                        if (args == null) yield generator.getGenDepth();
                        assertEquals(Heightmap.Types.MOTION_BLOCKING, args[0]);
                        yield cover == Blocks.WATER ? 145 : 144;
                    }
                    case "getBiome" -> biome;
                    case "isEmptyBlock", "getBlockState", "getFluidState" -> {
                        var p = (BlockPos) args[0];
                        var block = p.getY() < 144 ? floor : p.getY() == 144 ? cover : Blocks.AIR;
                        var state = placed.getOrDefault(p, block.defaultBlockState());
                        yield switch (method.getName()) {
                            case "getBlockState" -> state;
                            case "getFluidState" -> state.getFluidState();
                            default -> state.isAir();
                        };
                    }
                    case "setBlock" -> {
                        var p = ((BlockPos) args[0]).immutable();
                        var state = (BlockState) args[1];
                        assertTrue(state.is(Blocks.BAMBOO));
                        assertEquals(origin.getX() >> 4, p.getX() >> 4);
                        assertEquals(origin.getZ() >> 4, p.getZ() >> 4);
                        assertTrue(p.getY() >= 144 && (p.getY() > 144 || cover == Blocks.AIR));
                        placed.put(p, state);
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });
        new FeaturePlacer(level, generator).placeWithBiomeCheck(bamboo, random, origin);
        if (placed.isEmpty()) return false;
        var base = placed.keySet().iterator().next().atY(144);
        assertTrue(placed.size() >= 6 && placed.size() <= 17);
        for (int y = 0; y < placed.size(); y++) {
            var p = base.above(y);
            assertTrue(placed.containsKey(p) && placed.get(p).canSurvive(level, p));
        }
        return true;
    }
}
