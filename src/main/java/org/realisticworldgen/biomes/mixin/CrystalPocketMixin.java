package org.realisticworldgen.biomes.mixin;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.realisticworldgen.fabric.CrystalPockets;
import org.realisticworldgen.fabric.DecorationOrigin;
import org.realisticworldgen.fabric.PlanetBiomeSource;
import org.realisticworldgen.fabric.PlanetChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlanetChunkGenerator.class, remap = false)
abstract class CrystalPocketMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("TAIL"))
    private void biomes$crystalPocket(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (!(level instanceof WorldGenRegion region) || !(chunk instanceof ProtoChunk proto)
                || !DecorationOrigin.fresh(proto) || !chunk.getPos().equals(region.getCenter())) return;
        var generator = (PlanetChunkGenerator)(Object)this;
        if (generator.getBiomeSource() instanceof PlanetBiomeSource source && source.hasCrystalCaves())
            CrystalPockets.place(generator.model(), chunk);
    }
}
