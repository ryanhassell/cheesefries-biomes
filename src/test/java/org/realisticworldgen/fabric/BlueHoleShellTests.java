package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.nautilus.ZombieNautilusVariant;
import net.minecraft.world.entity.variant.PriorityProvider;
import net.minecraft.world.entity.variant.SpawnContext;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class BlueHoleShellTests {
    @Test void onlyBlueHoleJockeysJoinWarmOceanInSelectingCoralShells() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var hole = survey.biomes.get(Identifier.parse("realistic_worldgen:blue_hole")).orElseThrow();
        var ocean = survey.biomes.get(Biomes.WARM_OCEAN).orElseThrow();
        // The mount comes from the drowned's jockey roll, never a second spawn entry.
        assertFalse(hole.is(BiomeTags.MORE_FREQUENT_DROWNED_SPAWNS));
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var monsters = hole.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.MONSTER).unwrap();
        assertEquals(1, monsters.size());
        assertSame(EntityTypes.DROWNED, monsters.getFirst().value().type());
        assertEquals(5, monsters.getFirst().weight());

        var ops = HolderLookup.Provider.create(Stream.of(survey.biomes)).createSerializationContext(JsonOps.INSTANCE);
        var variants = new HashMap<String, ZombieNautilusVariant>();
        for (String name : List.of("temperate", "warm")) {
            String file = "/data/minecraft/zombie_nautilus_variant/" + name + ".json";
            try (var stream = getClass().getResourceAsStream(file)) {
                assertNotNull(stream, file);
                var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                variants.put(name, ZombieNautilusVariant.DIRECT_CODEC.parse(ops, json).getOrThrow());
            }
        }
        for (var biome : survey.biomes.listElements().toList()) {
            var context = new SpawnContext(BlockPos.ZERO, null, null, biome);
            var expected = biome == hole || biome == ocean ? "warm" : "temperate";
            assertEquals(List.of(expected), PriorityProvider.select(variants.keySet().stream(), variants::get, context)
                    .toList(), biome.key().identifier().toString());
        }

        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            assertTrue(survey.decode(preset).getBiomeSource().possibleBiomes().contains(hole), size);
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(slots.remove("blue_holes"));
            var possible = survey.decode(preset).getBiomeSource().possibleBiomes();
            assertFalse(possible.contains(hole), size);
            assertTrue(possible.contains(ocean), size);
        }
    }
}
