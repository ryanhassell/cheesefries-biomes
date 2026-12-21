package org.realisticworldgen.biomes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.function.IntBinaryOperator;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.BoulderLichen;
import org.realisticworldgen.planet.LandBoulderRock;
import org.realisticworldgen.planet.LandBoulders;
import org.realisticworldgen.planet.PlanetModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.fabric.LandBoulderBlocks", remap = false)
abstract class BoulderLichenMixin {
    private static final String BLOCKS = "Lorg/realisticworldgen/fabric/LandBoulderBlocks";
    private static final String BUILD = "build(Lorg/realisticworldgen/planet/PlanetModel;" + BLOCKS
            + "$Palette;IIIILjava/util/function/IntBinaryOperator;" + BLOCKS + "$Refusals;"
            + BLOCKS + "$Store;" + BLOCKS + "$Knobs;)V";

    // Exactly the bodies Worldgen accepted, after the structure veto. Reuse the cached shape and rock.
    @Inject(method = BUILD, at = @At(value = "INVOKE", target = BLOCKS + ";lay("
            + "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;"
            + "Lorg/realisticworldgen/planet/LandBoulders$Body;Lorg/realisticworldgen/planet/LandBoulderRock$Dressing;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;"
            + "IIIIILjava/util/function/IntBinaryOperator;" + BLOCKS + "$Knobs;)V"))
    private static void biomes$lichenFaces(CallbackInfo ci, @Local PlanetModel model, @Local LandBoulderRock law,
            @Local LandBoulders.Site site, @Local LandBoulders.Body body, @Local LandBoulderRock.Dressing dressing,
            @Local(ordinal = 0) BlockState rock, @Share("lichen") LocalRef<BoulderLichen> plan) {
        if (!BoulderLichen.eligible(body, law.zone(site))) return;
        if (plan.get() == null) plan.set(new BoulderLichen());
        int foot = model.column(body.x(), body.z()).top(model.config.seaLevel());
        plan.get().plan(body, dressing.voxels(), foot, rock);
    }

    @Inject(method = BUILD, at = @At("TAIL"))
    private static void biomes$lichenAfterMoss(PlanetModel model, @Coerce Object palette, int x, int z,
            int minY, int maxY, IntBinaryOperator ground, @Coerce Object refusals, @Coerce Object store,
            @Coerce Object knobs, CallbackInfo ci, @Share("lichen") LocalRef<BoulderLichen> plan) {
        if (plan.get() != null) plan.get().finish(store, x, z, minY, maxY);
    }
}
