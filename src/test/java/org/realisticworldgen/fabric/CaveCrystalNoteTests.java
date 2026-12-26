package org.realisticworldgen.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CaveCrystalNoteTests {
    private static JsonObject read(String path) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources", path))).getAsJsonObject();
    }

    @Test void eitherSpecimenCountsWithoutRequiringBothOrNewTerrain() throws IOException {
        var page = read("data/cheesefries_biomes/advancement/prospecting/stone_in_bloom.json");
        assertEquals("realistic_worldgen:prospecting/root", page.get("parent").getAsString());
        assertFalse(page.has("rewards"));
        var criteria = page.getAsJsonObject("criteria");
        assertEquals(Set.of("specimen"), criteria.keySet());
        var sample = criteria.getAsJsonObject("specimen");
        assertEquals("minecraft:inventory_changed", sample.get("trigger").getAsString());
        var conditions = sample.getAsJsonObject("conditions");
        assertEquals(Set.of("items"), conditions.keySet());
        // Two predicates here would require both crystals together.
        var predicates = conditions.getAsJsonArray("items");
        assertEquals(1, predicates.size());
        var either = predicates.get(0).getAsJsonObject();
        assertEquals(Set.of("items"), either.keySet());
        var ids = either.getAsJsonArray("items");
        assertEquals(2, ids.size());
        assertEquals(Set.of("realistic_worldgen:aragonite_bush", "realistic_worldgen:anthodite_tuft"),
                Set.of(ids.get(0).getAsString(), ids.get(1).getAsString()));

        var display = page.getAsJsonObject("display");
        assertEquals("realistic_worldgen:aragonite_bush", display.getAsJsonObject("icon").get("id").getAsString());
        assertFalse(display.get("show_toast").getAsBoolean());
        assertFalse(display.get("announce_to_chat").getAsBoolean());
        var lang = read("assets/cheesefries_biomes/lang/en_us.json");
        for (var field : Set.of("title", "description")) {
            var key = display.getAsJsonObject(field).get("translate").getAsString();
            assertFalse(lang.get(key).getAsString().isBlank(), key);
        }
    }
}
