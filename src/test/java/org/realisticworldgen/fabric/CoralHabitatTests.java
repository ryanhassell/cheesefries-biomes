package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class CoralHabitatTests {
    private static final Identifier BAY = Identifier.parse("realistic_worldgen:bioluminescent_bay");

    @Test void coralGardeningFollowsTheWaterTargetAcrossTheBayMouth() throws Exception {
        var biomes = new BiomeSurvey(ROOT).biomes;
        var tag = BiomeTags.PRODUCES_CORALS_FROM_BONEMEAL;
        var bay = biomes.get(BAY).orElseThrow();
        var river = biomes.get(Biomes.RIVER).orElseThrow();
        assertTrue(biomes.get(Biomes.WARM_OCEAN).orElseThrow().is(tag));
        assertTrue(bay.is(tag));
        assertFalse(river.is(tag));
        for (var other : List.of("blue_hole", "oasis", "thermokarst"))
            assertFalse(biomes.get(Identifier.parse("realistic_worldgen:" + other)).orElseThrow().is(tag), other);

        // BoneMealItem checks each displaced target. The resolved boundary can wander across x = 0.
        var manager = new BiomeManager((x, y, z) -> x < 0 ? bay : river, BiomeManager.obfuscateSeed(847L));
        int coralTargets = 0;
        for (int z = -8; z < 8; z++) {
            for (int x = -4; x < 4; x++) {
                var target = manager.getBiome(x, 144, z);
                assertEquals(target == bay, target.is(tag));
                if (target.is(tag)) coralTargets++;
            }
        }
        assertTrue(coralTargets > 0 && coralTargets < 128);
    }

    @Test void removingTheBaySlotLeavesVanillaCoralGardeningAvailable() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(slots.remove("bioluminescent_bays"));
            var source = survey.decode(preset).getBiomeSource();
            var possible = source.possibleBiomes();
            assertFalse(possible.contains(survey.biomes.get(BAY).orElseThrow()), size);
            var warmOcean = survey.biomes.get(Biomes.WARM_OCEAN).orElseThrow();
            assertTrue(possible.contains(warmOcean) && warmOcean.is(BiomeTags.PRODUCES_CORALS_FROM_BONEMEAL), size);
        }
    }
}
