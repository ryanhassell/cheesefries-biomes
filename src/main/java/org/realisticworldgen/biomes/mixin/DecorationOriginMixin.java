package org.realisticworldgen.biomes.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.realisticworldgen.fabric.DecorationOrigin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
abstract class DecorationOriginMixin implements DecorationOrigin {
    @Unique private boolean biomes$firstCompletion;

    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;"
            + "Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V", at = @At("RETURN"))
    private void biomes$rememberOrigin(ServerLevel level, ProtoChunk source, LevelChunk.PostLoadProcessor processor,
                                       CallbackInfo ci) {
        biomes$firstCompletion = DecorationOrigin.fresh(source);
    }

    @Override public boolean biomes$firstCompletion() {
        return biomes$firstCompletion;
    }
}
