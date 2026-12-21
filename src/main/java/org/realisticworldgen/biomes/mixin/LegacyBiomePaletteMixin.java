package org.realisticworldgen.biomes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.realisticworldgen.fabric.LegacyBiomePalette;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PalettedContainerFactory.class)
abstract class LegacyBiomePaletteMixin {
    // Both the block-resolution and noise palettes substitute plains for an unresolved entry.
    @ModifyExpressionValue(method = "create(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/chunk/PalettedContainerFactory;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;holderByNameCodec()Lcom/mojang/serialization/Codec;"),
            require = 2, allow = 2)
    private static Codec<Holder<Biome>> biomes$legacyPalette(Codec<Holder<Biome>> codec) {
        return LegacyBiomePalette.reading(codec);
    }
}
