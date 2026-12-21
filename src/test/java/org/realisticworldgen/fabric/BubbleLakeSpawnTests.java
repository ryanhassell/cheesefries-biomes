package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class BubbleLakeSpawnTests {
    @Test void strandedLakeRowsUseTheVanillaWaterBandWithoutExpandingIt() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var lake = survey.biomes.get(Identifier.parse("realistic_worldgen:bubble_lakes")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var table = lake.value().getAttributes().applyModifier(attr, attr.defaultValue());
        for (var type : List.of(EntityTypes.SALMON, EntityTypes.SQUID)) {
            boolean salmon = type == EntityTypes.SALMON;
            var rows = table.getMobsToSpawn(salmon ? MobCategory.WATER_AMBIENT : MobCategory.WATER_CREATURE).unwrap();
            assertEquals(1, rows.size());
            var row = rows.getFirst();
            assertSame(type, row.value().type());
            assertEquals(salmon ? 5 : 2, row.weight());
            assertEquals(1, row.value().count().minInclusive());
            assertEquals(salmon ? 5 : 4, row.value().count().maxInclusive());

            // Seed 8, reduced 64-cell model, 3712/-6016 and 3456/4480.
            for (int bed : new int[]{71, 66}) {
                int top = bed == 71 ? 90 : 80;
                for (int y = bed + 1; y <= top; y++) {
                    assertFalse(admits(type, 63, y, bed, top));
                    int local = BubbleLakeSpawns.reference(63, y, bed, top);
                    assertEquals(admits(type, 63, y - top + 63, bed - top + 63, 63),
                            admits(type, local, y, bed, top), type + " at " + y);
                }
                assertTrue(admits(type, BubbleLakeSpawns.reference(63, top - 2, bed, top), top - 2, bed, top));
                assertEquals(63, BubbleLakeSpawns.reference(63, bed, bed, top));
                assertEquals(63, BubbleLakeSpawns.reference(63, top + 4, bed, top));
            }
        }
        assertEquals(63, BubbleLakeSpawns.reference(63, 72, 53, 80)); // already intersects the ocean band
        assertEquals(109, BubbleLakeSpawns.reference(96, 106, 98, 109));
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertTrue(BubbleLakeSpawns.enabled(survey.decode(preset).getBiomeSource()), size);
            slots.remove("bubble_lake_claims");
            assertFalse(BubbleLakeSpawns.enabled(survey.decode(preset).getBiomeSource()), size);
            slots.addProperty("bubble_lake_claims", false);
            assertFalse(BubbleLakeSpawns.enabled(survey.decode(preset).getBiomeSource()), size);
            slots.addProperty("bubble_lake_claims", true);
            slots.addProperty("bubble_lakes", "minecraft:river");
            assertFalse(BubbleLakeSpawns.enabled(survey.decode(preset).getBiomeSource()), size);
            slots.remove("bubble_lakes");
            assertFalse(BubbleLakeSpawns.enabled(survey.decode(preset).getBiomeSource()), size);
        }
    }

    @Test void firstWaterBlockAtSeaLevelHasNoVanillaSpawnDepth() throws Exception {
        new BiomeSurvey(ROOT);
        for (int sea : new int[]{63, 96}) {
            int bed = sea - 1, surface = sea + 16;
            for (var type : List.of(EntityTypes.SALMON, EntityTypes.SQUID)) {
                int accepted = 0;
                for (int y = sea; y <= surface; y++) {
                    // Vanilla still requires water BELOW the candidate at sea level.
                    assertFalse(admits(type, sea, y, bed, surface));
                    int local = BubbleLakeSpawns.reference(sea, y, bed, surface);
                    if (admits(type, local, y, bed, surface)) accepted++;
                    // A bed one block deeper already permits the sea-level position.
                    assertEquals(sea, BubbleLakeSpawns.reference(sea, y, bed - 1, surface));
                }
                assertEquals(13, accepted, type.toString());
                assertTrue(admits(type, sea, sea, bed - 1, surface));
                assertEquals(sea, BubbleLakeSpawns.reference(sea, sea, bed, surface));
                assertEquals(sea, BubbleLakeSpawns.reference(sea, surface, bed, surface));
            }
        }
    }

    private static boolean admits(EntityType<?> type, int reference, int y, int bed, int top) {
        var level = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getSeaLevel" -> reference;
                    case "getBlockState", "getFluidState" -> {
                        int h = ((BlockPos) args[0]).getY();
                        var state = (h <= bed ? Blocks.STONE : h <= top ? Blocks.WATER : Blocks.AIR).defaultBlockState();
                        yield method.getName().equals("getBlockState") ? state : state.getFluidState();
                    }
                    default -> throw new AssertionError(method);
                });
        return SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL,
                new BlockPos(0, y, 0), RandomSource.create(8));
    }
}
