package org.realisticworldgen.fabric;

import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.DeltaChannel.Cue.*;

class DeltaGrassBedTests {
    @Test void submergedGrassAndGrowthAcrossAChannelEdge() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var delta = survey.biomes.get(DeltaChannel.DELTA).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(128, 32);
        var west = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, heights, palette, null);
        var east = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, heights, palette, null);
        west.fillBiomes((x, y, z) -> delta);
        east.fillBiomes((x, y, z) -> x < 8 ? river : delta);
        west.setPersistedStatus(ChunkStatus.FEATURES);
        east.setPersistedStatus(ChunkStatus.FEATURES);
        DeltaChannel.Loaded both = (x, z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        long t = 0;
        while (t < 24000 && (!DeltaChannel.due(t, 0) || DeltaChannel.cue(t, 6000, 0) != BIRD)) t += 20;
        assertTrue(t < 24000);
        for (int x : new int[]{0, 7}) {
            var water = new BlockPos(x, 144, 8);
            var source = water.above();
            var land = x == 0 ? west : east;
            var bank = x == 0 ? water.west() : water.east();
            var feet = x == 0 ? source.west(3) : source.east(3);
            land.setBlockState(bank, Blocks.MUD.defaultBlockState(), 0);
            for (int depth = 2; depth <= 5; depth++) {
                for (int i = 0; i < depth; i++) east.setBlockState(water.below(i), Blocks.WATER.defaultBlockState(), 0);
                var bed = water.below(depth);
                east.setBlockState(bed, Blocks.SAND.defaultBlockState(), 0);
                assertEquals(WATER, DeltaChannel.listen(both, feet, t, 6000, 0, null).cue());
                east.setBlockState(bed.above(), Blocks.SEAGRASS.defaultBlockState(), 0);
                var day = new DeltaChannel.Call(source, depth <= 4 ? BIRD : WATER);
                assertEquals(day, DeltaChannel.listen(both, feet, t, 6000, 0, null));
                var tall = Blocks.TALL_SEAGRASS.defaultBlockState();
                east.setBlockState(bed.above(), tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), 0);
                east.setBlockState(bed.above(2), tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 0);
                assertEquals(day, DeltaChannel.listen(both, feet, t, 6000, 0, null));
                var answer = DeltaChannel.listen(both, feet, t, 18080, 1, feet);
                assertEquals(depth <= 4 ? new DeltaChannel.Call(source, FROG) : null, answer);
                assertNull(DeltaChannel.listen(both, feet, t, 18080, 1, source));
                if (depth != 4) continue;
                east.setBlockState(water.below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 2), 0);
                assertEquals(WATER, DeltaChannel.listen(both, feet, t, 6000, 0, null).cue());
                east.setBlockState(water.below(), Blocks.WATER.defaultBlockState(), 0);
                east.setBlockState(bed, Blocks.OAK_PLANKS.defaultBlockState(), 0);
                assertEquals(WATER, DeltaChannel.listen(both, feet, t, 6000, 0, null).cue());
                east.setBlockState(bed, Blocks.SAND.defaultBlockState(), 0);
                east.setBlockState(bed.above(), Blocks.WATER.defaultBlockState(), 0);
                assertEquals(WATER, DeltaChannel.listen(both, feet, t, 6000, 0, null).cue());
                east.setBlockState(water, Blocks.ICE.defaultBlockState(), 0);
                assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
            }
        }
    }
}
