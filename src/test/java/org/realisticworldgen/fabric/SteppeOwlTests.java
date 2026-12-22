package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.GaleSteppe;
import org.realisticworldgen.planet.TermiteMounds;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class SteppeOwlTests {
    @Test void coolOpenGroundNeedsItsOwnAlternative() {
        double thermal = -.20;
        assertTrue(thermal > GaleSteppe.COOL_LOW + GaleSteppe.COOL_FADE && thermal < GaleSteppe.COOL_HIGH);
        assertFalse(MobSpawns.owlGround(false, false, false, thermal > TermiteMounds.WARM_LOW, true));
        assertFalse(MobSpawns.owlGround(false, false, false, true, false));
        for (int q = -17; q <= 17; q++) {
            for (int offset = 0; offset < 4; offset++)
                assertEquals(q * 4 + 2, SteppeOwls.centre(q * 4 + offset));
        }
    }

    @Test void requireTheRealSteppeAndItsNamedSlot() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var steppe = survey.biomes.get(Identifier.parse("realistic_worldgen:gale_steppe")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var source = survey.decode(preset).getBiomeSource();
            assertTrue(SteppeOwls.namedSteppe(source, steppe), size);
            assertFalse(SteppeOwls.namedSteppe(source, plains), size);
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(slots.remove("gale_steppe"));
            assertFalse(SteppeOwls.namedSteppe(survey.decode(preset).getBiomeSource(), steppe), size);
            slots.addProperty("gale_steppe", "minecraft:plains");
            assertFalse(SteppeOwls.namedSteppe(survey.decode(preset).getBiomeSource(), steppe), size);
        }
    }
}
