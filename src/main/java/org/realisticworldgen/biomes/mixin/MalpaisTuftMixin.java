package org.realisticworldgen.biomes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.fabric.MalpaisTufts;
import org.realisticworldgen.fabric.VolcanoDecoration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(value = VolcanoDecoration.class, remap = false)
abstract class MalpaisTuftMixin {
    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/fabric/VolcanoDecoration;run(Lorg/realisticworldgen/fabric/DecoGround;"
                    + "Lorg/realisticworldgen/fabric/VolcanoDecoration$Site;II)"
                    + "Lorg/realisticworldgen/fabric/VolcanoDecoration$Result;"))
    private static VolcanoDecoration.Result biomes$oldFlow(@Coerce Object ground, VolcanoDecoration.Site site,
            int minX, int minZ, Operation<VolcanoDecoration.Result> original,
            @Local(argsOnly = true) WorldGenLevel level, @Local(argsOnly = true) ChunkAccess chunk) {
        var result = original.call(ground, site, minX, minZ);
        if (result.soil() > 0) MalpaisTufts.place(ground, site, level, chunk);
        return result;
    }
}
