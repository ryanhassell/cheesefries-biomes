package org.realisticworldgen.fabric;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.rabbit.Rabbit.Variant;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.season.RabbitCoatRule;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;
import static org.realisticworldgen.fabric.GlacierRabbitTests.*;

class OasisRabbitTests {
    @Test void oasisRabbitsUseTheDesertCoatOnTheGreenBank() throws Exception {
        var biomes = new BiomeSurvey(ROOT).biomes;
        var oasis = biomes.get(Identifier.parse("realistic_worldgen:oasis")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var rows = oasis.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(rows.stream().anyMatch(r -> r.value().type() == EntityTypes.RABBIT && r.weight() == 10));
        assertTrue(admits(Blocks.GRASS_BLOCK, 9));
        assertTrue(admits(Blocks.SAND, 9));
        assertFalse(admits(Blocks.GRASS_BLOCK, 8));
        assertFalse(admits(Blocks.GRAVEL, 15));

        var desert = coats(biomes.get(Biomes.DESERT).orElseThrow());
        assertEquals(Map.of(Variant.GOLD, 100), desert);
        assertEquals(desert, coats(oasis));
        assertFalse(oasis.is(BiomeTags.SPAWNS_WHITE_RABBITS));
        var ordinary = coats(biomes.get(Biomes.PLAINS).orElseThrow());
        for (var name : List.of("inland_delta", "lomas", "malpais"))
            assertEquals(ordinary, coats(biomes.get(Identifier.parse("realistic_worldgen:" + name)).orElseThrow()), name);

        // A born-gold rabbit stays gold even if moved to a cold cell.
        for (boolean winter : List.of(false, true))
            assertEquals(RabbitCoatRule.Action.KEEP, RabbitCoatRule.decide(Variant.GOLD.getSerializedName(), "", winter));
    }

    @Test void presetsWithoutAnOasisSlotKeepTheVanillaDesert() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var oasis = survey.biomes.get(Identifier.parse("realistic_worldgen:oasis")).orElseThrow();
        var desert = survey.biomes.get(Biomes.DESERT).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertTrue(survey.decode(preset).getBiomeSource().possibleBiomes().contains(oasis), size);
            assertNotNull(slots.remove("oasis"));
            var possible = survey.decode(preset).getBiomeSource().possibleBiomes();
            assertFalse(possible.contains(oasis), size);
            assertTrue(possible.contains(desert) && desert.is(BiomeTags.SPAWNS_GOLD_RABBITS), size);
        }
    }
}
