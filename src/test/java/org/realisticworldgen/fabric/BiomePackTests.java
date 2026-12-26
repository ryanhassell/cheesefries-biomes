package org.realisticworldgen.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BiomePackTests {
    static final Path ROOT = Path.of("src/main/resources");
    static final String BIOMES = "data/realistic_worldgen/worldgen/biome";
    static final String PRESETS = "data/realistic_worldgen/worldgen/world_preset/";
    private static final String SPAWNS = "minecraft:gameplay/natural_mob_spawns";

    static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    @Test void everyPresetUsesTheSameInstalledBiomes() throws IOException {
        Path presets = ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS);
        try (var entries = Files.list(presets)) {
            assertEquals(Set.of("small.json", "medium.json", "large.json", "very_large.json"),
                    entries.map(p -> p.getFileName().toString()).collect(Collectors.toSet()));
        }
        try (var entries = Files.list(ROOT.resolve(BIOMES))) {
            // 63 active biomes and one silent registry entry for existing chunk palettes.
            assertEquals(64, entries.filter(p -> p.toString().endsWith(".json")).count());
        }
        for (var retired : Set.of("ice_caves", "muddy_river", "clear_river", "blackwater_river", "meltwater_river", "tufa_river"))
            assertFalse(Files.exists(ROOT.resolve(BIOMES).resolve(retired + ".json")), retired);
        assertFalse(read(ROOT.resolve("data/minecraft/tags/worldgen/biome/is_overworld.json"))
                .toString().contains("realistic_worldgen:ice_caves"));
        for (String name : Set.of("small", "medium", "large", "very_large")) {
            var source = read(presets.resolve(name + ".json")).getAsJsonObject("dimensions")
                    .getAsJsonObject("minecraft:overworld").getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertFalse(source.has("ice_caves"), name);
            assertFalse(source.toString().contains("fairy_chimneys"), name);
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
        Path presets = ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS);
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
                    if (id.equals("realistic_worldgen:fairy_chimneys")) {
                        assertFalse(references.contains(id));
                        var retired = read(path);
                        assertTrue(retired.getAsJsonObject("attributes").isEmpty());
                        assertTrue(retired.getAsJsonArray("features").isEmpty());
                        assertTrue(retired.getAsJsonArray("carvers").isEmpty());
                    } else {
                        assertTrue(references.contains(id), name + " missing " + id);
                    }
                }
            }
        }
    }

    @Test void biomeTagsAppendUniqueInstalledKeys() throws IOException {
        for (String namespace : Set.of("minecraft", "realistic_worldgen")) {
            try (var files = Files.walk(ROOT.resolve("data/" + namespace + "/tags/worldgen/biome"))) {
                for (var path : files.filter(Files::isRegularFile).toList()) {
                    var tag = read(path);
                    assertFalse(tag.get("replace").getAsBoolean(), path.toString());
                    var seen = new HashSet<String>();
                    for (var value : tag.getAsJsonArray("values")) {
                        String id = value.getAsString();
                        assertNotEquals("realistic_worldgen:fairy_chimneys", id, path.toString());
                        assertTrue(seen.add(id), path + " duplicate " + id);
                        assertTrue(id.startsWith("realistic_worldgen:"), id);
                        assertTrue(Files.isRegularFile(ROOT.resolve(BIOMES)
                                .resolve(id.substring(id.indexOf(':') + 1) + ".json")), path + " " + id);
                    }
                }
            }
        }
    }

    @Test void explicitClimateSettingsStayInRange() throws IOException {
        try (var entries = Files.list(ROOT.resolve(BIOMES))) {
            for (var path : entries.toList()) {
                var biome = read(path);
                assertTrue(biome.getAsJsonPrimitive("has_precipitation").isBoolean(), path.toString());
                var downfall = biome.getAsJsonPrimitive("downfall");
                assertTrue(downfall.isNumber() && downfall.getAsDouble() >= 0 && downfall.getAsDouble() <= 1,
                        path.toString());
                var temperature = biome.getAsJsonPrimitive("temperature");
                assertTrue(temperature.isNumber() && Double.isFinite(temperature.getAsDouble()), path.toString());
            }
        }
    }

    // Biome resources replace the whole file. No vanilla entry should disappear or
    // appear twice when the optional pack is active.
    private static Set<String> validateSpawns(JsonObject biome, Path file) {
        var rule = biome.getAsJsonObject("attributes").getAsJsonObject(SPAWNS);
        assertEquals("overlay", rule.get("modifier").getAsString(), file.toString());
        var args = rule.getAsJsonObject("argument");
        Set<String> entities = new HashSet<>();
        for (var category : args.getAsJsonObject("spawns_by_category").entrySet()) {
            for (var element : category.getValue().getAsJsonArray()) {
                var row = element.getAsJsonObject();
                String type = row.get("type").getAsString();
                String context = file + " " + category.getKey() + " " + type;
                assertTrue(entities.add(type), "Duplicate spawn " + context);
                assertTrue(row.get("weight").getAsBigDecimal().intValueExact() > 0, context);
                var count = row.get("count");
                if (count.isJsonObject()) {
                    var range = count.getAsJsonObject();
                    assertEquals("minecraft:uniform", range.get("type").getAsString(), context);
                    int min = range.get("min_inclusive").getAsBigDecimal().intValueExact();
                    int max = range.get("max_inclusive").getAsBigDecimal().intValueExact();
                    assertTrue(0 < min && min <= max, context);
                } else {
                    assertTrue(count.getAsBigDecimal().intValueExact() > 0, context);
                }
            }
        }
        for (String type : args.getAsJsonObject("spawn_costs").keySet()) {
            assertTrue(entities.contains(type), file + " unmatched cost " + type);
        }
        return entities;
    }

    // Both lake variants own the water as well as the roof. Keep the underwater rows
    // and their costs when the cave climate selects glowworm_lake instead of deep_cave_lake.
    @Test void glowwormLakeRetainsTheCaveLakeWaterTable() throws IOException {
        for (Path pack : java.util.List.of(ROOT, ROOT.resolve("resourcepacks/animal_spawns"))) {
            var folder = pack.resolve(BIOMES);
            var reference = read(folder.resolve("deep_cave_lake.json")).getAsJsonObject("attributes")
                    .getAsJsonObject(SPAWNS).getAsJsonObject("argument");
            var target = read(folder.resolve("glowworm_lake.json")).getAsJsonObject("attributes")
                    .getAsJsonObject(SPAWNS).getAsJsonObject("argument");
            var expected = reference.getAsJsonObject("spawns_by_category").getAsJsonArray("underground_water_creature");
            assertEquals(expected, target.getAsJsonObject("spawns_by_category")
                    .getAsJsonArray("underground_water_creature"), pack.toString());
            for (var row : expected) {
                var id = row.getAsJsonObject().get("type").getAsString();
                assertEquals(reference.getAsJsonObject("spawn_costs").get(id),
                        target.getAsJsonObject("spawn_costs").get(id), id);
            }
        }
    }

    @Test void enablingMobsOnlyAddsCustomSpawnRowsAndTheirCosts() throws IOException {
        Path custom = ROOT.resolve("resourcepacks/animal_spawns").resolve(BIOMES);
        try (var entries = Files.list(custom)) {
            for (var path : entries.toList()) {
                var original = read(ROOT.resolve(BIOMES).resolve(path.getFileName()));
                var overlay = read(path);
                var customTypes = validateSpawns(overlay, path);
                customTypes.removeIf(type -> !type.startsWith("realistic_worldgen:"));
                assertFalse(customTypes.isEmpty(), path.toString());
                var args = overlay.getAsJsonObject("attributes").getAsJsonObject(SPAWNS).getAsJsonObject("argument");
                for (var category : args.getAsJsonObject("spawns_by_category").entrySet()) {
                    category.getValue().getAsJsonArray().asList()
                            .removeIf(e -> customTypes.contains(e.getAsJsonObject().get("type").getAsString()));
                }
                customTypes.forEach(args.getAsJsonObject("spawn_costs")::remove);
                assertEquals(original, overlay, path.toString());
            }
        }
    }

    @Test void customAnimalSpawnsStayInTheOptionalPack() throws IOException {
        Path custom = ROOT.resolve("resourcepacks/animal_spawns").resolve(BIOMES);
        assertTrue(read(custom.resolve("kelp_forest.json")).toString().contains("realistic_worldgen:sea_otter"));
        try (var entries = Files.list(ROOT.resolve(BIOMES))) {
            for (Path path : entries.toList()) {
                var base = read(path);
                if (path.getFileName().toString().equals("fairy_chimneys.json")) {
                    // A compatibility entry for old palettes cannot introduce any spawns.
                    assertFalse(base.getAsJsonObject("attributes").has(SPAWNS));
                    assertFalse(Files.exists(custom.resolve(path.getFileName())));
                    continue;
                }
                assertTrue(validateSpawns(base, path).stream().allMatch(id -> id.startsWith("minecraft:")), path.toString());
                var attributes = base.getAsJsonObject("attributes");
                String probability = "minecraft:gameplay/creature_world_gen_spawn_probability";
                if (attributes.has(probability)) {
                    float p = attributes.get(probability).getAsFloat();
                    assertTrue(0 <= p && p <= 0.1f, path + " exceeds default creature generation probability");
                }
            }
        }
        try (var entries = Files.list(custom)) {
            for (Path path : entries.toList()) assertTrue(Files.isRegularFile(ROOT.resolve(BIOMES).resolve(path.getFileName())));
        }
    }
}
