package org.realisticworldgen.biomes.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.ShelfBearHabitat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PolarBear.class)
abstract class ShelfBearMixin {
    // Recover only natural attempts. Generation groups are not subject to the live creature cap.
    @Inject(method = "checkPolarBearSpawnRules", at = @At("RETURN"), cancellable = true)
    private static void biomes$shelfFirn(EntityType<PolarBear> type, LevelAccessor level, EntitySpawnReason reason,
                                         BlockPos pos, RandomSource random, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && type == EntityTypes.POLAR_BEAR && level instanceof ServerLevel server
                && ShelfBearHabitat.allows(server.getChunkSource().getGenerator().getBiomeSource(), level, pos, reason)) {
            result.setReturnValue(true);
        }
    }
}
