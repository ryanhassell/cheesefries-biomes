package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetModel;

import static org.junit.jupiter.api.Assertions.*;

class BubbleLakeSeepTests {
    @Test void small104TrailRisesThroughSourceWaterAndStopsBelowTheIntactLid() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var lake = survey.biomes.get(BubbleLakeIce.LAKE).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var vent = new BlockPos(5248, 79, 4297);
        var chunk = new ProtoChunk(new ChunkPos(328, 268), UpgradeData.EMPTY, LevelHeightAccessor.create(64, 32),
                PalettedContainerFactory.create(survey.biomes), null);
        chunk.setPersistedStatus(ChunkStatus.FEATURES);
        chunk.fillBiomes((x,y,z) -> lake);
        BubbleLakeIce.Loaded loaded = (x,z) -> x == 328 && z == 268 ? chunk : null;
        for (var pos : List.of(vent, vent.east())) {
            chunk.setBlockState(pos.south(4), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
            chunk.setBlockState(pos.below(3), Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState(), 0);
            for (int i = 1; i <= 2; i++) chunk.setBlockState(pos.below(i), Blocks.WATER.defaultBlockState(), 0);
            chunk.setBlockState(pos, Blocks.ICE.defaultBlockState(), 0);
        }
        assertTrue(BubbleLakeSeep.siteAt(vent));
        assertFalse(BubbleLakeSeep.siteAt(vent.east()));
        assertNull(BubbleLakeSeep.trail(loaded, vent.east()));
        assertNull(BubbleLakeSeep.trail((x,z) -> null, vent));
        assertNull(BubbleLakeSeep.sample(loaded, vent));
        assertFalse(BubbleLakeSeep.opened(loaded, vent));
        var packet = BubbleLakeSeep.trail(loaded, vent.above());
        assertNotNull(packet);
        assertEquals(vent, packet.surface());
        assertEquals(3, packet.depth());
        for (int pulse = 0; pulse < 4; pulse++) {
            double y = packet.height(pulse);
            assertTrue(y > 77 && y < 79);
            assertTrue(chunk.getBlockState(BlockPos.containing(5248.5, y, 4297.5)).is(Blocks.WATER));
        }
        assertEquals(78.68, packet.height(3), 1e-8);
        chunk.fillBiomes((x,y,z) -> river);
        assertNull(BubbleLakeSeep.trail(loaded, vent));
        chunk.fillBiomes((x,y,z) -> lake);
        for (var invalid : List.of(Blocks.ICE.defaultBlockState(), Blocks.MUD.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1))) {
            chunk.setBlockState(vent.below(), invalid, 0);
            assertNull(BubbleLakeSeep.trail(loaded, vent));
        }
        chunk.setBlockState(vent.below(), Blocks.WATER.defaultBlockState(), 0);
        for (var cap : List.of(Blocks.BRITTLE_ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.GLASS)) {
            chunk.setBlockState(vent, cap.defaultBlockState(), 0);
            assertNull(BubbleLakeSeep.trail(loaded, vent));
        }
        chunk.setBlockState(vent, Blocks.AIR.defaultBlockState(), 0);
        assertTrue(BubbleLakeSeep.opened(loaded, vent));
        assertNotEquals(packet, BubbleLakeSeep.trail(loaded, vent));
        chunk.setBlockState(vent, Blocks.WATER.defaultBlockState(), 0);
        var open = BubbleLakeSeep.trail(loaded, vent);
        assertEquals(new BubbleLakeSeep(vent, 3), open);
        assertNotEquals(packet, open);
        assertEquals(79.68, open.height(3), 1e-8);
    }

    @Test void onlyIceStaggersSuccessiveBubblesWithinTheOriginalVent() {
        var vent = new BlockPos(5248, 79, 4297);
        var ice = new BubbleLakeSeep(vent, 3, true);
        var open = new BubbleLakeSeep(vent, 3);
        for (long start : new long[]{590, 790, 1270}) {
            double previous = 0;
            for (int pulse = 0; pulse < 4; pulse++) {
                long time = start + 2L * pulse;
                assertEquals(.08 * (Noise.unit(vent.asLong() ^ time) - .5), open.offset(start, pulse));
                double offset = ice.offset(start, pulse);
                assertTrue(Math.abs(offset) <= .04);
                if (pulse > 0) assertTrue(Math.abs(offset - previous) >= .05);
                previous = offset;
            }
        }
    }

    @Test void stableSitesThinWithSettingsAndNeverLeaveTheWater() {
        var places = new HashSet<BlockPos>();
        int bursts = 0, full = 0, reduced = 0;
        for (long t = 0; t < 16000; t++) {
            assertEquals(-1, BubbleLakeSeep.pulse(t, ParticleStatus.MINIMAL));
            if (BubbleLakeSeep.pulse(t, ParticleStatus.ALL) >= 0) full++;
            if (BubbleLakeSeep.pulse(t, ParticleStatus.DECREASED) >= 0) reduced++;
            if (t % 10 != 0) continue;
            var p = BubbleLakeSeep.candidate(-18, 96, -4, t);
            assertEquals(p, BubbleLakeSeep.candidate(-18, 96, -4, t));
            if (p != null) {
                places.add(p);
                bursts++;
            }
        }
        assertEquals(16, places.size());
        assertTrue(bursts > 960 && bursts < 1280);
        assertEquals(6400, full);
        assertEquals(3200, reduced);
        for (int depth = 1; depth <= 4; depth++) {
            var vent = new BubbleLakeSeep(new BlockPos(-1, 96, 0), depth);
            double prev = 97 - depth;
            for (int i = 0; i < 4; i++) {
                assertTrue(vent.height(i) > prev && vent.height(i) < 96.8);
                prev = vent.height(i);
            }
        }
    }

    @Test void loadedOrganicShelfAtSignedSeamStopsWhenIceArrives() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var lake = survey.biomes.get(BubbleLakeIce.LAKE).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(80, 32),
                PalettedContainerFactory.create(survey.biomes), null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(80, 32),
                PalettedContainerFactory.create(survey.biomes), null);
        west.fillBiomes((x,y,z) -> lake);
        east.fillBiomes((x,y,z) -> river);
        // FEATURES maintains WORLD_SURFACE as the test adds and removes covers.
        for (var chunk : List.of(west, east)) chunk.setPersistedStatus(ChunkStatus.FEATURES);
        // Real recurring site selected while watching from a different biome across x=0.
        var p = new BlockPos(-2, 96, 10);
        var bank = p.east(4);
        int[] reads = {0};
        BubbleLakeIce.Loaded loaded = (x,z) -> {
            reads[0]++;
            assertEquals(0, z);
            return x == -1 ? west : x == 0 ? east : null;
        };
        for (int i = 0; i < 3; i++) west.setBlockState(p.below(i), Blocks.WATER.defaultBlockState(), 0);
        west.setBlockState(p.below(3), Blocks.MUD.defaultBlockState(), 0);
        assertNull(BubbleLakeSeep.sample(loaded, p)); // Open middle.
        east.setBlockState(bank, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        assertNull(BubbleLakeSeep.sample((x,z) -> null, p));
        assertNull(BubbleLakeSeep.sample((x,z) -> x == -1 ? west : null, p));
        reads[0] = 0;
        assertEquals(new BubbleLakeSeep(p, 3), BubbleLakeSeep.sample(loaded, p));
        assertEquals(2, reads[0]);
        // A single air pocket under an ice ledge or roof is not an exposed shore.
        for (var soil : List.of(bank, bank.above())) {
            east.setBlockState(soil, Blocks.DIRT.defaultBlockState(), 0);
            for (var roof : List.of(Blocks.PACKED_ICE, Blocks.STONE)) {
                east.setBlockState(soil.above(2), roof.defaultBlockState(), 0);
                assertNull(BubbleLakeSeep.sample(loaded, p));
                east.setBlockState(soil.above(2), Blocks.AIR.defaultBlockState(), 0);
                assertEquals(new BubbleLakeSeep(p, 3), BubbleLakeSeep.sample(loaded, p));
            }
        }
        east.setBlockState(bank.above(), Blocks.AIR.defaultBlockState(), 0);
        int visits = 0;
        for (long time = 0; time < 16000; time += 10) {
            var site = BubbleLakeSeep.candidate(0, 97, 8, time);
            if (site == null || !p.above().equals(site)) continue;
            assertEquals(new BubbleLakeSeep(p, 3), BubbleLakeSeep.sample(loaded, site));
            visits++;
        }
        assertTrue(visits > 50 && visits < 90);
        west.setBlockState(p, Blocks.ICE.defaultBlockState(), 0);
        assertNull(BubbleLakeSeep.sample(loaded, p));
        west.setBlockState(p, Blocks.WATER.defaultBlockState(), 0);
        assertNotNull(BubbleLakeSeep.sample(loaded, p));
        east.setBlockState(bank, Blocks.WATER.defaultBlockState(), 0);
        assertNull(BubbleLakeSeep.sample(loaded, p));
        east.setBlockState(bank, Blocks.DIRT.defaultBlockState(), 0);
        assertNotNull(BubbleLakeSeep.sample(loaded, p));
        assertNull(BubbleLakeSeep.sample(loaded, p.above(7)));
        for (var cap : List.of(Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.LILY_PAD, Blocks.OAK_PLANKS)) {
            west.setBlockState(p.above(), cap.defaultBlockState(), 0);
            assertNull(BubbleLakeSeep.sample(loaded, p));
        }
        west.setBlockState(p.above(), Blocks.AIR.defaultBlockState(), 0);
        west.setBlockState(p.below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1), 0);
        assertNull(BubbleLakeSeep.sample(loaded, p));
        west.setBlockState(p.below(), Blocks.WATER.defaultBlockState(), 0);
        west.setBlockState(p.below(3), Blocks.SAND.defaultBlockState(), 0);
        assertNull(BubbleLakeSeep.sample(loaded, p));
        west.setBlockState(p.below(3), Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState(), 0);
        assertNotNull(BubbleLakeSeep.sample(loaded, p));
        west.fillBiomes((x,y,z) -> river);
        assertNull(BubbleLakeSeep.sample(loaded, p));
        west.fillBiomes((x,y,z) -> lake);
        for (int i = 3; i < 5; i++) west.setBlockState(p.below(i), Blocks.WATER.defaultBlockState(), 0);
        west.setBlockState(p.below(5), Blocks.MUD.defaultBlockState(), 0);
        assertNull(BubbleLakeSeep.sample(loaded, p));
    }

    @Test void openingIceOnlyReleasesAtAnActualRecurringSeep() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var lake = survey.biomes.get(BubbleLakeIce.LAKE).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(80, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, heights, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, heights, palette, null);
        west.fillBiomes((x,y,z) -> lake);
        east.fillBiomes((x,y,z) -> river);
        for (var c : List.of(west, east)) c.setPersistedStatus(ChunkStatus.FEATURES);
        BubbleLakeIce.Loaded both = (x,z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        var gap = new BlockPos(-2, 96, 10);
        var bank = gap.east(4);
        // Ordinary open-water candidates in this tile include the exact negative-coordinate site.
        boolean recurring = false;
        for (int t = 0; t < 1600; t += 10) {
            var p = BubbleLakeSeep.candidate(0, 96, 8, t);
            if (gap.equals(p)) recurring = true;
        }
        assertTrue(recurring);
        assertFalse(BubbleLakeSeep.opened((x,z) -> fail("off-site chunk read"), gap.west()));
        east.setBlockState(bank, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        west.setBlockState(gap, Blocks.ICE.defaultBlockState(), 0);
        west.setBlockState(gap.below(4), Blocks.MUD.defaultBlockState(), 0);
        for (int i = 1; i < 4; i++) west.setBlockState(gap.below(i), Blocks.WATER.defaultBlockState(), 0);
        assertFalse(BubbleLakeSeep.opened(both, gap));
        west.setBlockState(gap, Blocks.AIR.defaultBlockState(), 0);
        assertTrue(BubbleLakeSeep.opened(both, gap));
        assertFalse(BubbleLakeSeep.opened((x,z) -> x == -1 ? west : null, gap));
        assertFalse(BubbleLakeSeep.opened((x,z) -> null, gap));
        west.fillBiomes((x,y,z) -> river);
        assertFalse(BubbleLakeSeep.opened(both, gap));
        west.fillBiomes((x,y,z) -> lake);
        west.setBlockState(gap.above(2), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertFalse(BubbleLakeSeep.opened(both, gap));
        west.setBlockState(gap.above(2), Blocks.AIR.defaultBlockState(), 0);
        for (var state : List.of(Blocks.MUD.defaultBlockState(), Blocks.ICE.defaultBlockState(),
                Blocks.LAVA.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1))) {
            west.setBlockState(gap.below(), state, 0);
            assertFalse(BubbleLakeSeep.opened(both, gap));
        }
        west.setBlockState(gap.below(), Blocks.WATER.defaultBlockState(), 0);
        west.setBlockState(gap.below(4), Blocks.SAND.defaultBlockState(), 0);
        assertFalse(BubbleLakeSeep.opened(both, gap));
        west.setBlockState(gap.below(5), Blocks.MUD.defaultBlockState(), 0);
        west.setBlockState(gap.below(4), Blocks.WATER.defaultBlockState(), 0);
        assertFalse(BubbleLakeSeep.opened(both, gap));
        west.setBlockState(gap.below(4), Blocks.MUD.defaultBlockState(), 0);
        assertTrue(BubbleLakeSeep.opened(both, gap));
        west.setBlockState(gap, Blocks.WATER.defaultBlockState(), 0);
        assertFalse(BubbleLakeSeep.opened(both, gap));
        assertEquals(new BubbleLakeSeep(gap, 4), BubbleLakeSeep.sample(both, gap));
    }

    @Test void onlyMatchingWeatherIceReleasesOnceToTheBreaker() throws IOException {
        new BiomeSurvey(BiomePackTests.ROOT);
        var breaks = new BubbleLakeBreak();
        var gap = new BlockPos(-2, 96, 10);
        var solid = Blocks.ICE.defaultBlockState();
        var brittle = Blocks.BRITTLE_ICE.defaultBlockState();
        for (var stage : WinterIce.Stage.values()) {
            var old = stage.solid() ? solid : brittle;
            var marker = new WinterIce(WinterIce.column(gap), gap.getY(), stage, 0);
            var owned = List.of(marker);
            for (var status : ParticleStatus.values()) {
                breaks.remember(4, gap, old, owned);
                int expected = status == ParticleStatus.ALL ? 3 : status == ParticleStatus.DECREASED ? 1 : 0;
                assertEquals(expected, breaks.take(4, gap, old, status));
                assertEquals(0, breaks.take(4, gap, old, status));
            }
            for (var wrong : List.of(stage.solid() ? brittle : solid, Blocks.PACKED_ICE.defaultBlockState(),
                    Blocks.WATER.defaultBlockState())) {
                breaks.remember(4, gap, wrong, owned);
                assertEquals(0, breaks.take(4, gap, wrong, ParticleStatus.ALL));
            }
            for (var other : List.of(gap.above(), gap.east())) {
                breaks.remember(4, other, old, owned);
                assertEquals(0, breaks.take(4, other, old, ParticleStatus.ALL));
            }
            breaks.remember(4, gap, old, owned);
            breaks.remember(4, gap, old, List.of()); // player replacement has no marker
            assertEquals(0, breaks.take(4, gap, old, ParticleStatus.ALL));
            breaks.remember(4, gap, old, owned);
            assertEquals(0, breaks.take(7, gap, old, ParticleStatus.ALL));
            breaks.remember(4, gap, old, owned);
            assertEquals(0, breaks.take(4, gap.north(), old, ParticleStatus.ALL));
            breaks.remember(4, gap, old, owned);
            assertEquals(0, breaks.take(4, gap, Blocks.BLUE_ICE.defaultBlockState(), ParticleStatus.ALL));
        }
    }

    @Test void aFrozenPondAboveOrBesideTheLakeDoesNotCount() {
        var lake = column(92, 96, 2, Double.NaN);
        assertTrue(BubbleLakeBreak.atSurface(96, 63, lake, 96));
        assertFalse(BubbleLakeBreak.atSurface(98, 63, lake, 96));
        assertFalse(BubbleLakeBreak.atSurface(96, 96, lake, 96));
        assertFalse(BubbleLakeBreak.atSurface(96, 63, lake, 95));
        assertFalse(BubbleLakeBreak.atSurface(96, 63, column(96, 96, 2, Double.NaN), 96));
        assertFalse(BubbleLakeBreak.atSurface(96, 63, column(92, Double.NaN, 2, Double.NaN), 96));
        assertFalse(BubbleLakeBreak.atSurface(96, 63, column(92, 96, .5, Double.NaN), 96));
        assertFalse(BubbleLakeBreak.atSurface(96, 63, column(92, 96, 2, 101), 96));
    }

    private static PlanetModel.Sample column(double bed, double water, double channel, double fall) {
        return new PlanetModel.Sample(bed, water, 0, 0, 0, 0, 0, 0, 0, 0, null, 0, 0, channel,
                Double.NaN, fall, 0, 0, 0, 0, 0);
    }
}
