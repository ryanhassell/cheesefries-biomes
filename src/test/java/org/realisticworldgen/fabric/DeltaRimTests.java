package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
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
import static org.realisticworldgen.fabric.DeltaChannel.Cue.*;

class DeltaRimTests {
    @Test void exposedOneBlockRimUsesChannelLevelAcrossChunkEdge() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var delta = survey.biomes.get(DeltaChannel.DELTA).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(128, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, heights, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, heights, palette, null);
        west.fillBiomes((x, y, z) -> delta);
        east.fillBiomes((x, y, z) -> river);
        west.setPersistedStatus(ChunkStatus.FEATURES);
        east.setPersistedStatus(ChunkStatus.FEATURES);
        DeltaChannel.Loaded both = (x, z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        var water = new BlockPos(0, 144, 8);
        var source = water.above();
        var bank = water.west();
        var rim = bank.above();
        var feet = rim.west(2).above();
        long t = 0;
        while (t < 24000 && (!DeltaChannel.due(t, 0) || DeltaChannel.cue(t, 6000, 0) != BIRD)) t += 20;
        assertTrue(t < 24000);
        east.setBlockState(water.below(), Blocks.GRAVEL.defaultBlockState(), 0);
        east.setBlockState(water, Blocks.WATER.defaultBlockState(), 0);
        west.setBlockState(bank, Blocks.DIRT.defaultBlockState(), 0);
        for (var ground : List.of(Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.MUD, Blocks.GRAVEL)) {
            west.setBlockState(rim, ground.defaultBlockState(), 0);
            east.setBlockState(source, Blocks.LILY_PAD.defaultBlockState(), 0);
            assertEquals(new DeltaChannel.Call(source, BIRD), DeltaChannel.listen(both, feet, t, 6000, 0, null), ground.toString());
            assertEquals(new DeltaChannel.Call(source, FROG), DeltaChannel.listen(both, feet, t, 18000, 1, source.west(4)));
            assertNull(DeltaChannel.listen(both, feet, t, 18000, 1, source));
            assertNull(DeltaChannel.listen((x, z) -> x == 0 ? null : both.get(x, z), feet, t, 6000, 0, null));
            east.setBlockState(source, Blocks.AIR.defaultBlockState(), 0);
            assertEquals(new DeltaChannel.Call(source, WATER), DeltaChannel.listen(both, feet, t, 6000, 0, null));
            assertTrue(west.getBlockState(rim).is(ground));
        }
        for (var obstacle : List.of(Blocks.GRAVEL, Blocks.OAK_PLANKS, Blocks.SUGAR_CANE)) {
            west.setBlockState(rim.above(), obstacle.defaultBlockState(), 0);
            assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        }
        west.setBlockState(rim.above(), Blocks.AIR.defaultBlockState(), 0);
        west.setBlockState(rim, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        west.setBlockState(rim.above(), Blocks.SUGAR_CANE.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        west.setBlockState(rim.above(), Blocks.AIR.defaultBlockState(), 0);
        west.setBlockState(rim, Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        west.setBlockState(rim, Blocks.AIR.defaultBlockState(), 0);
        west.setBlockState(bank, Blocks.GRAVEL.defaultBlockState(), 0);
        assertEquals(new DeltaChannel.Call(source, WATER), DeltaChannel.listen(both, feet, t, 6000, 0, null));
        east.setBlockState(water, Blocks.ICE.defaultBlockState(), 0);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
    }
}
