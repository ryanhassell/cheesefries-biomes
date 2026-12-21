package org.realisticworldgen.biomes.bird.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.PtarmiganScrapes;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.NestSites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = NestSites.class, remap = false)
abstract class PtarmiganScrapeMixin {
    // Keep the real finder, including its bounded scan, existing claims and random choice.
    @ModifyArg(method = "find", index = 0, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/fabric/bird/NestSites;ground("
                    + "Lorg/realisticworldgen/fabric/bird/NestSites$Terrain;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/util/RandomSource;Ljava/util/function/Predicate;)"
                    + "Lorg/realisticworldgen/fabric/bird/NestSites$Found;"))
    private static NestSites.Terrain biomes$ptarmiganScrape(NestSites.Terrain terrain,
            @Local(argsOnly = true) NestSites.Finder finder, @Local(argsOnly = true) BirdEggs.Species species,
            @Local(argsOnly = true) BlockPos from) {
        return PtarmiganScrapes.forSearch(terrain, finder, species, from);
    }
}
