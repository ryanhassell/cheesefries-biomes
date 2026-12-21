package org.realisticworldgen.biomes.plant.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.TepuiFernSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VegetationBlock.class)
abstract class TepuiFernMixin {
    @ModifyReturnValue(method = "mayPlaceOn", at = @At("RETURN"))
    private boolean biomes$fernOnLedge(boolean accepted, BlockState floor, BlockGetter level, BlockPos pos) {
        return accepted || TepuiFernSupport.accepts((Block) (Object) this, floor);
    }
}
