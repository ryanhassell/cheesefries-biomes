package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Volcanoes.Cover;
import org.realisticworldgen.planet.Volcanoes.Ground;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class VolcanoHornTests {
    private static final BlockPos FRONT = new BlockPos(-16, 244, 15);
    private static final String CONE = "realistic_worldgen:volcano";

    @Test void coneGoatsCanStrikeTheirOwnLavaAndTuffFaces() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var source = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json"))).getBiomeSource();
        var cone = survey.biomes.get(Identifier.parse(CONE)).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var rows = cone.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(rows.stream().anyMatch(r -> r.value().type() == EntityTypes.GOAT && r.weight() == 12));

        // Exercise Worldgen's actual surface, flow interior and weathered rock choices.
        record Face(Cover cover, double age, int depth, Block rock) {}
        for (var f : List.of(new Face(Cover.AA, .1, 0, Blocks.BLACKSTONE),
                new Face(Cover.AA, .1, 1, Blocks.BASALT),
                new Face(Cover.PAHOEHOE, .3, 0, Blocks.SMOOTH_BASALT),
                new Face(Cover.ANDESITE, .3, 0, Blocks.ANDESITE),
                new Face(Cover.TUFF, -1, 0, Blocks.TUFF))) {
            var ground = new Ground(f.cover(), f.cover(), 6, 0, f.age(), 847L);
            var state = VolcanoColumn.lay(ground, f.depth(), 847L, FRONT.getX(), FRONT.getY(),
                    FRONT.getZ(), Blocks.STONE.defaultBlockState());
            assertTrue(state.is(f.rock()), f.toString());
            assertFalse(state.is(BlockTags.SNAPS_GOAT_HORN));
            for (var hit : List.of(FRONT, FRONT.above())) {
                var level = face(survey, f.rock(), hit, CONE, hit);
                assertTrue(BlockFieldHorns.hitsRock(source, level, FRONT), f.toString());
                assertFalse(BlockFieldHorns.hitsRock(new FixedBiomeSource(cone), level, FRONT));
                var other = hit.equals(FRONT) ? FRONT.above() : FRONT;
                assertFalse(BlockFieldHorns.hitsRock(source, face(survey, f.rock(), hit, CONE, other), FRONT));
            }
            for (var neighbor : List.of("realistic_worldgen:malpais", "realistic_worldgen:caldera",
                    "realistic_worldgen:crater_lake", "minecraft:basalt_deltas", "minecraft:stony_peaks"))
                assertFalse(BlockFieldHorns.hitsRock(source, face(survey, f.rock(), FRONT, neighbor, FRONT), FRONT));
        }
        for (var other : List.of(Blocks.GRANITE, Blocks.DIORITE, Blocks.POLISHED_BASALT,
                Blocks.POLISHED_ANDESITE, Blocks.TUFF_BRICKS, Blocks.POLISHED_BLACKSTONE,
                Blocks.GRAVEL, Blocks.MAGMA_BLOCK, Blocks.LAVA, Blocks.AIR))
            assertFalse(BlockFieldHorns.hitsRock(source, face(survey, other, FRONT, CONE, FRONT), FRONT));
    }

    @Test void eachHabitatRequiresItsOwnEnabledSlotEvenForSavedAndesite() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var cone = face(survey, Blocks.ANDESITE, FRONT, CONE, FRONT);
        var field = face(survey, Blocks.ANDESITE, FRONT, "realistic_worldgen:block_field", FRONT);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            var original = survey.decode(preset).getBiomeSource();
            assertTrue(BlockFieldHorns.hitsRock(original, cone, FRONT), size);
            var volcano = slots.remove("volcano");
            var without = survey.decode(preset).getBiomeSource();
            assertFalse(BlockFieldHorns.hitsRock(without, cone, FRONT), size);
            assertTrue(BlockFieldHorns.hitsRock(without, field, FRONT), size);
            slots.addProperty("volcano", "minecraft:stony_peaks");
            assertFalse(BlockFieldHorns.hitsRock(survey.decode(preset).getBiomeSource(), cone, FRONT), size);
            slots.add("volcano", volcano);
            slots.remove("block_field");
            var restored = survey.decode(preset).getBiomeSource();
            assertTrue(BlockFieldHorns.hitsRock(restored, cone, FRONT), size);
            assertFalse(BlockFieldHorns.hitsRock(restored, field, FRONT), size);
        }
    }

    private static LevelReader face(BiomeSurvey survey, Block rock, BlockPos hit, String name, BlockPos inside) {
        var target = survey.biomes.get(Identifier.parse(name)).orElseThrow();
        var outside = survey.biomes.get(Identifier.parse("minecraft:stony_peaks")).orElseThrow();
        return (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[]{LevelReader.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> (hit.equals(args[0]) ? rock : Blocks.AIR).defaultBlockState();
                    case "getBiome" -> inside.equals(args[0]) ? target : outside;
                    default -> throw new AssertionError(method);
                });
    }
}
