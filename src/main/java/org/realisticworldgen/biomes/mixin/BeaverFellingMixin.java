package org.realisticworldgen.biomes.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.BeaverStumpFungi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Optional Mobs integration. GnawTreeGoal checks forestry, tree ownership and colony limits before fell().
@Pseudo
@Mixin(targets = "org.realisticworldgen.fabric.BeaverForestry", remap = false)
abstract class BeaverFellingMixin {
    @Inject(method = "fell(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/Direction;J)Lorg/realisticworldgen/fabric/BeaverForestryLedger$Felling;",
            at = @At("RETURN"), require = 0)
    private static void biomes$stumpFungi(LevelAccessor level, BlockPos stump, Direction fall, long gameTime,
                                          CallbackInfoReturnable<?> result) {
        if (result.getReturnValue() != null) BeaverStumpFungi.afterFelling(level, stump, fall);
    }
}
