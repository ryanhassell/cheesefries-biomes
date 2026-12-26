package org.realisticworldgen.fabric;

import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MalpaisCoolingTests {
    @Test void longSilencesAndNoCompetitionWithRain() {
        long last = -3000;
        int slots = 0;
        for (long t = 0; t < 240000; t++) {
            if (!MalpaisCooling.due(t, 0, 0, 0)) continue;
            assertTrue(t - last > 1800);
            assertEquals(slots++, t / 3000);
            last = t;
            assertFalse(MalpaisCooling.due(t, .01F, 0, 0));
            assertFalse(MalpaisCooling.due(t, 0, .01F, 0));
            assertFalse(MalpaisCooling.due(t, 0, 0, .01F));
        }
        assertEquals(80, slots);
    }

    @Test void drySurfaceRechecksBothSidesOfLoadedBoundary() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var plain = survey.biomes.get(MalpaisRain.MALPAIS).orElseThrow();
        var cone = survey.biomes.get(Identifier.parse("realistic_worldgen:volcano")).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var height = LevelHeightAccessor.create(80, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, height, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, height, palette, null);
        for (var chunk : new ProtoChunk[]{west, east}) {
            chunk.fillBiomes((x,y,z) -> plain);
            chunk.setPersistedStatus(ChunkStatus.FEATURES);
        }
        var feet = new BlockPos(-1, 97, 8);
        var site = feet.east(4);
        var cap = Blocks.POLISHED_BASALT; // Stand-in for pahoehoe in vanilla bootstrap.
        east.setBlockState(site.below(2), Blocks.SMOOTH_BASALT.defaultBlockState(), 0);
        east.setBlockState(site.below(), cap.defaultBlockState(), 0);
        MalpaisCooling.Loaded both = (x,z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        long t = 0;
        while (t < 24000 && (!MalpaisCooling.due(t, 0, 0, 0)
                || MalpaisCooling.source(both, feet, t, cap) == null)) t += 20;
        assertTrue(t < 24000);
        assertEquals(site, MalpaisCooling.source(both, feet, t, cap));
        assertNull(MalpaisCooling.source((x,z) -> x < 0 ? west : null, feet, t, cap));
        assertNull(MalpaisCooling.source((x,z) -> x < 0 ? null : east, feet, t, cap));
        west.fillBiomes((x,y,z) -> cone);
        assertNull(MalpaisCooling.source(both, feet, t, cap));
        west.fillBiomes((x,y,z) -> plain);
        east.fillBiomes((x,y,z) -> cone);
        assertNull(MalpaisCooling.source(both, feet, t, cap));
        east.fillBiomes((x,y,z) -> plain);
        east.setBlockState(site.above(), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(MalpaisCooling.source(both, feet, t, cap));
        east.setBlockState(site.above(), Blocks.AIR.defaultBlockState(), 0);
        assertEquals(site, MalpaisCooling.source(both, feet, t, cap));
        east.setBlockState(site.below(), Blocks.SMOOTH_BASALT.defaultBlockState(), 0);
        assertNull(MalpaisCooling.source(both, feet, t, cap));
    }
}
