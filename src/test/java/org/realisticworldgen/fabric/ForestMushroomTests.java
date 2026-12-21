package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.TreeHollows;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class ForestMushroomTests {
    static final PlanetConfig CONFIG = PlanetConfig.Size.SMALL.config();
    static final ForestMushrooms.Stand WET = new ForestMushrooms.Stand(144, .7, 1);

    static long opportunity(int cx) {
        for (long seed = 0; seed < 10000; seed++)
            if (Noise.unit(ForestMushrooms.key(CONFIG, seed, cx, 0)) < .02) return seed;
        throw new AssertionError();
    }

    @Test void wetFloorNeedsShadeAndSkipsHeavyVanillaFeatures() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var heavy = new java.util.HashSet<ResourceKey<Biome>>();
        for (var h : survey.biomes.listElements().toList())
            if (ForestMushrooms.heavyFloor(h)) heavy.add(h.key());
        assertEquals(Set.of(Biomes.DARK_FOREST, Biomes.DAPPLED_FOREST, Biomes.TAIGA,
                Biomes.SNOWY_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA,
                Biomes.SWAMP, Biomes.MUSHROOM_FIELDS), heavy);
        long seed = opportunity(0);
        var floor = new Plot(survey, 0, Biomes.FOREST, 3);
        assertFalse(floor.run(seed, WET).isEmpty());
        assertTrue(floor.run(seed, new ForestMushrooms.Stand(144, .54, 1)).isEmpty());
        assertTrue(floor.run(seed, new ForestMushrooms.Stand(140, .7, 1)).isEmpty());
        assertTrue(new Plot(survey, 0, Biomes.BIRCH_FOREST, 2).run(seed, WET).isEmpty());
        assertTrue(new Plot(survey, 0, Biomes.PLAINS, 3).run(seed, WET).isEmpty());
        for (var key : heavy) assertTrue(new Plot(survey, 0, key, 3).run(seed, WET).isEmpty(), key.toString());
    }

    @Test void stumpAndSnagBypassOnlyTheFloorExclusion() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        long seed = opportunity(0);
        var stump = new Plot(survey, 0, Biomes.TAIGA, 0);
        stump.stump(8, Blocks.BIRCH_LOG);
        assertTrue(stump.run(seed, WET).isEmpty());
        stump.stump(8, Blocks.OAK_LOG);
        var sites = stump.run(seed, WET);
        assertFalse(sites.isEmpty());
        assertEquals(sites, stump.run(seed, WET));
        assertTrue(stump.getBlockState(new BlockPos(10, 146, 8)).isAir());
        assertTrue(stump.getBlockState(new BlockPos(10, 145, 8)).is(Blocks.OAK_LOG));
        var snag = new Plot(survey, 0, Biomes.DARK_FOREST, 0);
        for (int y = 145; y <= 150; y++)
            snag.setBlockState(new BlockPos(8, y, 8), Blocks.OAK_LOG.defaultBlockState(), 0);
        assertTrue(snag.run(seed, WET).isEmpty());
        snag.setBlockState(new BlockPos(8, 150, 8), Blocks.STRIPPED_OAK_LOG.defaultBlockState(), 0);
        assertFalse(snag.run(seed, WET).isEmpty());
        var structure = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        snag.addReferenceForStructure(structure, 0L);
        assertTrue(snag.run(seed, WET).isEmpty());
    }

    @Test void humidityAndShadeChangeFrequencyAndDeadWoodHasMoreRedCaps() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var wood = new Ecoregions.Region(Ecoregions.Zone.COOL_FOREST, 2, .6, 0, 0, 0, 0, 0);
        assertEquals(1, TreeHollows.rate(wood, .7));
        var floor = new Plot(survey, 0, Biomes.FOREST, 3);
        var stump = new Plot(survey, 0, Biomes.TAIGA, 3);
        stump.stump(8, Blocks.OAK_LOG);
        var young = new ForestMushrooms.Stand(144, .7, 0);
        int mature = 0, fresh = 0, dead = 0, floorCaps = 0, floorRed = 0, stumpCaps = 0, stumpRed = 0;
        for (int seed = 0; seed < 512; seed++) {
            var shaded = floor.run(seed, WET);
            var fallen = stump.run(seed, WET);
            if (!shaded.isEmpty()) mature++;
            if (!fallen.isEmpty()) dead++;
            if (!floor.run(seed, young).isEmpty()) fresh++;
            floorCaps += shaded.size();
            stumpCaps += fallen.size();
            floorRed += java.util.Collections.frequency(shaded.values(), Blocks.RED_MUSHROOM);
            stumpRed += java.util.Collections.frequency(fallen.values(), Blocks.RED_MUSHROOM);
        }
        assertTrue(fresh > 0 && fresh < 35);
        assertTrue(mature > 70 && mature < 135);
        assertTrue(dead > 250 && dead < 360);
        assertEquals(.25, (double) floorRed / floorCaps, .10);
        assertEquals(.50, (double) stumpRed / stumpCaps, .10);
    }

    @Test void shadedStumpMovesOneCapWithoutGrowingTheCluster() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var stump = new Plot(survey, -1, Biomes.TAIGA, 3);
        stump.stump(8, Blocks.OAK_LOG);
        var cap = new BlockPos(-8, 146, 8);
        long seed = opportunity(-1);
        var beside = stump.run(seed, WET, 12);
        assertFalse(beside.isEmpty());
        assertFalse(beside.containsKey(cap)); // no trustworthy light yet
        stump.setLightCorrect(true);
        assertEquals(beside, stump.run(seed, WET, 13));
        int moved = 0;
        for (int s = 0; s < 128; s++) {
            var bright = stump.run(s, WET, 13);
            var shaded = stump.run(s, WET, 12);
            assertEquals(bright.size(), shaded.size());
            assertEquals(java.util.Collections.frequency(bright.values(), Blocks.RED_MUSHROOM),
                    java.util.Collections.frequency(shaded.values(), Blocks.RED_MUSHROOM));
            if (shaded.containsKey(cap)) {
                moved++;
                assertEquals(1, shaded.keySet().stream().filter(p -> !bright.containsKey(p)).count());
                assertTrue(shaded.keySet().stream().anyMatch(p -> p.distManhattan(cap.below()) == 1));
            } else assertEquals(bright, shaded);
        }
        assertTrue(moved > 20);
        assertEquals(stump.run(seed, WET, 12), stump.run(seed, WET, 12));
        assertFalse(stump.run(seed, new ForestMushrooms.Stand(143, .7, 1), 12).containsKey(cap));
        stump.setBlockState(cap.above(3), Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(BlockStateProperties.PERSISTENT, true), 0);
        assertFalse(stump.run(seed, WET, 0).containsKey(cap));
        stump.setBlockState(cap.above(3), Blocks.OAK_LEAVES.defaultBlockState(), 0);
        stump.setBlockState(cap, Blocks.CHEST.defaultBlockState(), 0);
        assertTrue(stump.run(seed, WET, 0).isEmpty());
        assertTrue(stump.getBlockState(cap).is(Blocks.CHEST));
    }

    @Test void seamBiomeAndOccupiedFloorGuards() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        long seed = opportunity(-1);
        var plot = new Plot(survey, -1, Biomes.TAIGA, 0);
        plot.stump(0, Blocks.OAK_LOG);
        var west = plot.run(seed, WET);
        assertFalse(west.isEmpty());
        var east = new Plot(survey, 0, Biomes.FOREST, 3);
        var right = east.run(opportunity(0), WET);
        assertEquals(right, east.run(opportunity(0), WET));
        assertEquals(west, plot.run(seed, WET));
        var wood = survey.biomes.get(Biomes.TAIGA).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        plot.fillBiomes((x, y, z) -> x < -12 ? plains : wood);
        assertTrue(plot.run(seed, WET).isEmpty());
        for (var block : Set.of(Blocks.CHEST, Blocks.SWEET_BERRY_BUSH, Blocks.WATER, Blocks.RED_MUSHROOM)) {
            var protectedPlot = new Plot(survey, 0, Biomes.FOREST, 3);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
                protectedPlot.setBlockState(new BlockPos(x, 145, z), block.defaultBlockState(), 0);
            assertTrue(protectedPlot.run(opportunity(0), WET).isEmpty());
        }
    }

    static final class Plot extends ProtoChunk {
        final int x0;
        final Map<BlockPos, BlockState> before = new HashMap<>();
        final Map<BlockPos, Block> caps = new HashMap<>();
        boolean recording;

        Plot(BiomeSurvey survey, int cx, ResourceKey<Biome> biome, int layers) {
            super(new ChunkPos(cx, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            x0 = cx * 16;
            var holder = survey.biomes.get(biome).orElseThrow();
            fillBiomes((x, y, z) -> holder);
            setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = x0; x < x0 + 16; x++) for (int z = 0; z < 16; z++) {
                var p = new BlockPos(x, 144, z);
                setBlockState(p.below(), Blocks.DIRT.defaultBlockState(), 0);
                setBlockState(p, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
                for (int i = 0; i < layers; i++)
                    setBlockState(p.above(5 + i), Blocks.OAK_LEAVES.defaultBlockState(), 0);
            }
        }

        void stump(int x, Block fallen) {
            setBlockState(new BlockPos(x0 + x, 145, 8), Blocks.OAK_LOG.defaultBlockState(), 0);
            setBlockState(new BlockPos(x0 + x + 2, 145, 8),
                    fallen.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 0);
        }

        Map<BlockPos, Block> run(long seed, ForestMushrooms.Stand stand) {
            return run(seed, stand, 15);
        }

        Map<BlockPos, Block> run(long seed, ForestMushrooms.Stand stand, int light) {
            Heights.top(this, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, 0);
            Heights.top(this, Heightmap.Types.WORLD_SURFACE, x0, 0);
            recording = true;
            ForestMushrooms.place(CONFIG, this, seed, (x, z) -> stand, p -> {
                assertEquals(getPos().pack(), ChunkPos.pack(p));
                assertEquals(146, p.getY());
                return light;
            });
            recording = false;
            assertTrue(caps.isEmpty() || caps.size() >= 2 && caps.size() <= 7);
            assertTrue(before.size() - caps.size() <= 3);
            var result = Map.copyOf(caps);
            before.forEach((p, s) -> setBlockState(p, s, 0));
            before.clear();
            caps.clear();
            return result;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            if (recording) assertEquals(getPos().pack(), ChunkPos.pack(p));
            return super.getBlockState(p);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            if (recording) {
                var current = getBlockState(p);
                assertNull(before.put(p.immutable(), current));
                if (state.is(Blocks.PODZOL)) {
                    assertTrue(current.is(Blocks.GRASS_BLOCK));
                    assertTrue(getBlockState(p.above()).is(Blocks.AIR));
                } else {
                    assertTrue(current.is(Blocks.AIR));
                    assertTrue(state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM));
                    if (p.getY() == 146) {
                        var log = getBlockState(p.below());
                        assertTrue(log.is(Blocks.OAK_LOG));
                        assertEquals(Direction.Axis.Y, log.getValue(BlockStateProperties.AXIS));
                    } else {
                        assertEquals(145, p.getY());
                        assertTrue(getBlockState(p.below()).is(BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT));
                    }
                    caps.put(p.immutable(), state.getBlock());
                }
            }
            return super.setBlockState(p, state, flags);
        }
    }
}
