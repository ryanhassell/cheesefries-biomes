package org.realisticworldgen.biomes.mixin;

import java.util.List;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.fabric.SteppeLeeBush;
import org.realisticworldgen.planet.PlanetModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The sub-biome pass has the structure footprints and can see boulders laid after the grass.
@Mixin(targets = "org.realisticworldgen.fabric.RiverMarginDecoration", remap = false)
abstract class SteppeShelterMixin {
    @Inject(method = "place(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            + "Lorg/realisticworldgen/planet/PlanetModel;Ljava/util/List;)V", at = @At("HEAD"))
    private static void biomes$steppeShelter(WorldGenLevel level, ChunkAccess chunk, PlanetModel model,
                                            List<BoundingBox> boxes, CallbackInfo ci) {
        SteppeLeeBush.place(level, chunk, model, boxes);
    }
}
