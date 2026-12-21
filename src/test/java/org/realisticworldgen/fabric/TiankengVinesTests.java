package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class TiankengVinesTests {
    private static final Identifier PIT = Identifier.parse("realistic_worldgen:tiankeng");
    private static final BlockPos TIP = new BlockPos(-1, 95, 7);
    private static BiomeSurvey survey;
    private static PlanetChunkGenerator generator;
    private static long seed;

    @BeforeAll static void load() throws IOException {
        survey = new BiomeSurvey(ROOT);
        generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json")));
        var pit = new Pit();
        for (seed = 0; seed < 32; seed++) if (pit.run(generator, seed) != null) return;
        fail("No berry beneath a low ledge");
    }

    @Test void harvestableAboveAnOpenPath() {
        for (int distance = 2; distance <= 6; distance++) {
            var pit = new Pit();
            pit.setBlockState(TIP.below(3), Blocks.AIR.defaultBlockState(), 0);
            pit.setBlockState(TIP.below(distance), Blocks.PODZOL.defaultBlockState(), 0);
            var vine = pit.run(generator, seed);
            if (distance == 2 || distance == 6) {
                assertNull(vine);
                continue;
            }
            assertTrue(vine.is(Blocks.CAVE_VINES));
            assertTrue(CaveVines.hasGlowBerries(vine));
            assertEquals(GrowingPlantHeadBlock.MAX_AGE, vine.getValue(GrowingPlantHeadBlock.AGE));
            assertTrue(pit.getBlockState(TIP.below()).isAir());
            assertTrue(pit.getBlockState(TIP.below(2)).isAir());
            assertNull(pit.run(generator, seed));
            pit.setBlockState(TIP, Blocks.CAVE_AIR.defaultBlockState(), 0);
            assertEquals(vine, pit.run(generator, seed));
        }
    }

    @Test void staysInChunkAndChoosesOnlyOneShelf() {
        var pit = new Pit();
        pit.setBlockState(TIP.west(), Blocks.AIR.defaultBlockState(), 0);
        pit.setBlockState(TIP, Blocks.PALE_HANGING_MOSS.defaultBlockState(), 0);
        assertNull(pit.run(generator, seed));

        // Two possible shelves around one anchor. Check the cap, gate and repeatability.
        var other = TIP.west(2);
        pit.setBlockState(TIP, Blocks.AIR.defaultBlockState(), 0);
        pit.setBlockState(TIP.west(), Blocks.PALE_HANGING_MOSS.defaultBlockState(), 0);
        pit.setBlockState(other.above(), Blocks.CALCITE.defaultBlockState(), 0);
        pit.setBlockState(other.below(3), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        int first = 0, second = 0;
        for (int i = 0; i < 128; i++) {
            if (pit.run(generator, i) == null) continue;
            var pick = pit.getBlockState(TIP).is(Blocks.CAVE_VINES) ? TIP : other;
            if (pick.equals(TIP)) first++;
            else second++;
            assertNull(pit.run(generator, i));
            pit.setBlockState(pick, Blocks.AIR.defaultBlockState(), 0);
        }
        assertTrue(first > 0 && second > 0 && first + second < 128);
    }

    @Test void respectsOtherGrowthRockAndStructureBoundaries() {
        for (var block : List.of(Blocks.WATER, Blocks.CHEST, Blocks.VINE, Blocks.GLOW_LICHEN,
                Blocks.SPORE_BLOSSOM, Blocks.CAVE_VINES, Blocks.PALE_HANGING_MOSS)) {
            for (var pos : List.of(TIP, TIP.below())) {
                var pit = new Pit();
                pit.setBlockState(pos, block.defaultBlockState(), 0);
                assertNull(pit.run(generator, seed));
                assertTrue(pit.getBlockState(pos).is(block));
            }
        }
        for (var pos : List.of(TIP.above(), TIP.below(3), TIP.west())) {
            var pit = new Pit();
            pit.setBlockState(pos, Blocks.OAK_PLANKS.defaultBlockState(), 0);
            assertNull(pit.run(generator, seed));
        }
        var local = survey.biomes.get(PIT).orElseThrow();
        var other = survey.biomes.get(Identifier.parse("realistic_worldgen:tower_karst")).orElseThrow();
        for (var pos : List.of(TIP, TIP.above(), TIP.below(), TIP.below(3), TIP.west())) {
            var pit = new Pit();
            pit.fillBiomes((x, y, z) -> pos.equals(new BlockPos(x, y, z)) ? other : local);
            assertNull(pit.run(generator, seed));
        }
        var pit = new Pit();
        var mine = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        pit.addReferenceForStructure(mine, 0L);
        assertNull(pit.run(generator, seed));
    }

    @Test void pitOptOutOnEverySize() throws IOException {
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertNotNull(new Pit().run(survey.decode(preset), seed));
            slots.remove("tiankeng");
            assertNull(new Pit().run(survey.decode(preset), seed));
            slots.addProperty("tiankeng", "minecraft:lush_caves");
            assertNull(new Pit().run(survey.decode(preset), seed));
        }
    }

    private static final class Pit extends ProtoChunk {
        boolean watching;
        BlockState placed;

        Pit() {
            super(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(64, 48),
                    PalettedContainerFactory.create(survey.biomes), null);
            var local = survey.biomes.get(PIT).orElseThrow();
            fillBiomes((x, y, z) -> local);
            setPersistedStatus(ChunkStatus.BIOMES);
            setBlockState(TIP.above(), Blocks.CALCITE.defaultBlockState(), 0);
            setBlockState(TIP.west().above(), Blocks.CALCITE.defaultBlockState(), 0);
            setBlockState(TIP.west(), Blocks.PALE_HANGING_MOSS.defaultBlockState(), 0);
            setBlockState(TIP.below(3), Blocks.MOSS_BLOCK.defaultBlockState(), 0);
        }

        BlockState run(PlanetChunkGenerator g, long worldSeed) {
            placed = null;
            watching = true;
            // The vanilla counterpart of Worldgen's HangingMossBlock works without Fabric registry startup.
            TiankengVines.place(g, this, worldSeed, Blocks.PALE_HANGING_MOSS);
            watching = false;
            return placed;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            if (watching) assertEquals(getPos().pack(), ChunkPos.pack(p));
            return super.getBlockState(p);
        }

        @Override public BlockState setBlockState(BlockPos p, BlockState state, int flags) {
            if (watching) {
                assertTrue(p.equals(TIP) || p.equals(TIP.west(2)));
                assertNull(placed);
                assertTrue(getBlockState(p).isAir());
                placed = state;
            }
            return super.setBlockState(p, state, flags);
        }
    }
}
