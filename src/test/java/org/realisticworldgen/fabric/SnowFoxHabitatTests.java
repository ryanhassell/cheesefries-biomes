package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SnowFoxHabitatTests {
    @Test void snowFoxesUseOnlyTheThreeFrozenFoxHabitats() throws IOException {
        var biomes = new BiomeSurvey(BiomePackTests.ROOT).biomes;
        // Firn, dry patterned-ground centres and thermokarst tussocks.
        var ground = Map.of("glacier", Blocks.SNOW_BLOCK,
                "patterned_ground", Blocks.COARSE_DIRT, "thermokarst", Blocks.PODZOL);
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        for (var entry : ground.entrySet()) {
            String name = entry.getKey();
            var biome = biomes.get(Identifier.parse("realistic_worldgen:" + name)).orElseThrow().value();
            assertEquals(Biome.Precipitation.SNOW, biome.getPrecipitationAt(BlockPos.ZERO, 63), name);
            var creatures = biome.getAttributes().applyModifier(attr, attr.defaultValue())
                    .getMobsToSpawn(MobCategory.CREATURE).unwrap();
            assertTrue(creatures.stream().anyMatch(row -> row.value().type() == EntityTypes.FOX), name);
            assertTrue(admitsFox(entry.getValue(), 9), name);
            assertFalse(admitsFox(entry.getValue(), 8), name);
        }
        assertFalse(admitsFox(Blocks.PACKED_ICE, 15));
        assertFalse(admitsFox(Blocks.GRAVEL, 15));
        assertEquals(Fox.Variant.SNOW, Fox.Variant.byBiome(biomes.get(Biomes.SNOWY_TAIGA).orElseThrow()));
        assertEquals(Fox.Variant.RED, Fox.Variant.byBiome(biomes.get(Biomes.TAIGA).orElseThrow()));

        // The same selector used by Fox.finalizeSpawn, including red fox controls
        // on Gale Steppe, Heather Moor and Gypsum Dunes.
        var selected = biomes.listElements()
                .filter(holder -> holder.key().identifier().getNamespace().equals("realistic_worldgen"))
                .filter(holder -> Fox.Variant.byBiome(holder) == Fox.Variant.SNOW)
                .map(holder -> holder.key().identifier().getPath()).collect(Collectors.toSet());
        assertEquals(ground.keySet(), selected);
    }

    private static boolean admitsFox(Block floor, int brightness) {
        var pos = new BlockPos(0, 64, 0);
        var level = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> pos.below().equals(args[0])
                            ? floor.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    case "getRawBrightness" -> brightness;
                    default -> throw new AssertionError(method);
                });
        return SpawnPlacements.checkSpawnRules(EntityTypes.FOX, level, EntitySpawnReason.NATURAL,
                pos, RandomSource.create(847L));
    }
}
