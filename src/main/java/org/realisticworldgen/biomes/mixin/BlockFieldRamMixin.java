package org.realisticworldgen.biomes.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.RamTarget;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BlockFieldHorns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(RamTarget.class)
abstract class BlockFieldRamMixin {
    // Use vanilla's projected contact cell. RamTarget still owns impact, horn loss and cooldown.
    @Inject(method = "hasRammedHornBreakingBlock", at = @At("RETURN"), cancellable = true,
            locals = LocalCapture.CAPTURE_FAILHARD)
    private void biomes$blockFieldImpact(ServerLevel level, Goat goat, CallbackInfoReturnable<Boolean> result,
                                         Vec3 direction, BlockPos front) {
        if (!result.getReturnValueZ() && BlockFieldHorns.hitsRock(
                level.getChunkSource().getGenerator().getBiomeSource(), level, front)) {
            result.setReturnValue(true);
        }
    }
}
