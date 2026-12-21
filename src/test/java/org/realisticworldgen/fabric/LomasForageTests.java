package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class LomasForageTests {
    private static BiomeSurvey survey;
    private static PlanetChunkGenerator generator;

    @BeforeAll static void load() throws IOException {
        survey = new BiomeSurvey(ROOT);
        generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
    }

    @Test void theRabbitFlowerNeedsAnOpenGapInTheHerbs() {
        var biome = survey.biomes.get(Identifier.parse("realistic_worldgen:lomas")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var rows = biome.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(rows.stream().anyMatch(r -> r.value().type() == EntityTypes.RABBIT && r.weight() == 10));
        assertTrue(BuiltInRegistries.ITEM.wrapAsHolder(Items.DANDELION).is(ItemTags.RABBIT_FOOD));
        long seed = 751L; // western chunk, local (15, 7)
        var p = new BlockPos(-1, 144, 7);
        assertNull(new Plot(-1).run(generator, seed));
        for (var plant : List.of(Blocks.SHORT_GRASS, Blocks.FERN, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET)) {
            var bed = new Plot(-1);
            bed.setBlockState(p.west(), plant.defaultBlockState(), 0);
            assertEquals(p, bed.run(generator, seed));
            assertTrue(bed.getBlockState(p.west()).is(plant));
            assertNull(bed.run(generator, seed));
        }
        for (var obstacle : List.of(Blocks.FERN, Blocks.CACTUS, Blocks.CHEST, Blocks.WATER, Blocks.COBBLESTONE)) {
            var bed = new Plot(-1);
            bed.setBlockState(p.west(), Blocks.SHORT_GRASS.defaultBlockState(), 0);
            bed.setBlockState(p, obstacle.defaultBlockState(), 0);
            assertNull(bed.run(generator, seed));
            assertTrue(bed.getBlockState(p).is(obstacle));
        }
        for (var grit : List.of(Blocks.GRAVEL, Blocks.SAND, Blocks.STONE, Blocks.COARSE_DIRT)) {
            for (var floor : List.of(p.below(), p.below(2))) {
                var bed = new Plot(-1);
                bed.setBlockState(p.west(), Blocks.SHORT_GRASS.defaultBlockState(), 0);
                bed.setBlockState(floor, grit.defaultBlockState(), 0);
                assertNull(bed.run(generator, seed));
            }
        }
    }

    @Test void respectsBiomeAndChunkEdgesStructuresAndPresetOptOuts() throws IOException {
        var p = new BlockPos(0, 144, 7);
        var plot = new Plot(0);
        long seed = 4L; // eastern chunk, local (0, 7)
        plot.setBlockState(p.east(), Blocks.FERN.defaultBlockState(), 0);
        var lomas = survey.biomes.get(Identifier.parse("realistic_worldgen:lomas")).orElseThrow();
        var desert = survey.biomes.get(Identifier.parse("realistic_worldgen:hyperarid_desert")).orElseThrow();
        for (var other : List.of(p, p.below(), p.east())) {
            plot.fillBiomes((x, y, z) -> other.equals(new BlockPos(x, y, z)) ? desert : lomas);
            assertNull(plot.run(generator, seed));
        }
        plot.fillBiomes((x, y, z) -> lomas);
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertEquals(p, plot.run(survey.decode(preset), seed));
            plot.setBlockState(p, Blocks.AIR.defaultBlockState(), 0);
            slots.remove("lomas");
            assertNull(plot.run(survey.decode(preset), seed));
            slots.addProperty("lomas", "minecraft:desert");
            assertNull(plot.run(survey.decode(preset), seed));
        }
        var mineshaft = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        plot.addReferenceForStructure(mineshaft, 0L);
        assertNull(plot.run(generator, seed));
    }

    private static final class Plot extends ProtoChunk {
        boolean watching;
        BlockPos placed;

        Plot(int cx) {
            super(new ChunkPos(cx, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            var lomas = survey.biomes.get(Identifier.parse("realistic_worldgen:lomas")).orElseThrow();
            fillBiomes((x, y, z) -> lomas);
            setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = cx * 16; x < cx * 16 + 16; x++) for (int z = 0; z < 16; z++) {
                setBlockState(new BlockPos(x, 142, z), Blocks.DIRT.defaultBlockState(), 0);
                setBlockState(new BlockPos(x, 143, z), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
            }
            Heights.top(this, Heightmap.Types.WORLD_SURFACE, cx * 16, 0);
        }

        BlockPos run(PlanetChunkGenerator g, long seed) {
            watching = true;
            placed = null;
            LomasForage.place(g, this, seed);
            watching = false;
            return placed;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            if (watching) assertEquals(getPos().pack(), ChunkPos.pack(p));
            return super.getBlockState(p);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            if (watching) {
                assertNull(placed);
                assertTrue(state.is(Blocks.DANDELION));
                assertTrue(getBlockState(p).is(Blocks.AIR));
                placed = p.immutable();
            }
            return super.setBlockState(p, state, flags);
        }
    }
}
