package org.realisticworldgen.fabric;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpyglassItem;

public final class SwiftletView {
    private SwiftletView() {}

    /** The main-hand fallback would collect the very egg the player is trying to see. */
    public static InteractionResult interaction(InteractionResult original, ItemStack stack, InteractionHand hand, int eggs) {
        if (original == InteractionResult.TRY_WITH_EMPTY_HAND && hand == InteractionHand.MAIN_HAND
                && eggs > 0 && stack.getItem() instanceof SpyglassItem) return InteractionResult.PASS;
        return original;
    }
}
