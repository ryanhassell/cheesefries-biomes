package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.FeatureSorter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class MalpaisPresetTests {
    @Test void newPresetsSplitOnlyTheVolcanoSlotAndKeepFeatureIndices() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var plain = survey.biomes.get(Identifier.parse("realistic_worldgen:malpais")).orElseThrow();
        var volcano = survey.biomes.get(Identifier.parse("realistic_worldgen:volcano")).orElseThrow();
        // At r22 the inactive malpais had the same default feature lists as dry valleys.
        var prior = survey.biomes.get(Identifier.parse("realistic_worldgen:dry_valleys")).orElseThrow();
        for (var key : List.of("carvers", "features")) {
            assertEquals(read(ROOT.resolve(BIOMES + "/volcano.json")).get(key),
                    read(ROOT.resolve(BIOMES + "/malpais.json")).get(key));
        }
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertTrue(slots.remove("malpais_claims").getAsBoolean());
            var old = survey.decode(preset);
            slots.addProperty("malpais_claims", true);
            var next = survey.decode(preset);
            next.validate();
            var possible = List.copyOf(next.getBiomeSource().possibleBiomes());
            assertTrue(possible.containsAll(List.of(plain, volcano)));
            assertEquals(List.copyOf(old.getBiomeSource().possibleBiomes()), possible);
            var before = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> old.getBiomeGenerationSettings(b == plain ? prior : b).features(), true);
            var after = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> next.getBiomeGenerationSettings(b).features(), true);
            assertEquals(before.size(), after.size());
            for (int step = 0; step < before.size(); step++)
                assertEquals(before.get(step).features(), after.get(step).features(), size + " step " + step);
        }
    }
}
