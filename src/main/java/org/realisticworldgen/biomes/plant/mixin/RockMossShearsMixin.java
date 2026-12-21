package org.realisticworldgen.biomes.plant.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import org.realisticworldgen.fabric.RockMossBlock;
import org.realisticworldgen.fabric.RockMossTrim;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = RockMossBlock.class, remap = false)
abstract class RockMossShearsMixin extends MultifaceBlock {
    protected RockMossShearsMixin(Properties properties) { super(properties); }

    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                     Player player, InteractionHand hand, BlockHitResult hit) {
        var cut = RockMossTrim.plan(state, stack, hit);
        if (cut == null || !player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos))
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!cut.apply(level, pos, state)) return InteractionResult.FAIL;

        // Evaluate the installed loot table on just the removed sheet. Other faces remain harvestable.
        if (!player.hasInfiniteMaterials()) {
            Block.dropResources(cut.removed(), level, pos, null, player, stack);
            stack.hurtAndBreak(1, player, hand);
        }
        level.playSound(null, pos, SoundEvents.SHEARS_SNIP, SoundSource.BLOCKS, 1.0F, 1.0F);
        level.gameEvent(player, GameEvent.SHEAR, pos);
        return InteractionResult.SUCCESS;
    }
}
