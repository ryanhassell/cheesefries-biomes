package org.realisticworldgen.biomes.mixin;

import java.util.List;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.fabric.DeltaBankCane;
import org.realisticworldgen.fabric.DeltaBankGrass;
import org.realisticworldgen.fabric.MoorHollowMoss;
import org.realisticworldgen.planet.PlanetModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Use Worldgen's existing structure footprints and give its reeds and frogs first choice.
@Mixin(targets = "org.realisticworldgen.fabric.RiverMarginDecoration", remap = false)
abstract class DeltaBankMixin {
    @Inject(method = "place(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            + "Lorg/realisticworldgen/planet/PlanetModel;Ljava/util/List;)V", at = @At("TAIL"))
    private static void biomes$bankGrass(WorldGenLevel level, ChunkAccess chunk, PlanetModel model,
                                         List<BoundingBox> boxes, CallbackInfo ci) {
        DeltaBankGrass.place(level, chunk, model.seed, boxes);
        DeltaBankCane.place(level, chunk, model.seed, boxes);
        MoorHollowMoss.place(level, chunk, model.seed, boxes);
    }
}
