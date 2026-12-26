package org.realisticworldgen.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static net.minecraft.world.InteractionHand.*;
import static net.minecraft.world.InteractionResult.*;
import static org.junit.jupiter.api.Assertions.assertSame;

class SwiftletViewTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void scopeReachesVanillaUseOnlyInsteadOfCollectingFromAnOccupiedCup() {
        var scope = new ItemStack(Holder.direct(Items.SPYGLASS));
        for (int count : new int[]{1, 2})
            assertSame(PASS, SwiftletView.interaction(TRY_WITH_EMPTY_HAND, scope, MAIN_HAND, count));
        assertSame(TRY_WITH_EMPTY_HAND, SwiftletView.interaction(TRY_WITH_EMPTY_HAND, scope, MAIN_HAND, 0));
        assertSame(TRY_WITH_EMPTY_HAND, SwiftletView.interaction(TRY_WITH_EMPTY_HAND, scope, OFF_HAND, 1));
    }

    @Test void ordinaryHandsAndDecidedActionsKeepTheirOriginalResult() {
        var twig = new ItemStack(Holder.direct(Items.STICK));
        for (var stack : new ItemStack[]{ItemStack.EMPTY, twig})
            assertSame(TRY_WITH_EMPTY_HAND, SwiftletView.interaction(TRY_WITH_EMPTY_HAND, stack, MAIN_HAND, 2));
        var scope = new ItemStack(Holder.direct(Items.SPYGLASS));
        for (var result : new InteractionResult[]{SUCCESS, FAIL, PASS})
            assertSame(result, SwiftletView.interaction(result, scope, MAIN_HAND, 1));
    }
}
