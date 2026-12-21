package org.realisticworldgen.biomes.lake.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.BubbleLakeSpawns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({WaterAnimal.class, AgeableWaterCreature.class})
abstract class BubbleLakeSpawnMixin {
    // Keep vanilla's depth limit and both water checks, including any stricter result from another mod.
    @ModifyExpressionValue(method = {"checkSurfaceWaterAnimalSpawnRules", "checkSurfaceAgeableWaterCreatureSpawnRules"},
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;getSeaLevel()I"))
    private static int biomes$bubbleLake(int sea, EntityType<?> type, LevelAccessor level,
                                         EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        return BubbleLakeSpawns.waterline(sea, type, level, reason, pos);
    }
}
