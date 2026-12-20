package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.chicken.ChickenVariant;
import net.minecraft.world.entity.animal.cow.CowVariant;
import net.minecraft.world.entity.animal.pig.PigVariant;
import net.minecraft.world.entity.variant.PriorityProvider;
import net.minecraft.world.entity.variant.SpawnContext;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KarstAnimalVariantTests {
    private static final List<String> KARST = List.of("stone_forest", "tower_karst", "tiankeng");

    @Test void warmKarstUsesJungleVariantsWithoutGrantingJungleMembership() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        checkVariants(survey, "chicken", ChickenVariant.DIRECT_CODEC);
        checkVariants(survey, "cow", CowVariant.DIRECT_CODEC);
        checkVariants(survey, "pig", PigVariant.DIRECT_CODEC);
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        for (var name : KARST) {
            var h = survey.biomes.get(Identifier.parse("realistic_worldgen:" + name)).orElseThrow();
            assertFalse(h.is(BiomeTags.IS_JUNGLE));
            assertFalse(h.is(BiomeTags.HAS_JUNGLE_TEMPLE));
            var spawns = h.value().getAttributes().applyModifier(attr, attr.defaultValue());
            var creatures = spawns.getMobsToSpawn(MobCategory.CREATURE).unwrap().stream()
                    .map(row -> row.value().type()).collect(Collectors.toSet());
            assertTrue(creatures.contains(EntityTypes.PARROT));
            boolean tower = name.equals("tower_karst");
            assertTrue(creatures.contains(EntityTypes.CHICKEN));
            assertEquals(tower, creatures.contains(EntityTypes.COW));
            assertEquals(tower, creatures.contains(EntityTypes.PIG));
            for (var species : List.of(EntityTypes.CHICKEN, EntityTypes.COW, EntityTypes.PIG)) {
                if (!creatures.contains(species)) continue;
                assertTrue(admits(species, true, 15));
                assertFalse(admits(species, false, 15));
                assertFalse(admits(species, true, 0));
            }
        }
    }

    // Rebind vanilla's selectors to this pack's biome holders, as a server data reload does.
    private static <T extends PriorityProvider<SpawnContext, ?>> void checkVariants(
            BiomeSurvey survey, String species, Codec<T> codec) throws IOException {
        var ops = HolderLookup.Provider.create(Stream.of(survey.biomes)).createSerializationContext(JsonOps.INSTANCE);
        var variants = new HashMap<String, T>();
        for (var name : List.of("cold", "temperate", "warm")) {
            String file = "/data/minecraft/" + species + "_variant/" + name + ".json";
            try (var stream = KarstAnimalVariantTests.class.getResourceAsStream(file)) {
                assertNotNull(stream, file);
                var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                variants.put(name, codec.parse(ops, data).getOrThrow());
            }
        }
        var controls = new HashMap<>(Map.of(
                "minecraft:jungle", "warm", "minecraft:taiga", "cold", "minecraft:plains", "temperate",
                "realistic_worldgen:drowned_tower_karst", "temperate", "realistic_worldgen:caldera", "temperate",
                "realistic_worldgen:heather_moor", "temperate"));
        for (var name : KARST) controls.put("realistic_worldgen:" + name, "warm");
        for (var id : controls.keySet()) {
            var h = survey.biomes.get(Identifier.parse(id)).orElseThrow();
            var context = new SpawnContext(BlockPos.ZERO, null, null, h);
            assertEquals(List.of(controls.get(id)), PriorityProvider.select(variants.keySet().stream(), variants::get, context)
                    .toList(), species + " in " + id);
        }
    }

    private static boolean admits(EntityType<?> type, boolean grass, int light) {
        var level = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> BlockPos.ZERO.below().equals(args[0])
                            ? (grass ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState() : Blocks.AIR.defaultBlockState();
                    case "getRawBrightness" -> light;
                    default -> throw new AssertionError(method);
                });
        return SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL, BlockPos.ZERO, RandomSource.create(847));
    }
}
