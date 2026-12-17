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
            assertEquals(70, entries.filter(p -> p.toString().endsWith(".json")).count());
        }
        for (String name : Set.of("small", "medium", "large", "very_large")) {
            var source = read(presets.resolve(name + ".json")).getAsJsonObject("dimensions")
                    .getAsJsonObject("minecraft:overworld").getAsJsonObject("generator").getAsJsonObject("biome_source");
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
