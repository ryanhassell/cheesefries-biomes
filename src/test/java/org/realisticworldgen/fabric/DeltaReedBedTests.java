package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.DeltaChannel.Cue.*;

class DeltaReedBedTests {
    // The headless registry has no Fabric blocks. Keep real heightmaps and biome lookups,
    // supplying just the paired block keys, shape properties and fluid at marked positions.
    private static BlockState paired(String id, Property<?>[] keys, Comparable<?>[] values, boolean wet) {
        return new BlockState(Blocks.SHORT_GRASS, keys, values) {
            @Override public boolean is(ResourceKey<Block> key) {
                return key.identifier().toString().equals("realistic_worldgen:" + id);
            }
            @Override public FluidState getFluidState() {
                return wet ? Fluids.WATER.getSource() : Fluids.EMPTY.defaultFluidState();
            }
        };
    }

    @Test void intactDeltaBedsAnswerAcrossLoadedRiverBoundary() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var delta = survey.biomes.get(DeltaChannel.DELTA).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var palette = PalettedContainerFactory.create(survey.biomes);
        var heights = LevelHeightAccessor.create(128, 32);
        var plants = new HashMap<BlockPos, BlockState>();
        class Bank extends ProtoChunk {
            Bank(int x) {
                super(new ChunkPos(x, 0), UpgradeData.EMPTY, heights, palette, null);
                fillBiomes((gx, gy, gz) -> x == 0 ? river : delta);
                setPersistedStatus(ChunkStatus.FEATURES);
            }
            @Override public BlockState getBlockState(BlockPos at) {
                var state = plants.get(at);
                return state != null ? state : super.getBlockState(at);
            }
            void put(BlockPos pos, BlockState state) {
                plants.remove(pos);
                setBlockState(pos, state.getBlock().defaultBlockState(), 0);
                if (state.getBlock() == Blocks.SHORT_GRASS) plants.put(pos, state);
            }
        }
        var west = new Bank(-1);
        var east = new Bank(0);
        DeltaChannel.Loaded both = (x, z) -> z != 0 ? null : x == -1 ? west : x == 0 ? east : null;
        var feet = new BlockPos(-3, 145, 8);
        var water = new BlockPos(0, 144, 8);
        var sound = water.above();
        var bank = water.west();
        west.put(bank, Blocks.MUD.defaultBlockState());
        east.put(water, Blocks.WATER.defaultBlockState());
        long t = 0;
        while (t < 24000 && (!DeltaChannel.due(t, 0) || DeltaChannel.cue(t, 6000, 0) != BIRD)) t += 20;
        assertTrue(t < 24000);
        var day = new DeltaChannel.Call(sound, BIRD);
        var reply = new DeltaChannel.Call(sound, FROG);
        for (boolean pink : new boolean[]{true, false}) for (boolean open : new boolean[]{true, false}) {
            east.put(sound, paired("flowering_lily_pad", new Property<?>[]{FloweringLilyPadBlock.OPEN,
                    FloweringLilyPadBlock.PINK}, new Comparable<?>[]{open, pink}, false));
            assertEquals(day, DeltaChannel.listen(both, feet, t, 6000, 0, null));
            assertEquals(reply, DeltaChannel.listen(both, feet, t, 18000, 1, sound.west(4)));
            east.put(water, Blocks.ICE.defaultBlockState());
            assertNull(DeltaChannel.listen(both, feet, t, 18000, 1, null));
            east.put(water, Blocks.WATER.defaultBlockState());
        }
        east.put(sound, Blocks.AIR.defaultBlockState());
        assertEquals(WATER, DeltaChannel.listen(both, feet, t, 18000, 1, null).cue());

        for (int height = 2; height <= 3; height++) for (int depth = 0; depth < height; depth++) {
            var chunk = depth == 0 ? west : east;
            var foot = depth == 0 ? bank.above() : water.above(1 - depth);
            chunk.put(foot.below(), Blocks.MUD.defaultBlockState());
            for (int i = 0; i < height; i++) {
                chunk.put(foot.above(i), paired("bulrush", new Property<?>[]{BulrushBlock.PART,
                        BulrushBlock.WATERLOGGED}, new Comparable<?>[]{BulrushBlock.part(i, height), i < depth}, i < depth));
            }
            assertEquals(day, DeltaChannel.listen(both, feet, t, 6000, 0, null));
            assertEquals(reply, DeltaChannel.listen(both, feet, t, 18000, 1, sound.west(4)));
            assertNull(DeltaChannel.listen(both, feet, t, 18000, 1, sound));
            assertNull(DeltaChannel.listen((x, z) -> x == -1 ? west : null, feet, t, 6000, 0, null));
            east.fillBiomes((x, y, z) -> plains);
            assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
            east.fillBiomes((x, y, z) -> river);
            chunk.put(foot, Blocks.AIR.defaultBlockState());
            assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
            for (int i = 1; i < height; i++) chunk.put(foot.above(i), Blocks.AIR.defaultBlockState());
            east.put(water, Blocks.WATER.defaultBlockState());
        }

        // Medium 847, 1713 91 -6369. A gypsum shore faces short seagrass on
        // gypsum in the next river chunk. Removing the blade leaves only water.
        var gypsum = paired("gypsum", new Property<?>[0], new Comparable<?>[0], false);
        west.put(bank, gypsum);
        east.put(water.below(), gypsum);
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        east.put(water, Blocks.SEAGRASS.defaultBlockState());
        assertEquals(day, DeltaChannel.listen(both, feet, t, 6000, 0, null));
        assertEquals(reply, DeltaChannel.listen(both, feet, t, 18000, 1, null));
        assertNull(DeltaChannel.listen((x, z) -> x == -1 ? west : null, feet, t, 6000, 0, null));
        west.put(bank.above(), Blocks.OAK_PLANKS.defaultBlockState());
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        west.put(bank.above(), Blocks.AIR.defaultBlockState());
        east.put(water.below(), Blocks.OAK_PLANKS.defaultBlockState());
        assertNull(DeltaChannel.listen(both, feet, t, 6000, 0, null));
        east.put(water.below(), gypsum);
        east.put(water, Blocks.WATER.defaultBlockState());
        assertNull(DeltaChannel.listen(both, feet, t, 18000, 1, null));
    }
}
