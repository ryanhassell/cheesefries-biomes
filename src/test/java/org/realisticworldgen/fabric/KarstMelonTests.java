package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class KarstMelonTests {
    @Test void sparseMelonsShareVanillaSeedsAndRespectTheInlandKarstSlot() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var inland = survey.biomes.get(Identifier.parse("realistic_worldgen:tower_karst")).orElseThrow();
        var drowned = survey.biomes.get(Identifier.parse("realistic_worldgen:drowned_tower_karst")).orElseThrow();
        var melons = Identifier.parse("minecraft:patch_melon_sparse");
        var dense = Identifier.parse("minecraft:patch_melon");
        int step = GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var json = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var generator = survey.decode(json);
            generator.validate();
            var possible = List.copyOf(generator.getBiomeSource().possibleBiomes());
            assertTrue(possible.contains(inland), size);
            var plants = generator.getBiomeGenerationSettings(inland).features().get(step);
            assertEquals(1, plants.stream().filter(f -> f.is(melons)).count(), size);
            assertFalse(plants.stream().anyMatch(f -> f.is(dense)), size);
            assertFalse(generator.getBiomeGenerationSettings(drowned).features().get(step).stream()
                    .anyMatch(f -> f.is(melons) || f.is(dense)), size);

            // The sparse jungle patch already has a seed. Adding it to this biome
            // must leave the order of every feature in every step intact.
            var with = FeatureSorter.buildFeaturesPerStep(possible,
                    b -> generator.getBiomeGenerationSettings(b).features(), true);
            var without = FeatureSorter.buildFeaturesPerStep(possible, b -> {
                var stages = new ArrayList<>(generator.getBiomeGenerationSettings(b).features());
                if (b == inland)
                    stages.set(step, HolderSet.direct(plants.stream().filter(f -> !f.is(melons)).toList()));
                return stages;
            }, true);
            assertEquals(without.size(), with.size(), size);
            for (int i = 0; i < with.size(); i++)
                assertEquals(without.get(i).features(), with.get(i).features(), size + " step " + i);

            json.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source")
                    .remove(PlanetBiomeSource.Named.TOWER_KARST.field);
            var optedOut = survey.decode(json);
            optedOut.validate();
            var remaining = optedOut.getBiomeSource().possibleBiomes();
            assertFalse(remaining.contains(inland), size);
            assertTrue(remaining.contains(drowned), size);
        }
    }
}
