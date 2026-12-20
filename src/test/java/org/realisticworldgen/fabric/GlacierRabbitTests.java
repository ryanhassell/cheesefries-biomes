package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.rabbit.Rabbit.Variant;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.season.RabbitCoatRule;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.planet.season.RabbitCoatRule.Action.*;

class GlacierRabbitTests {
    @Test void permanentFirnUsesSnowySlopeCoatsWhileSeasonalHabitatsKeepBrownRabbits() throws Exception {
        var biomes = new BiomeSurvey(BiomePackTests.ROOT).biomes;
        var glacier = biomes.get(Identifier.parse("realistic_worldgen:glacier")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var rows = glacier.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(rows.stream().anyMatch(r -> r.value().type() == EntityTypes.RABBIT && r.weight() == 10));
        assertTrue(admits(Blocks.SNOW_BLOCK, 9));
        assertFalse(admits(Blocks.SNOW_BLOCK, 8));
        assertFalse(admits(Blocks.PACKED_ICE, 15));
        assertFalse(admits(Blocks.BLUE_ICE, 15));

        var snowy = coats(biomes.get(Biomes.SNOWY_SLOPES).orElseThrow());
        assertEquals(Map.of(Variant.WHITE, 80, Variant.WHITE_SPLOTCHED, 20), snowy);
        assertEquals(snowy, coats(glacier));
        assertEquals(Map.of(Variant.GOLD, 100), coats(biomes.get(Biomes.DESERT).orElseThrow()));
        var ordinary = coats(biomes.get(Biomes.PLAINS).orElseThrow());
        assertEquals(50, ordinary.get(Variant.BROWN));
        for (var name : new String[]{"patterned_ground", "thermokarst", "heather_moor", "gale_steppe"}) {
            assertEquals(ordinary, coats(biomes.get(Identifier.parse("realistic_worldgen:" + name)).orElseThrow()), name);
        }

        // SN-16c remembers only coats that it changed. A born-white rabbit stays white in summer.
        boolean winter = RabbitCoatRule.wantsWhite(.9, -1, 0);
        boolean summer = RabbitCoatRule.wantsWhite(.4, -1, 0);
        assertEquals(TURN_WHITE, RabbitCoatRule.decide("brown", "", winter));
        assertEquals(RESTORE, RabbitCoatRule.decide("white", "brown", summer));
        for (var variant : snowy.keySet())
            assertEquals(KEEP, RabbitCoatRule.decide(variant.getSerializedName(), "", summer));
    }

    // Run all 100 rolls through the vanilla selector used at the start of a natural spawn group.
    static Map<Variant, Integer> coats(Holder<Biome> biome) throws Exception {
        var selector = Rabbit.class.getDeclaredMethod("getRandomRabbitVariant", LevelAccessor.class, BlockPos.class);
        selector.setAccessible(true);
        var rolls = new LegacyRandomSource(847L) {
            int roll;
            @Override public int nextInt(int bound) {
                assertEquals(100, bound);
                return roll++;
            }
        };
        var level = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
                new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBiome" -> biome;
                    case "getRandom" -> rolls;
                    default -> throw new AssertionError(method);
                });
        var counts = new EnumMap<Variant, Integer>(Variant.class);
        for (int i = 0; i < 100; i++)
            counts.merge((Variant) selector.invoke(null, level, BlockPos.ZERO), 1, Integer::sum);
        assertEquals(100, rolls.roll);
        return counts;
    }

    static boolean admits(Block floor, int light) {
        var level = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> BlockPos.ZERO.below().equals(args[0])
                            ? floor.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    case "getRawBrightness" -> light;
                    default -> throw new AssertionError(method);
                });
        return SpawnPlacements.checkSpawnRules(EntityTypes.RABBIT, level, EntitySpawnReason.NATURAL,
                BlockPos.ZERO, RandomSource.create(847L));
    }
}
