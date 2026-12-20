package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.frog.FrogVariant;
import net.minecraft.world.entity.animal.frog.FrogVariants;
import net.minecraft.world.entity.variant.SpawnContext;
import net.minecraft.world.entity.variant.VariantUtils;
import net.minecraft.world.level.ServerLevelAccessor;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FrogHabitatTests {
    @Test void frogVariantsRespectTheDeltaAndMoorWithoutDisplacingVanillaHabitats() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var habitats = List.of("realistic_worldgen:inland_delta", "realistic_worldgen:heather_moor")
                .stream().map(id -> survey.biomes.get(Identifier.parse(id)).orElseThrow()).toList();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        for (var habitat : habitats) {
            var spawns = habitat.value().getAttributes().applyModifier(attr, attr.defaultValue());
            assertTrue(spawns.getMobsToSpawn(MobCategory.CREATURE).unwrap().stream()
                    .anyMatch(row -> row.value().type() == EntityTypes.FROG), habitat.key().toString());
        }
        var presets = BiomePackTests.ROOT.resolve("resourcepacks/planet_presets").resolve(BiomePackTests.PRESETS);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var generator = survey.decode(BiomePackTests.read(presets.resolve(size + ".json")));
            assertTrue(generator.getBiomeSource().possibleBiomes().containsAll(habitats), size);
        }

        // Decode the game's predicates against the actual merged biome tags.
        var ops = HolderLookup.Provider.create(Stream.of(survey.biomes)).createSerializationContext(JsonOps.INSTANCE);
        var frogs = new MappedRegistry<>(Registries.FROG_VARIANT, Lifecycle.stable());
        for (var key : List.of(FrogVariants.TEMPERATE, FrogVariants.COLD, FrogVariants.WARM)) {
            String path = "/data/minecraft/frog_variant/" + key.identifier().getPath() + ".json";
            try (var stream = FrogHabitatTests.class.getResourceAsStream(path)) {
                assertNotNull(stream, path);
                var json = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
                frogs.register(key, FrogVariant.DIRECT_CODEC.parse(ops, json).getOrThrow(), RegistrationInfo.BUILT_IN);
            }
        }
        frogs.freeze();
        var access = new RegistryAccess.ImmutableRegistryAccess(List.of(frogs));
        var random = RandomSource.create(847L);
        var level = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "registryAccess" -> access;
                    case "getRandom" -> random;
                    default -> throw new AssertionError(method);
                });
        var expected = Map.of(
                "realistic_worldgen:inland_delta", FrogVariants.WARM,
                "realistic_worldgen:heather_moor", FrogVariants.COLD,
                "realistic_worldgen:prairie_potholes", FrogVariants.TEMPERATE,
                "minecraft:mangrove_swamp", FrogVariants.WARM,
                "minecraft:grove", FrogVariants.COLD,
                "minecraft:swamp", FrogVariants.TEMPERATE);
        assertAll(expected.entrySet().stream().map(entry -> () -> {
            var biome = survey.biomes.get(Identifier.parse(entry.getKey())).orElseThrow();
            var context = new SpawnContext(BlockPos.ZERO, level, EnvironmentAttributeReader.EMPTY, biome);
            var selected = VariantUtils.selectVariantToSpawn(context, Registries.FROG_VARIANT).orElseThrow();
            assertEquals(entry.getValue(), selected.key(), entry.getKey());
        }));
    }
}
