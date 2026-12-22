package org.realisticworldgen.biomes.bird.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.SteppeOwls;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** SB-F1. Only extend the habitat alternatives inside the two burrowing owl predicates. */
@Mixin(value = MobSpawns.class, remap = false)
abstract class SteppeOwlMixin {
    // After the dry-column veto and all existing alternatives, never at the veto return.
    @ModifyExpressionValue(method = "owlGroundColumn", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/fabric/mob/MobSpawns;owlGround(ZZZZZ)Z"))
    private static boolean biomes$owlColumn(boolean original, PlanetModel model, int x, int z) {
        return original || SteppeOwls.column(model, x, z);
    }

    @ModifyExpressionValue(method = "inOwlGround", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/fabric/mob/MobSpawns;grazedGrasslandColumn(Lorg/realisticworldgen/planet/PlanetModel;II)Z"))
    private static boolean biomes$owlHabitat(boolean grazed, LevelAccessor level, BlockPos pos) {
        return grazed || SteppeOwls.habitat(level, pos);
    }
}
