package org.realisticworldgen.fabric;

import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LegacyBiomePaletteTests {
    private static final ResourceKey<Biome> OLD = ResourceKey.create(Registries.BIOME,
            Identifier.parse("realistic_worldgen:ice_caves"));
    private static final ResourceKey<Biome> CHIMNEYS = ResourceKey.create(Registries.BIOME,
            Identifier.parse("realistic_worldgen:fairy_chimneys"));

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @SafeVarargs
    private static MappedRegistry<Biome> registry(ResourceKey<Biome>... keys) {
        var result = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        for (var key : keys) {
            var biome = new Biome.BiomeBuilder().temperature(.6F).downfall(.4F)
                    .specialEffects(new BiomeSpecialEffects.Builder().waterColor(0).build())
                    .generationSettings(BiomeGenerationSettings.EMPTY).mobSpawnSettings(MobSpawnSettings.EMPTY).build();
            result.register(key, biome, RegistrationInfo.BUILT_IN);
        }
        result.freeze();
        return result;
    }

    @Test void oldAndCurrentKeysCanShareASectionWithoutChangingOtherIndices() {
        var before = registry(Biomes.PLAINS, OLD, Biomes.DESERT, CHIMNEYS, Biomes.ICE_CAVES);
        var after = registry(Biomes.PLAINS, Biomes.DESERT, CHIMNEYS, Biomes.ICE_CAVES);
        var writer = PalettedContainerFactory.create(before);
        var reader = PalettedContainerFactory.create(after);
        var keys = java.util.List.of(OLD, Biomes.DESERT, CHIMNEYS, Biomes.ICE_CAVES);
        for (int side : new int[]{4, 16}) {
            boolean noise = side == 4;
            var cells = noise ? writer.createForNoiseBiomes() : writer.createForBiomes();
            var encoder = noise ? writer.noiseBiomeContainerCodec() : writer.biomeContainerCodec();
            for (int x = 0; x < side; x++) cells.set(x, 0, 0, before.getOrThrow(keys.get(x % 4)));
            var tag = encoder.encodeStart(NbtOps.INSTANCE, cells).getOrThrow();
            var decoder = PalettedContainer.codecRO(LegacyBiomePalette.reading(after.holderByNameCodec()),
                    noise ? reader.noiseBiomeStrategy() : reader.biomeStrategy(), reader.defaultBiome());
            var migrated = decoder.parse(NbtOps.INSTANCE, tag).getOrThrow();
            var saved = decoder.encodeStart(NbtOps.INSTANCE, migrated).getOrThrow();
            assertFalse(saved.toString().contains(OLD.identifier().toString()));
            var vanilla = noise ? reader.noiseBiomeContainerCodec() : reader.biomeContainerCodec();
            var reread = vanilla.parse(NbtOps.INSTANCE, saved).getOrThrow();
            for (int x = 0; x < side; x++) {
                var expected = after.getOrThrow(x % 4 == 0 ? Biomes.ICE_CAVES : keys.get(x % 4));
                assertSame(expected, migrated.get(x, 0, 0));
                assertSame(expected, reread.get(x, 0, 0));
                assertTrue(reread.get(x, 1, 0).is(Biomes.PLAINS));
            }
        }
    }

    @Test void mixedLegacyRiverKeysAndVanillaRiverSurviveNoiseAndBlockPaletteRoundTrips() {
        var muddy = ResourceKey.create(Registries.BIOME, Identifier.parse("realistic_worldgen:muddy_river"));
        var clear = ResourceKey.create(Registries.BIOME, Identifier.parse("realistic_worldgen:clear_river"));
        var black = ResourceKey.create(Registries.BIOME, Identifier.parse("realistic_worldgen:blackwater_river"));
        var melt = ResourceKey.create(Registries.BIOME, Identifier.parse("realistic_worldgen:meltwater_river"));
        var tufa = ResourceKey.create(Registries.BIOME, Identifier.parse("realistic_worldgen:tufa_river"));
        var before = registry(Biomes.PLAINS, Biomes.RIVER, Biomes.FROZEN_RIVER, muddy, clear, black, melt, tufa);
        var after = registry(Biomes.PLAINS, Biomes.RIVER, Biomes.FROZEN_RIVER);
        var writer = PalettedContainerFactory.create(before);
        var reader = PalettedContainerFactory.create(after);
        var keys = java.util.List.of(muddy, Biomes.RIVER, clear, black, melt, tufa, Biomes.FROZEN_RIVER);
        for (boolean noise : new boolean[]{true, false}) {
            var cells = noise ? writer.createForNoiseBiomes() : writer.createForBiomes();
            var encoder = noise ? writer.noiseBiomeContainerCodec() : writer.biomeContainerCodec();
            for (int i = 0; i < keys.size(); i++) cells.set(i % 4, 0, i / 4, before.getOrThrow(keys.get(i)));
            var tag = encoder.encodeStart(NbtOps.INSTANCE, cells).getOrThrow();
            var decoder = PalettedContainer.codecRO(LegacyBiomePalette.reading(after.holderByNameCodec()),
                    noise ? reader.noiseBiomeStrategy() : reader.biomeStrategy(), reader.defaultBiome());
            var migrated = decoder.parse(NbtOps.INSTANCE, tag).getOrThrow();
            var saved = decoder.encodeStart(NbtOps.INSTANCE, migrated).getOrThrow();
            assertFalse(saved.toString().contains("realistic_worldgen:"));
            var vanilla = noise ? reader.noiseBiomeContainerCodec() : reader.biomeContainerCodec();
            var reread = vanilla.parse(NbtOps.INSTANCE, saved).getOrThrow();
            for (int i = 0; i < keys.size(); i++) {
                var expected = keys.get(i) == Biomes.FROZEN_RIVER ? Biomes.FROZEN_RIVER : Biomes.RIVER;
                assertTrue(migrated.get(i % 4, 0, i / 4).is(expected));
                assertTrue(reread.get(i % 4, 0, i / 4).is(expected));
            }
            assertTrue(reread.get(3, 0, 1).is(Biomes.PLAINS));
        }
    }

    @Test void existingPackWinsAndOtherMissingKeysStayUnresolved() {
        var pack = registry(Biomes.PLAINS, OLD, Biomes.ICE_CAVES);
        var codec = LegacyBiomePalette.reading(pack.holderByNameCodec());
        var key = StringTag.valueOf(OLD.identifier().toString());
        assertSame(pack.getOrThrow(OLD), codec.parse(NbtOps.INSTANCE, key).getOrThrow());
        assertTrue(codec.parse(NbtOps.INSTANCE, StringTag.valueOf("other:ice_caves")).isError());
        assertTrue(codec.parse(NbtOps.INSTANCE, StringTag.valueOf("realistic_worldgen:unknown")).isError());
        var missing = registry(Biomes.PLAINS);
        assertTrue(LegacyBiomePalette.reading(missing.holderByNameCodec()).parse(NbtOps.INSTANCE, key).isError());
    }
}
