package org.realisticworldgen.fabric;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** Read pre-removal chunk palettes without registering or generating retired biomes. */
public final class LegacyBiomePalette {
    private LegacyBiomePalette() {}

    public static Codec<Holder<Biome>> reading(Codec<Holder<Biome>> codec) {
        return Codec.of(codec, new Decoder<Holder<Biome>>() {
            @Override public <T> DataResult<Pair<Holder<Biome>, T>> decode(DynamicOps<T> ops, T value) {
                // An installed data pack can still own the original key. Let it win.
                var result = codec.decode(ops, value);
                if (result.isSuccess()) return result;
                var fallback = ops.getStringValue(value).result().map(LegacyBiomeReferences::fallback);
                if (fallback.isEmpty()) return result;
                var vanilla = codec.decode(ops, ops.createString(fallback.get()));
                return vanilla.isSuccess() ? vanilla : result;
            }
        });
    }
}
