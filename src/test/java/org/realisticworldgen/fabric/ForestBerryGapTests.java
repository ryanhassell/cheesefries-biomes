package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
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
import org.realisticworldgen.planet.PlanetConfig;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class ForestBerryGapTests {
    private static final ResourceKey<Biome> THAW = ResourceKey.create(Registries.BIOME,
            Identifier.parse("realistic_worldgen:thermokarst"));
    static final PlanetConfig CONFIG = PlanetConfig.Size.SMALL.config();
    static final Ecoregions.Region WOOD = region(Ecoregions.Zone.COOL_WOODLAND, 2);

    static Ecoregions.Region region(Ecoregions.Zone zone, int band) {
        return new Ecoregions.Region(zone, band, .3, 0, 0, 0, 0, 0);
    }

    @Test void actualWoodsAndVanillaBerryRefusals() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var allowed = Set.of(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST,
                Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.WINDSWEPT_FOREST, THAW);
        assertEquals(Biomes.BIRCH_FOREST, EcoregionBiomes.of(WOOD));
        assertEquals(Biomes.FOREST, EcoregionBiomes.of(region(Ecoregions.Zone.COOL_FOREST, 2)));
        assertEquals(Biomes.WINDSWEPT_FOREST, EcoregionBiomes.of(region(Ecoregions.Zone.MONTANE_WOODLAND, 2)));
        assertEquals(.4, ForestBerryGaps.weight(region(Ecoregions.Zone.WARM_FOREST, 3)));
        assertEquals(0, ForestBerryGaps.weight(region(Ecoregions.Zone.WARM_SWAMP, 3)));
        assertEquals(0, ForestBerryGaps.weight(region(Ecoregions.Zone.RIPARIAN, 3)));
        assertEquals(1, ForestBerryGaps.weight(region(Ecoregions.Zone.RIPARIAN, 2)));
        var berries = new java.util.HashSet<ResourceKey<Biome>>();
        for (var biome : survey.biomes.listElements().toList()) {
            assertEquals(allowed.contains(biome.key()), ForestBerryGaps.eligible(biome), biome.key().toString());
            for (var step : biome.value().getGenerationSettings().features()) for (var feature : step)
                if (feature.unwrapKey().orElseThrow().identifier().getPath().startsWith("patch_berry_"))
                    berries.add(biome.key());
        }
        assertEquals(Set.of(Biomes.TAIGA, Biomes.SNOWY_TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA,
                Biomes.OLD_GROWTH_SPRUCE_TAIGA), berries);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json");
            var settings = read(preset);
            var source = survey.decode(settings).getBiomeSource();
            for (var key : allowed) assertTrue(source.possibleBiomes().contains(survey.biomes.get(key).orElseThrow()));
            var slots = settings.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(slots.remove("thermokarst"));
            var legacy = survey.decode(settings);
            legacy.validate();
            assertFalse(legacy.getBiomeSource().possibleBiomes().contains(survey.biomes.get(THAW).orElseThrow()));
        }
    }

    @Test void gapsRespectTerrainCanopyStructuresAndBoundaries() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var plot = new Plot(survey, -99, 0, true);
        var first = plot.run(847);
        assertTrue(first.size() >= 3 && first.size() <= 12);
        assertTrue(first.containsValue(3));
        assertEquals(first, new Plot(survey, -99, 0, true).run(847));
        assertTrue(new Plot(survey, -99, 0, false).run(847).isEmpty());

        var structure = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        var protectedPlot = new Plot(survey, -99, 0, true);
        protectedPlot.addReferenceForStructure(structure, 0L);
        assertTrue(protectedPlot.run(847).isEmpty());

        var taiga = survey.biomes.get(Biomes.TAIGA).orElseThrow();
        var birch = survey.biomes.get(Biomes.BIRCH_FOREST).orElseThrow();
        var edge = new Plot(survey, -99, 0, true);
        edge.fillBiomes((x, y, z) -> x < edge.x0 + 8 ? birch : taiga);
        var clipped = edge.run(847);
        assertFalse(clipped.isEmpty());
        assertTrue(clipped.keySet().stream().allMatch(p -> p.getX() < edge.x0 + 8));
        var excluded = new Plot(survey, -99, 0, true);
        excluded.fillBiomes((x, y, z) -> taiga);
        assertTrue(excluded.run(847).isEmpty());

        for (var block : List.of(Blocks.OAK_LEAVES, Blocks.CHEST, Blocks.SHORT_GRASS, Blocks.WATER, Blocks.STONE)) {
            var busy = new Plot(survey, -99, 0, true);
            int h = block == Blocks.OAK_LEAVES ? 150 : 145;
            for (int x = 2; x < 14; x++) for (int z = 2; z < 14; z++)
                busy.setBlockState(new BlockPos(busy.x0 + x, h, z), block.defaultBlockState(), 0);
            assertTrue(busy.run(847).isEmpty(), block.toString());
        }
        var steep = new Plot(survey, -99, 0, true);
        assertTrue(steep.run(847, new ForestBerryGaps.Stand(141, WOOD)).isEmpty());
        assertTrue(steep.run(847, new ForestBerryGaps.Stand(144, region(Ecoregions.Zone.COOL_STEPPE, 2))).isEmpty());
    }

    @Test void clippedClumpCannotJumpAnObstructedRow() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        // Seed 99 at (-2,-16) selects a north tip connected by just one diagonal.
        var bridge = new BlockPos(-25, 145, -246);
        var tip = new BlockPos(-24, 145, -247);
        var expected = new HashMap<>(new Plot(survey, -2, -16, true).run(99));
        assertEquals(7, expected.size());
        assertEquals(3, expected.remove(bridge));
        assertEquals(3, expected.remove(tip));

        var canopy = new Plot(survey, -2, -16, true);
        canopy.setBlockState(bridge.above(4), Blocks.SPRUCE_LEAVES.defaultBlockState(), 0);
        assertEquals(expected, canopy.run(99));
        assertTrue(canopy.getBlockState(bridge.above(4)).is(Blocks.SPRUCE_LEAVES));
        // If cutting the tip leaves just a row, drop the clump without trying a new centre.
        var row = new Plot(survey, -2, -16, true);
        row.setBlockState(bridge.above(4), Blocks.SPRUCE_LEAVES.defaultBlockState(), 0);
        for (int x = row.x0; x < row.x0 + 16; x++)
            row.setBlockState(new BlockPos(x, 145, -244), Blocks.SHORT_GRASS.defaultBlockState(), 0);
        assertTrue(row.run(99).isEmpty());

        for (var obstacle : List.of(Blocks.WATER, Blocks.STONE, Blocks.BIRCH_PLANKS)) {
            var plot = new Plot(survey, -2, -16, true);
            int y = obstacle == Blocks.WATER ? 144 : 145;
            for (int x = plot.x0; x < plot.x0 + 16; x++)
                plot.setBlockState(new BlockPos(x, y, -246), obstacle.defaultBlockState(), 0);
            assertEquals(expected, plot.run(99), obstacle.toString());
            assertTrue(plot.getBlockState(bridge.atY(y)).is(obstacle));
            assertTrue(plot.getBlockState(tip).isAir());
        }
    }

    @Test void montaneGapsRequireWildCrownsAndUnbuiltGround() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var mountain = new ForestBerryGaps.Stand(144, region(Ecoregions.Zone.MONTANE_WOODLAND, 2));
        var leaves = Blocks.SPRUCE_LEAVES.defaultBlockState();
        assertTrue(montane(survey, Blocks.AIR.defaultBlockState()).run(847, mountain).isEmpty());
        assertTrue(montane(survey, leaves.setValue(BlockStateProperties.PERSISTENT, true)).run(847, mountain).isEmpty());
        assertTrue(montane(survey, Blocks.OAK_LEAVES.defaultBlockState()).run(847, mountain).isEmpty());
        var edge = montane(survey, leaves);
        var taiga = survey.biomes.get(Biomes.TAIGA).orElseThrow();
        var wood = survey.biomes.get(Biomes.WINDSWEPT_FOREST).orElseThrow();
        edge.fillBiomes((x, y, z) -> x < edge.x0 + 4 ? taiga : wood);
        assertTrue(edge.run(847, mountain).isEmpty()); // only trunk is in the adjacent biome
        var plot = montane(survey, leaves);
        for (int band : List.of(1, 4)) {
            var outside = new ForestBerryGaps.Stand(144, region(Ecoregions.Zone.MONTANE_WOODLAND, band));
            assertTrue(plot.run(847, outside).isEmpty());
        }
        assertTrue(plot.run(847).isEmpty()); // wrong ecoregion
        plot.setInhabitedTime(1);
        assertTrue(plot.run(847, mountain).isEmpty());
        for (var block : List.of(Blocks.OAK_PLANKS, Blocks.OAK_FENCE, Blocks.OAK_SLAB, Blocks.SPRUCE_STAIRS, Blocks.CHEST)) {
            var built = montane(survey, leaves);
            var guard = new BlockPos(built.x0 + 4, 145, 8);
            built.setBlockState(guard, block.defaultBlockState(), 0);
            assertTrue(built.run(847, mountain).isEmpty(), block.toString());
            assertTrue(built.getBlockState(guard).is(block));
        }
        assertTrue(montane(survey, leaves).run(847, mountain).size() >= 3);
    }

    private static Plot montane(BiomeSurvey survey, BlockState crown) {
        var plot = new Plot(survey, -99, 0, false);
        var wood = survey.biomes.get(Biomes.WINDSWEPT_FOREST).orElseThrow();
        plot.fillBiomes((x, y, z) -> wood);
        var foot = new BlockPos(plot.x0 + 1, 145, 8);
        for (int h = 0; h < 6; h++)
            plot.setBlockState(foot.above(h), Blocks.SPRUCE_LOG.defaultBlockState(), 0);
        plot.setBlockState(foot.above(6), crown, 0);
        return plot;
    }

    @Test void thawGapsNeedLivingSpruceAndDryBorealSoil() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var key = ResourceKey.create(Registries.BLOCK, Identifier.parse("realistic_worldgen:frozen_peat"));
        var peat = Holder.Reference.createStandAlone(BuiltInRegistries.BLOCK, key);
        assertTrue(ForestBerryGaps.thawSoil(Blocks.PODZOL.defaultBlockState(), peat));
        assertFalse(ForestBerryGaps.thawSoil(Blocks.MUD.defaultBlockState(), peat));
        assertFalse(ForestBerryGaps.thawSoil(Blocks.PODZOL.defaultBlockState(), Blocks.ICE.builtInRegistryHolder()));
        var stand = new ForestBerryGaps.Stand(144, region(Ecoregions.Zone.BOREAL_TAIGA, 1));
        var leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(BlockStateProperties.DISTANCE, 1);
        var first = thaw(survey, leaves).run(847, stand);
        assertTrue(first.size() >= 3 && first.size() <= 12);
        assertTrue(first.containsValue(3));
        assertEquals(first, thaw(survey, leaves).run(847, stand));
        assertEquals(first, thaw(survey, leaves).run(847,
                new ForestBerryGaps.Stand(144, region(Ecoregions.Zone.BOREAL_CLOSED, 1))));
        for (var crown : List.of(Blocks.AIR.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(),
                leaves.setValue(BlockStateProperties.PERSISTENT, true)))
            assertTrue(thaw(survey, crown).run(847, stand).isEmpty());

        var plot = thaw(survey, leaves);
        for (var zone : List.of(Ecoregions.Zone.BOREAL_OPEN, Ecoregions.Zone.BOREAL_STEPPE, Ecoregions.Zone.MARSH))
            assertTrue(plot.run(847, new ForestBerryGaps.Stand(144, region(zone, 1))).isEmpty());
        assertTrue(plot.run(847, new ForestBerryGaps.Stand(147, stand.region())).isEmpty());
        assertTrue(plot.run(847).isEmpty());
        var local = survey.biomes.get(THAW).orElseThrow();
        var taiga = survey.biomes.get(Biomes.TAIGA).orElseThrow();
        plot.fillBiomes((x, y, z) -> x < plot.x0 + 4 ? taiga : local);
        assertTrue(plot.run(847, stand).isEmpty());
        for (var block : List.of(Blocks.WATER, Blocks.MUD, Blocks.COARSE_DIRT, Blocks.GRASS_BLOCK)) {
            var bank = thaw(survey, leaves);
            for (int x = 2; x < 14; x++) for (int z = 2; z < 14; z++)
                bank.setBlockState(new BlockPos(bank.x0 + x, 144, z), block.defaultBlockState(), 0);
            assertTrue(bank.run(847, stand).isEmpty());
        }
        var built = thaw(survey, leaves);
        built.setBlockState(new BlockPos(built.x0 + 6, 145, 6), Blocks.SPRUCE_PLANKS.defaultBlockState(), 0);
        assertTrue(built.run(847, stand).isEmpty());
    }

    private static Plot thaw(BiomeSurvey survey, BlockState leaves) {
        var plot = montane(survey, Blocks.AIR.defaultBlockState());
        var wood = survey.biomes.get(THAW).orElseThrow();
        plot.fillBiomes((x, y, z) -> wood);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            plot.setBlockState(new BlockPos(plot.x0 + x, 144, z), Blocks.PODZOL.defaultBlockState(), 0);
        plot.setBlockState(new BlockPos(plot.x0 + 2, 148, 8), leaves, 0);
        return plot;
    }

    @Test void sparseMixedAgeClumpsAreIndependentOfTraversalOrder() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var forward = new HashMap<BlockPos, Integer>();
        var reverse = new HashMap<BlockPos, Integer>();
        int clumps = 0;
        for (int i = 0; i < 1024; i++) {
            int x = i % 32 - 16, z = i / 32 - 16;
            if (ForestBerryGaps.candidate(CONFIG, 847, x, z) < 0) continue;
            var placed = new Plot(survey, x, z, true).run(847);
            if (placed.isEmpty()) continue;
            assertTrue(placed.size() >= 3 && placed.size() <= 12);
            assertTrue(placed.keySet().stream().map(BlockPos::getX).distinct().count() > 1);
            assertTrue(placed.keySet().stream().map(BlockPos::getZ).distinct().count() > 1);
            forward.putAll(placed);
            clumps++;
        }
        for (int i = 1023; i >= 0; i--) {
            int x = i % 32 - 16, z = i / 32 - 16;
            if (ForestBerryGaps.candidate(CONFIG, 847, x, z) >= 0)
                reverse.putAll(new Plot(survey, x, z, true).run(847));
        }
        assertEquals(forward, reverse);
        assertEquals(Set.of(0, 1, 2, 3), Set.copyOf(forward.values()));
        assertTrue(clumps >= 21 && clumps <= 61);
    }

    @Test void canonicalCellSpacingAndWrap() {
        var wrapped = new PlanetConfig(4096, 64, 16, .7, 1, .45, 63, PlanetConfig.Topology.WRAPPED, true);
        int selected = 0;
        for (int x = -32; x < 32; x++) for (int z = -32; z < 32; z++) {
            long key = ForestBerryGaps.candidate(wrapped, 847, x, z);
            assertEquals(key, ForestBerryGaps.candidate(wrapped, 847, x + 256, z - 256));
            if (key < 0) continue;
            selected++;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                if (dx != 0 || dz != 0) assertEquals(-1, ForestBerryGaps.candidate(wrapped, 847, x + dx, z + dz));
        }
        assertTrue(selected >= 80 && selected <= 165);
        var cube = new PlanetConfig(4096, 64, 16, .7, 1, .45, 63, PlanetConfig.Topology.CUBE, true);
        for (int z = -128; z < 128; z++) {
            assertEquals(-1, ForestBerryGaps.candidate(cube, 847, 127, z));
            assertEquals(-1, ForestBerryGaps.candidate(CONFIG, 847, 512, z));
        }
    }

    static final class Plot extends ProtoChunk {
        final int x0, z0;
        Map<BlockPos, Integer> writes;

        Plot(BiomeSurvey survey, int cx, int cz, boolean tree) {
            super(new ChunkPos(cx, cz), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            x0 = cx * 16;
            z0 = cz * 16;
            var wood = survey.biomes.get(Biomes.BIRCH_FOREST).orElseThrow();
            fillBiomes((x, y, z) -> wood);
            setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                var p = new BlockPos(x0 + x, 144, z0 + z);
                setBlockState(p.below(), Blocks.DIRT.defaultBlockState(), 0);
                setBlockState(p, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
            }
            if (tree) {
                for (int y = 145; y <= 150; y++)
                    setBlockState(new BlockPos(x0 + 1, y, z0 + 8), Blocks.BIRCH_LOG.defaultBlockState(), 0);
                setBlockState(new BlockPos(x0 + 1, 151, z0 + 8), Blocks.BIRCH_LEAVES.defaultBlockState(), 0);
            }
        }

        Map<BlockPos, Integer> run(long seed) {
            return run(seed, new ForestBerryGaps.Stand(144, WOOD));
        }

        Map<BlockPos, Integer> run(long seed, ForestBerryGaps.Stand stand) {
            Heights.top(this, Heightmap.Types.WORLD_SURFACE, x0, z0);
            Heights.top(this, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, z0);
            writes = new HashMap<>();
            ForestBerryGaps.place(CONFIG, this, seed, (x, z) -> stand);
            var result = writes;
            writes = null;
            return result;
        }

        @Override public BlockState getBlockState(BlockPos pos) {
            if (writes != null) assertEquals(getPos().pack(), ChunkPos.pack(pos));
            return super.getBlockState(pos);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            if (writes != null) {
                assertTrue(state.is(Blocks.SWEET_BERRY_BUSH));
                assertTrue(getBlockState(p).is(Blocks.AIR));
                var soil = getBiome(p.getX(), p.getY(), p.getZ()).is(THAW) ? Blocks.PODZOL : Blocks.GRASS_BLOCK;
                assertTrue(getBlockState(p.below()).is(soil));
                assertEquals(145, p.getY());
                int dx = p.getX() - x0 - 1, dz = p.getZ() - z0 - 8;
                assertTrue(dx * dx + dz * dz >= 16 && dx * dx + dz * dz <= 100);
                assertNull(writes.put(p.immutable(), state.getValue(SweetBerryBushBlock.AGE)));
            }
            return super.setBlockState(p, state, flags);
        }
    }
}
