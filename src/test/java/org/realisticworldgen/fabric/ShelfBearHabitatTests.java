package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;
import static net.minecraft.world.entity.EntitySpawnReason.NATURAL;
import static net.minecraft.world.entity.EntityTypes.POLAR_BEAR;

class ShelfBearHabitatTests {
    private static final BlockPos FEET = new BlockPos(928, 81, -6672);

    @Test void shelfFirnSupportsCapCheckedBearsOnlyWhereEnabled() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var shelf = survey.biomes.get(Identifier.parse("realistic_worldgen:ice_shelf")).orElseThrow();
        var ocean = survey.biomes.get(Biomes.FROZEN_OCEAN).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var rows = shelf.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertEquals(1, rows.size());
        var bear = rows.getFirst();
        assertSame(POLAR_BEAR, bear.value().type());
        assertEquals(2, bear.weight());
        assertEquals(1, bear.value().count().minInclusive());
        assertEquals(2, bear.value().count().maxInclusive());

        var firn = IceShelfBlocks.state(org.realisticworldgen.planet.IceShelves.Material.FIRN);
        assertTrue(firn.is(Blocks.SNOW_BLOCK));
        var day = site(shelf, shelf, firn, 9);
        assertTrue(SpawnPlacements.isSpawnPositionOk(POLAR_BEAR, day, FEET));
        // Direct JUnit runs without injected mixins. Vanilla admits the position but demands grass.
        assertFalse(vanilla(day));
        assertTrue(vanilla(site(shelf, shelf, Blocks.GRASS_BLOCK.defaultBlockState(), 9)));
        assertTrue(vanilla(site(ocean, ocean, Blocks.ICE.defaultBlockState(), 9)));
        assertFalse(vanilla(site(ocean, ocean, firn, 15)));

        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            var source = survey.decode(preset).getBiomeSource();
            assertTrue(ShelfBearHabitat.allows(source, day, FEET, NATURAL), size);
            for (var reason : EntitySpawnReason.values()) {
                if (reason != NATURAL) assertFalse(ShelfBearHabitat.allows(source, day, FEET, reason), reason.name());
            }
            assertFalse(ShelfBearHabitat.allows(source, site(shelf, shelf, firn, 8), FEET, NATURAL));
            assertFalse(ShelfBearHabitat.allows(source, site(shelf, ocean, firn, 15), FEET, NATURAL));
            assertFalse(ShelfBearHabitat.allows(source, site(ocean, shelf, firn, 15), FEET, NATURAL));
            for (var block : List.of(Blocks.ICE, Blocks.BLUE_ICE, Blocks.PACKED_ICE, Blocks.POWDER_SNOW,
                    Blocks.SNOW, Blocks.WATER, Blocks.STONE, Blocks.GRASS_BLOCK)) {
                assertFalse(ShelfBearHabitat.allows(source, site(shelf, shelf, block.defaultBlockState(), 15),
                        FEET, NATURAL), block.toString());
            }
            slots.remove("ice_shelves");
            assertFalse(ShelfBearHabitat.allows(survey.decode(preset).getBiomeSource(), day, FEET, NATURAL));
            slots.addProperty("ice_shelves", "minecraft:frozen_ocean");
            assertFalse(ShelfBearHabitat.allows(survey.decode(preset).getBiomeSource(), day, FEET, NATURAL));
        }
    }

    private static boolean vanilla(ServerLevelAccessor level) {
        return SpawnPlacements.checkSpawnRules(POLAR_BEAR, level, NATURAL, FEET, RandomSource.create(847));
    }

    private static ServerLevelAccessor site(Holder<Biome> feet, Holder<Biome> ground, BlockState floor, int light) {
        return (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBiome" -> FEET.equals(args[0]) ? feet : ground;
                    case "getWorldBorder" -> new WorldBorder();
                    case "getBlockState" -> FEET.below().equals(args[0]) ? floor : Blocks.AIR.defaultBlockState();
                    case "getFluidState" -> Blocks.AIR.defaultBlockState().getFluidState();
                    case "getRawBrightness" -> light;
                    default -> throw new AssertionError(method);
                });
    }
}
