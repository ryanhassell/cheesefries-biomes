package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class PlanetPresetTests {
    private static BiomeSurvey survey;

    @BeforeAll static void loadBiomes() throws IOException {
        survey = new BiomeSurvey(ROOT);
    }

    @Test void overridesOnlyAddTheNamedSlotsRecognizedByWorldgen() throws IOException {
        for (String size : List.of("small", "medium", "large", "very_large")) {
            String file = PRESETS + size + ".json";
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(file));
            var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            var seen = new HashSet<Identifier>();
            for (var slot : PlanetBiomeSource.Named.values()) {
                assertTrue(source.has(slot), size + " missing " + slot.field);
                var holder = source.named(slot).orElseThrow();
                var id = holder.unwrapKey().orElseThrow().identifier();
                assertTrue(source.possibleBiomes().contains(holder), id.toString());
                assertTrue(seen.add(id), size + " duplicate " + id);
                assertEquals(id.toString(), slots.remove(slot.field).getAsString(), size + " " + slot.field);
            }
            assertEquals(69, seen.size(), size);
            // The unprefixed resource belongs to the World Generator dependency.
            try (var stream = PlanetChunkGenerator.class.getResourceAsStream("/" + file)) {
                assertNotNull(stream, file);
                var original = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                assertEquals(original, preset, size + " changed World Generator settings");
            }
        }
    }
}
