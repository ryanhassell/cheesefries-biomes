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

import static org.junit.jupiter.api.Assertions.*;

class BubbleLakeSeepTests {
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
}
