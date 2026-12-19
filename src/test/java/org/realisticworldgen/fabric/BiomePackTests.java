package org.realisticworldgen.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BiomePackTests {
    private static final Path ROOT = Path.of("src/main/resources");
    private static final Path BIOMES = Path.of("data/realistic_worldgen/worldgen/biome");

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    @Test void everyPresetUsesTheSameInstalledBiomes() throws IOException {
        Path presets = ROOT.resolve("resourcepacks/planet_presets/data/realistic_worldgen/worldgen/world_preset");
        try (var entries = Files.list(presets)) {
            assertEquals(Set.of("small.json", "medium.json", "large.json", "very_large.json"),
                    entries.map(p -> p.getFileName().toString()).collect(Collectors.toSet()));
        }
        try (var entries = Files.list(ROOT.resolve(BIOMES))) {
            assertEquals(69, entries.filter(p -> p.toString().endsWith(".json")).count());
        }
        assertFalse(Files.exists(ROOT.resolve(BIOMES).resolve("ice_caves.json")));
        assertFalse(read(ROOT.resolve("data/minecraft/tags/worldgen/biome/is_overworld.json"))
                .toString().contains("realistic_worldgen:ice_caves"));
        for (String name : Set.of("small", "medium", "large", "very_large")) {
            var source = read(presets.resolve(name + ".json")).getAsJsonObject("dimensions")
                    .getAsJsonObject("minecraft:overworld").getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertFalse(source.has("ice_caves"), name);
            assertTrue(source.toString().contains("realistic_worldgen:kelp_forest"));
            for (var field : source.entrySet()) {
                if (!field.getValue().isJsonPrimitive()) continue;
                String value = field.getValue().getAsString();
                if (value.startsWith("realistic_worldgen:")) {
                    assertTrue(Files.isRegularFile(ROOT.resolve(BIOMES).resolve(value.split(":")[1] + ".json")), value);
                }
            }
        }
    }

    @Test void everySizeMapsTheSameBiomeSlotsAndCoversTheInstalledSet() throws IOException {
        Path presets = ROOT.resolve("resourcepacks/planet_presets/data/realistic_worldgen/worldgen/world_preset");
        JsonObject expected = null;
        for (String name : Set.of("small", "medium", "large", "very_large")) {
            var source = read(presets.resolve(name + ".json")).getAsJsonObject("dimensions")
                    .getAsJsonObject("minecraft:overworld").getAsJsonObject("generator").getAsJsonObject("biome_source");
            if (expected == null) expected = source;
            assertEquals(expected, source, name);
            var references = source.entrySet().stream().filter(e -> e.getValue().isJsonPrimitive())
                    .map(e -> e.getValue().getAsString()).collect(Collectors.toSet());
            try (var entries = Files.list(ROOT.resolve(BIOMES))) {
                for (var path : entries.toList()) {
                    String id = "realistic_worldgen:" + path.getFileName().toString().replace(".json", "");
                    assertTrue(references.contains(id), name + " missing " + id);
                }
            }
        }
    }

    @Test void enablingMobsOnlyChangesSpawnRules() throws IOException {
        Path custom = ROOT.resolve("resourcepacks/animal_spawns").resolve(BIOMES);
        try (var entries = Files.list(custom)) {
            for (var path : entries.toList()) {
                var original = read(ROOT.resolve(BIOMES).resolve(path.getFileName()));
                var overlay = read(path);
                String rule = "minecraft:gameplay/natural_mob_spawns";
                original.getAsJsonObject("attributes").remove(rule);
                var spawns = overlay.getAsJsonObject("attributes").remove(rule);
                assertTrue(spawns.toString().contains("realistic_worldgen:"), path.toString());
                assertEquals(original, overlay, path.toString());
            }
        }
    }

    @Test void customAnimalSpawnsStayInTheOptionalPack() throws IOException {
        Path custom = ROOT.resolve("resourcepacks/animal_spawns").resolve(BIOMES);
        assertTrue(read(custom.resolve("kelp_forest.json")).toString().contains("realistic_worldgen:sea_otter"));
        try (var entries = Files.list(ROOT.resolve(BIOMES))) {
            for (Path path : entries.toList()) {
                var attributes = read(path).getAsJsonObject("attributes");
                if (attributes == null) continue;
                var spawns = attributes.get("minecraft:gameplay/natural_mob_spawns");
                if (spawns != null) assertFalse(spawns.toString().contains("realistic_worldgen:"), path.toString());
            }
        }
        try (var entries = Files.list(custom)) {
            for (Path path : entries.toList()) assertTrue(Files.isRegularFile(ROOT.resolve(BIOMES).resolve(path.getFileName())));
        }
    }
}
