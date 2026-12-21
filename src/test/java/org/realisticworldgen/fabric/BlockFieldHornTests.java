package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class BlockFieldHornTests {
    private static final BlockPos FRONT = new BlockPos(-1, 244, 16);

    @Test void rawBoulderFacesCountAtEitherContactHeightOnlyInTheField() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var source = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json"))).getBiomeSource();
        for (var rock : List.of(Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE)) {
            assertFalse(rock.defaultBlockState().is(BlockTags.SNAPS_GOAT_HORN));
            for (var hit : List.of(FRONT, FRONT.above())) {
                assertTrue(BlockFieldHorns.hitsRock(source, face(survey, rock, hit, hit), FRONT));
                var other = hit.equals(FRONT) ? FRONT.above() : FRONT;
                assertFalse(BlockFieldHorns.hitsRock(source, face(survey, rock, hit, other), FRONT));
            }
            assertFalse(BlockFieldHorns.hitsRock(source, face(survey, rock, FRONT.below(), FRONT.below()), FRONT));
        }
        for (var block : List.of(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.POLISHED_ANDESITE,
                Blocks.POLISHED_GRANITE, Blocks.POLISHED_DIORITE, Blocks.STONE_BRICKS, Blocks.AIR))
            assertFalse(BlockFieldHorns.hitsRock(source, face(survey, block, FRONT, FRONT), FRONT));
    }

    @Test void missingOrRemappedSlotDisablesEvenAnOldSavedField() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var level = face(survey, Blocks.GRANITE, FRONT, FRONT);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertTrue(BlockFieldHorns.hitsRock(survey.decode(preset).getBiomeSource(), level, FRONT), size);
            slots.remove("block_field");
            assertFalse(BlockFieldHorns.hitsRock(survey.decode(preset).getBiomeSource(), level, FRONT), size);
            slots.addProperty("block_field", "minecraft:stony_peaks");
            assertFalse(BlockFieldHorns.hitsRock(survey.decode(preset).getBiomeSource(), level, FRONT), size);
        }
    }

    // Give just one cell the field biome to catch checks at the goat or at the wrong height.
    private static LevelReader face(BiomeSurvey survey, Block rock, BlockPos block, BlockPos field) {
        var inside = survey.biomes.get(Identifier.parse("realistic_worldgen:block_field")).orElseThrow();
        var outside = survey.biomes.get(Biomes.STONY_PEAKS).orElseThrow();
        return (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[]{LevelReader.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> (block.equals(args[0]) ? rock : Blocks.AIR).defaultBlockState();
                    case "getBiome" -> field.equals(args[0]) ? inside : outside;
                    default -> throw new AssertionError(method);
                });
    }
}
