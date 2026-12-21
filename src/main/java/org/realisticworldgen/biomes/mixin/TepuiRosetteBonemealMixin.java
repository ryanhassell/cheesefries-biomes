package org.realisticworldgen.biomes.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.RosetteOffsets;
import org.realisticworldgen.fabric.TepuiRosetteBlock;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TepuiRosetteBlock.class, remap = false)
abstract class TepuiRosetteBonemealMixin implements BonemealableBlock {
    @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, BonemealSource source) {
        return RosetteOffsets.hasRoom(level, pos, state, source);
    }

    @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state,
                                               BonemealSource source) {
        return RosetteOffsets.accepts(state, source);
    }

    @Override public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state,
                                          BonemealSource source) {
        RosetteOffsets.grow(level, pos, state, source, random);
    }
}
