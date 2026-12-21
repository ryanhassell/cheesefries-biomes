package org.realisticworldgen.biomes.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.HeatherBlock;
import org.realisticworldgen.fabric.HeatherBloom;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = HeatherBlock.class, remap = false)
abstract class HeatherBonemealMixin implements BonemealableBlock {
    @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, BonemealSource source) {
        return HeatherBloom.next(state, source) != null && state.canSurvive(level, pos);
    }

    @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state,
                                               BonemealSource source) {
        return HeatherBloom.next(state, source) != null;
    }

    @Override public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state,
                                          BonemealSource source) {
        HeatherBloom.fertilize(level, pos, state, source);
    }
}
