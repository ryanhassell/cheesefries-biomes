package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class DeltaBankGrassTests {
    private static BiomeSurvey survey;

    @BeforeAll static void load() throws IOException {
        survey = new BiomeSurvey(ROOT);
    }

    @Test void allFourPresetsEnableBanksAndStillAcceptAnOmittedDelta() throws IOException {
        var delta = survey.biomes.get(Identifier.parse("realistic_worldgen:inland_delta")).orElseThrow();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var settings = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            assertTrue(settings.get("sub_biomes").getAsBoolean());
            var slots = settings.getAsJsonObject("biome_source");
            assertTrue(slots.get("moor_delta_claims").getAsBoolean());
            var generator = survey.decode(preset);
            generator.validate();
            assertTrue(generator.getBiomeSource().possibleBiomes().contains(delta));
            slots.remove("inland_delta");
            var omitted = survey.decode(preset);
            omitted.validate();
            assertFalse(omitted.getBiomeSource().possibleBiomes().contains(delta));
        }
    }

    @Test void sparseWholeTuftsStayInsideTheBank() {
        var field = new Bank();
        var split = new Bank();
        split.chunk.fillBiomes((x, y, z) -> x < -8 ? field.delta : field.river);
        int hits = 0, plants = 0, edge = 0;
        for (int seed = 0; seed < 512; seed++) {
            field.run(seed);
            split.run(seed);
            if (!field.writes.isEmpty()) hits++;
            plants += field.writes.size() / 2;
            assertTrue(field.writes.size() <= 6);
            field.writes.forEach((p, state) -> {
                assertTrue(state.is(Blocks.TALL_GRASS));
                boolean lower = p.getY() == 144;
                assertEquals(lower ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER, state.getValue(DoublePlantBlock.HALF));
                assertTrue(field.writes.containsKey(lower ? p.above() : p.below()));
            });
            edge += split.writes.size() / 2;
            split.writes.forEach((p, state) -> {
                assertTrue(p.getX() < -8);
                assertEquals(field.writes.get(p), state);
            });
        }
        assertTrue(hits > 130 && hits < 210);
        assertTrue(plants > 250 && plants < 530);
        assertTrue(edge > 90 && edge < plants);
    }

    @Test void skipExistingCoverWaterStructuresAndInvalidUpperHalves() {
        var field = new Bank();
        int seed = 0;
        while (seed < 64 && field.writes.isEmpty()) field.run(seed++);
        assertFalse(field.writes.isEmpty());
        var first = Map.copyOf(field.writes);
        field.run(--seed);
        assertEquals(first, field.writes);
        field.run(seed, new BoundingBox(-16, 141, 16, -1, 141, 31));
        assertTrue(field.writes.isEmpty());
        field.run(seed, new BoundingBox(0, 143, 16, 15, 146, 31));
        assertEquals(first, field.writes);
        for (var obstacle : List.of(Blocks.SHORT_GRASS, Blocks.SUGAR_CANE, Blocks.WATER, Blocks.SNOW, Blocks.CHEST)) {
            for (int y : List.of(144, 145)) {
                field.layer = y;
                field.cover = obstacle;
                field.run(seed);
                assertTrue(field.writes.isEmpty());
            }
        }
        field.layer = 143;
        for (var soil : List.of(Blocks.SAND, Blocks.STONE, Blocks.WATER, Blocks.FARMLAND)) {
            field.cover = soil;
            field.run(seed);
            assertTrue(field.writes.isEmpty());
        }
        field.cover = Blocks.DIRT;
        field.run(seed);
        assertEquals(first, field.writes);
        field.denyUpper = true;
        field.run(seed);
        assertTrue(field.writes.isEmpty());
        field.denyUpper = false;
        for (int boundary : List.of(143, 144, 145)) {
            field.chunk.fillBiomes((x, y, z) -> y == boundary ? field.river : field.delta);
            field.run(seed);
            assertTrue(field.writes.isEmpty());
        }
    }

    // A real 26.4.1 block-resolution biome palette and surface heightmap. Model earlier
    // passes' writes separately so a stale heightmap cannot hide an occupied cell.
    private static final class Bank {
        final Holder<Biome> delta =
                survey.biomes.get(Identifier.parse("realistic_worldgen:inland_delta")).orElseThrow();
        final Holder<Biome> river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        final ProtoChunk chunk = new ProtoChunk(new ChunkPos(-1, 1), UpgradeData.EMPTY,
                LevelHeightAccessor.create(128, 32), PalettedContainerFactory.create(survey.biomes), null);
        final Map<BlockPos, BlockState> writes = new HashMap<>();
        int layer = -1;
        Block cover;
        boolean denyUpper;

        Bank() {
            chunk.fillBiomes((x, y, z) -> delta);
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = -16; x < 0; x++) for (int z = 16; z < 32; z++)
                chunk.setBlockState(new BlockPos(x, 143, z), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        }

        private BlockState at(BlockPos p) {
            assertEquals(chunk.getPos().pack(), ChunkPos.pack(p));
            return p.getY() == layer ? cover.defaultBlockState() : writes.getOrDefault(p, chunk.getBlockState(p));
        }

        final WorldGenLevel level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "ensureCanWrite" -> !denyUpper || ((BlockPos) args[0]).getY() < 145;
                    case "getBlockState" -> at((BlockPos) args[0]);
                    case "setBlock" -> {
                        var p = (BlockPos) args[0];
                        assertTrue(at(p).isAir());
                        writes.put(p, (BlockState) args[1]);
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });

        void run(long seed, BoundingBox... boxes) {
            writes.clear();
            DeltaBankGrass.place(level, chunk, seed, List.of(boxes));
        }
    }
}
