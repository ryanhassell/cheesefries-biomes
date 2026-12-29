package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.IceShelves;
import org.realisticworldgen.planet.PlanetConfig;

import static org.junit.jupiter.api.Assertions.*;

class ShoreExposureAuditTests {
    @Test void everyControlRemovesOnlyTheSteppeBindingAndLeavesTheInputIntact() throws IOException {
        var presets = BiomePackTests.ROOT.resolve("resourcepacks/planet_presets").resolve(BiomePackTests.PRESETS);
        for (String name : List.of("small", "medium", "large", "very_large")) {
            var original = BiomePackTests.read(presets.resolve(name + ".json"));
            var reference = original.deepCopy();
            var disabled = ShoreExposureAudit.withoutSteppe(original);
            assertEquals(reference, original);
            assertThrows(IllegalArgumentException.class, () -> ShoreExposureAudit.withoutSteppe(disabled));
            disabled.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source")
                    .addProperty("gale_steppe", "realistic_worldgen:gale_steppe");
            assertEquals(reference, disabled);
        }
    }

    @Test void shoreModelKeepsGeneratorSwitchesEvenWhenTheDimensionsMatch() throws IOException {
        var presets = BiomePackTests.ROOT.resolve("resourcepacks/planet_presets").resolve(BiomePackTests.PRESETS);
        var tiny = new PlanetConfig(4096, 32, 8, .70, 1, .45, 63, PlanetConfig.Topology.BOUNDED, true);
        for (String name : List.of("small", "large", "very_large", "legacy")) {
            var data = BiomePackTests.read(presets.resolve((name.equals("legacy") ? "small" : name) + ".json"));
            var generator = data.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            if (name.equals("legacy")) {
                generator.remove("coastal_karst");
                generator.remove("alpine_lake_beds");
                generator.remove("bounded_ice_fronts");
                generator.remove("tapered_sea_stacks");
                generator.addProperty("raised_shores", false);
            }
            var model = ShoreExposureAudit.terrain(12, tiny, generator);
            assertEquals(!name.equals("legacy"), model.alpineLakeBeds(), name);
            assertEquals(name.equals("small"), model.coastalKarst(), name);
            assertEquals(!name.equals("legacy"), model.taperedSeaStacks(), name);
            assertEquals(name.equals("small") || name.equals("large"), model.raisedShores(), name);
            assertThrows(IllegalStateException.class, () -> IceShelves.configureFront(model, !name.equals("small")), name);
        }
    }

    @Test void diagonalSeaAndHaloIncludeBothEdgesOfTheBackshore() {
        var wet = new boolean[48][48];
        assertEquals(13, ShoreExposureAudit.distance(wet, 12, 35));
        wet[47][0] = true;
        assertEquals(12, ShoreExposureAudit.distance(wet, 12, 35));
        wet[30][17] = true;
        assertEquals(5, ShoreExposureAudit.distance(wet, 12, 35));
        wet[39][8] = true;
        assertEquals(4, ShoreExposureAudit.distance(wet, 12, 35));
        wet[35][12] = true;
        assertEquals(0, ShoreExposureAudit.distance(wet, 12, 35));
    }

    @Test void dappledForestCountsAsRootedWoodlandOnTheCoast() throws IOException {
        var registry = new BiomeSurvey(BiomePackTests.ROOT).biomes;
        var wood = registry.getOrThrow(Biomes.DAPPLED_FOREST);
        assertTrue(wood.value().getGenerationSettings().features().stream().flatMap(step -> step.stream())
                .anyMatch(feature -> feature.unwrapKey().orElseThrow().identifier().toString().equals("minecraft:trees_dappled_forest")));
        assertTrue(ShoreExposureAudit.treeBearing(wood));
        assertTrue(ShoreExposureAudit.treeBearing(registry.getOrThrow(Biomes.BIRCH_FOREST)));
        assertFalse(ShoreExposureAudit.treeBearing(registry.getOrThrow(Biomes.STONY_SHORE)));
        assertFalse(ShoreExposureAudit.treeBearing(registry.getOrThrow(Biomes.MEADOW)));
    }

    @Test void dryBeachCanResolveWoodlandAtTreePlacementHeight() throws IOException {
        // Seed 847, Very Large, backshore window 4. Only the two observed quarts are needed.
        var registry = new BiomeSurvey(BiomePackTests.ROOT).biomes;
        var beach = registry.getOrThrow(Biomes.BEACH);
        var taiga = registry.getOrThrow(Biomes.SNOWY_TAIGA);
        var floor = new BlockPos(-338596, 64, 314884);
        var lookup = BiomeSurvey.Lookup.create(847L, -64, 384, (x, y, z) -> {
            if (x == -84650 && y == 15 && z == 78720) return beach;
            if (x == -84650 && y == 16 && z == 78721) return taiga;
            throw new AssertionError("Unexpected quart");
        });
        double dry = Double.NEGATIVE_INFINITY;
        assertSame(beach, lookup.manager().getBiome(floor));
        assertSame(taiga, lookup.manager().getBiome(new BlockPos(-338596, 64, 314887)));
        assertFalse(ShoreExposureAudit.treeBearing(beach));
        assertTrue(ShoreExposureAudit.treesOverSediment(lookup, floor, beach, 63, 64, dry));
        assertFalse(ShoreExposureAudit.treesOverSediment(lookup, floor, taiga, 63, 64, dry));
        assertFalse(ShoreExposureAudit.treesOverSediment(lookup, floor, beach, 63, 64, 65));
        assertFalse(ShoreExposureAudit.treesOverSediment(lookup, floor, beach, 63, 68, dry));
        for (var key : List.of(Biomes.BEACH, Biomes.MANGROVE_SWAMP)) {
            var uniform = BiomeSurvey.Lookup.create(847L, -64, 384, (x, y, z) -> registry.getOrThrow(key));
            assertFalse(ShoreExposureAudit.treesOverSediment(uniform, floor, beach, 63, 64, dry));
        }
    }

    @Test void historicalLimitsAreInclusiveAndShortRunsCannotPass() {
        assertEquals("INCOMPLETE", ShoreExposureAudit.verdict(19999, 0, 1000, 0));
        assertEquals("INCOMPLETE", ShoreExposureAudit.verdict(20000, 0, 0, 0));
        assertEquals("WITHIN_LIMIT", ShoreExposureAudit.verdict(20000, 300, 1000, 30));
        assertEquals("OVER_LIMIT", ShoreExposureAudit.verdict(20000, 301, 1000, 30));
        assertEquals("OVER_LIMIT", ShoreExposureAudit.verdict(20000, 300, 1000, 31));
    }
}
