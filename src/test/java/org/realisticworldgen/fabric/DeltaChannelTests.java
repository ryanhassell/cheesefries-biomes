package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;
import static org.realisticworldgen.fabric.DeltaChannel.Cue.*;

class DeltaChannelTests {
    @Test void quietSpacingAndLightWindows() {
        long last = -800;
        int slots = 0, wet = 0;
        for (long t = 0; t < 240000; t++) {
            if (!DeltaChannel.due(t, 0)) continue;
            assertTrue(t - last >= 420 && t - last <= 1400);
            last = t;
            slots++;
            assertFalse(DeltaChannel.due(t, .3F));
            assertEquals(WATER, DeltaChannel.cue(t, 12000, .4F));
            assertEquals(WATER, DeltaChannel.cue(t, 6000, 1));
            assertEquals(WATER, DeltaChannel.cue(t, 18000, 0));
            if (DeltaChannel.cue(t, 6000, 0) == WATER) {
                assertEquals(WATER, DeltaChannel.cue(t, 18000, 1));
                wet++;
            } else {
                assertEquals(BIRD, DeltaChannel.cue(t, 6000, 0));
                assertEquals(FROG, DeltaChannel.cue(t, 18000, 1));
            }
        }
        assertEquals(300, slots);
        assertTrue(wet >= 45 && wet <= 105);
    }

    @Test void exposedDeltaChannelsAndSeparateAnsweringCover() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var delta = survey.biomes.get(DeltaChannel.DELTA).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var muddy = survey.biomes.get(Identifier.parse("realistic_worldgen:muddy_river")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var lake = survey.biomes.get(BubbleLakeIce.LAKE).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(128, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, heights, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, heights, palette, null);
        west.fillBiomes((x, y, z) -> delta);
        east.fillBiomes((x, y, z) -> river);
        west.setPersistedStatus(ChunkStatus.FEATURES);
        east.setPersistedStatus(ChunkStatus.FEATURES);
        DeltaChannel.Loaded both = (x, z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        var feet = new BlockPos(-3, 145, 8);
        var water = new BlockPos(0, 144, 8);
        var soil = water.west();
        var pos = water.above();
        long t = 0;
        while (t < 24000 && (!DeltaChannel.due(t, 0) || DeltaChannel.cue(t, 6000, 0) != BIRD)) t += 20;
        assertTrue(t < 24000);
        west.setBlockState(soil, Blocks.MUD.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        east.setBlockState(water, Blocks.WATER.defaultBlockState(), 0);
        assertEquals(WATER, DeltaChannel.listen(both, feet, t, 6000, 0, null).cue());
        west.setBlockState(soil.above(), Blocks.SUGAR_CANE.defaultBlockState(), 0);
        assertEquals(new DeltaChannel.Call(pos, BIRD), DeltaChannel.listen(both, feet, t, 6000, 0, null));
        assertEquals(new DeltaChannel.Call(pos, FROG), DeltaChannel.listen(both, feet, t, 18000, 1, null));
        assertNull(DeltaChannel.listen(both, feet, t, 18080, 1, pos));
        assertNull(DeltaChannel.listen((x, z) -> x == 0 ? null : both.get(x, z), feet, t, 6000, 0, null));
        assertNull(DeltaChannel.listen(both, feet.above(4), t, 6000, 0, null));
        west.setBlockState(soil.above(2), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        west.setBlockState(soil.above(2), Blocks.AIR.defaultBlockState(), 0);
        west.setBlockState(soil.above(), Blocks.AIR.defaultBlockState(), 0);
        east.setBlockState(pos, Blocks.LILY_PAD.defaultBlockState(), 0);
        east.fillBiomes((x, y, z) -> muddy);
        assertEquals(BIRD, DeltaChannel.listen(both, feet, t, 6000, 0, null).cue());
        for (var other : List.of(lake, plains)) {
            east.fillBiomes((x, y, z) -> other);
            assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        }
        east.fillBiomes((x, y, z) -> delta);
        east.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
        east.setBlockState(water, Blocks.ICE.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        east.setBlockState(water, Blocks.SEAGRASS.defaultBlockState(), 0);
        assertEquals(FROG, DeltaChannel.listen(both, feet, t, 18000, 1, null).cue());
        var second = water.west(6);
        west.setBlockState(second.east(), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        west.setBlockState(second, Blocks.WATER.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 18080, 1, pos));
        west.setBlockState(second.above(), Blocks.LILY_PAD.defaultBlockState(), 0);
        assertEquals(new DeltaChannel.Call(second.above(), FROG), DeltaChannel.listen(both, feet, t, 18080, 1, pos));
        assertNull(DeltaChannel.listen(both, feet, t, 18080, 1, pos.east(24)));
        assertNull(DeltaChannel.listen(both, feet, t, 500, 0, pos));
        west.fillBiomes((x, y, z) -> plains);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
    }
}
