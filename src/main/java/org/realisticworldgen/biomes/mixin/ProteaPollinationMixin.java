package org.realisticworldgen.biomes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.FloweringLilyPadBlock;
import org.realisticworldgen.fabric.HeatherBlock;
import org.realisticworldgen.fabric.HeatherBloom;
import org.realisticworldgen.fabric.ProteaBlock;
import org.realisticworldgen.fabric.ProteaNectar;
import org.realisticworldgen.fabric.WaterLilyNectar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Bee.class)
abstract class ProteaPollinationMixin {
    // Only extend vanilla's existing flower search. Leave navigation, weather and nectar timing alone.
    @ModifyReturnValue(method = "attractsBees", at = @At("RETURN"))
    private static boolean biomes$proteaHead(boolean vanilla, BlockState state) {
        return vanilla || (state.getBlock() instanceof ProteaBlock && ProteaNectar.available(state))
                || (state.getBlock() instanceof HeatherBlock && HeatherBloom.nectar(state))
                || (state.getBlock() instanceof FloweringLilyPadBlock && WaterLilyNectar.available(state));
    }
}
