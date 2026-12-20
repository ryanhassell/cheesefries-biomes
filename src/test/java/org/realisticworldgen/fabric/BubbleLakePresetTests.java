package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FeatureSorter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class BubbleLakePresetTests {
    @Test void splitKeepsRiverTagsAndDecorationOrder() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var lake = survey.biomes.get(Identifier.parse("realistic_worldgen:bubble_lakes")).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var tags = river.tags().collect(Collectors.toSet());
        assertTrue(tags.stream().anyMatch(k -> k.location().getPath().equals("has_structure/trial_chambers")));
        assertEquals(tags, lake.tags().collect(Collectors.toSet()));
        var prior = survey.biomes.get(Identifier.parse("realistic_worldgen:dry_valleys")).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertTrue(slots.remove("bubble_lake_claims").getAsBoolean());
            var old = survey.decode(preset);
            slots.addProperty("bubble_lake_claims", true);
            var next = survey.decode(preset);
            next.validate();
            var possible = List.copyOf(next.getBiomeSource().possibleBiomes());
            assertTrue(possible.containsAll(List.of(lake, river)));
            assertEquals(List.copyOf(old.getBiomeSource().possibleBiomes()), possible);
            assertEquals(next.getBiomeGenerationSettings(river).features().stream().map(h -> h.stream().map(f -> f.unwrapKey().orElseThrow()).toList()).toList(),
                    next.getBiomeGenerationSettings(lake).features().stream().map(h -> h.stream().map(f -> f.unwrapKey().orElseThrow()).toList()).toList());
            // The old dormant slot was dry valleys plus freeze_top_layer in the last step.
            var dormant = new ArrayList<>(old.getBiomeGenerationSettings(prior).features());
            dormant.set(10, old.getBiomeGenerationSettings(river).features().get(10));
            var before = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> b == lake ? dormant : old.getBiomeGenerationSettings(b).features(), true);
            var after = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> next.getBiomeGenerationSettings(b).features(), true);
            assertEquals(before.size(), after.size());
            for (int step = 0; step < before.size(); step++)
                assertEquals(before.get(step).features(), after.get(step).features(), size + " step " + step);
        }
    }
}
