package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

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

    @Test void historicalLimitsAreInclusiveAndShortRunsCannotPass() {
        assertEquals("INCOMPLETE", ShoreExposureAudit.verdict(19999, 0, 1000, 0));
        assertEquals("INCOMPLETE", ShoreExposureAudit.verdict(20000, 0, 0, 0));
        assertEquals("WITHIN_LIMIT", ShoreExposureAudit.verdict(20000, 300, 1000, 30));
        assertEquals("OVER_LIMIT", ShoreExposureAudit.verdict(20000, 301, 1000, 30));
        assertEquals("OVER_LIMIT", ShoreExposureAudit.verdict(20000, 300, 1000, 31));
    }
}
