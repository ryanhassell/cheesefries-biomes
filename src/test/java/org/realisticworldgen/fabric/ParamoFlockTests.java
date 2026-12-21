package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.sheep.SheepColorSpawnRules;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParamoFlockTests {
    @Test void uplandFlocksFollowWindsweptHillsWhileTheMoorStaysTemperate() throws Exception {
        var biomes = new BiomeSurvey(BiomePackTests.ROOT).biomes;
        var paramo = biomes.get(Identifier.parse("realistic_worldgen:paramo")).orElseThrow();
        var moor = biomes.get(Identifier.parse("realistic_worldgen:heather_moor")).orElseThrow();
        assertFalse(paramo.is(BiomeTags.SPAWNS_WARM_VARIANT_FARM_ANIMALS));
        var mountain = fleece(biomes.get(Biomes.WINDSWEPT_HILLS).orElseThrow());
        var plains = fleece(biomes.get(Biomes.PLAINS).orElseThrow());
        assertNotEquals(plains, mountain);
        assertIterableEquals(mountain, fleece(paramo));
        assertIterableEquals(plains, fleece(moor));

        // The vanilla tag also selects cow, pig and chicken variants. Only sheep
        // among those four have a natural spawn entry on this high grassland.
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var rows = paramo.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(rows.stream().anyMatch(r -> r.value().type() == EntityTypes.SHEEP && r.weight() == 6));
        for (var type : List.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.CHICKEN))
            assertFalse(rows.stream().anyMatch(r -> r.value().type() == type));
    }

    private static List<DyeColor> fleece(Holder<Biome> biome) {
        var random = RandomSource.create(847L);
        return java.util.stream.IntStream.range(0, 256)
                .mapToObj(i -> SheepColorSpawnRules.getSheepColor(biome, random)).toList();
    }
}
