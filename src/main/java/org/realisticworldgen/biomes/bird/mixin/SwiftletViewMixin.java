package org.realisticworldgen.biomes.bird.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.realisticworldgen.fabric.SwiftletView;
import org.realisticworldgen.fabric.bird.WallNestBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Let vanilla zoom show the cup's egg, crack and nestling models even inside block reach. */
@Mixin(value = WallNestBlock.class, remap = false)
abstract class SwiftletViewMixin {
    @ModifyReturnValue(method = "useItemOn", at = @At("RETURN"))
    private InteractionResult biomes$observeCup(InteractionResult original, ItemStack stack, BlockState state,
                                               Level level, BlockPos pos, Player player, InteractionHand hand,
                                               BlockHitResult hit) {
        return SwiftletView.interaction(original, stack, hand, state.getValue(WallNestBlock.EGGS));
    }
}
