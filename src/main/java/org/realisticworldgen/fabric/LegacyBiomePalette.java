package org.realisticworldgen.fabric;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/** Read pre-removal chunk palettes without registering or generating the retired biome. */
public final class LegacyBiomePalette {
    private LegacyBiomePalette() {}

    public static Codec<Holder<Biome>> reading(Codec<Holder<Biome>> codec) {
        return Codec.of(codec, new Decoder<Holder<Biome>>() {
            @Override public <T> DataResult<Pair<Holder<Biome>, T>> decode(DynamicOps<T> ops, T value) {
                // An installed data pack can still own the original key. Let it win.
                var result = codec.decode(ops, value);
                if (result.isSuccess() || ops.getStringValue(value).result()
                        .filter("realistic_worldgen:ice_caves"::equals).isEmpty()) return result;
                var vanilla = codec.decode(ops, ops.createString(Biomes.ICE_CAVES.identifier().toString()));
                return vanilla.isSuccess() ? vanilla : result;
            }
        });
    }
}
