package org.realisticworldgen.fabric;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DeltaBankCaneTests {
    private static BiomeSurvey survey;

    @BeforeAll static void load() throws IOException {
        survey = new BiomeSurvey(BiomePackTests.ROOT);
    }

    @Test void smallRenewablePocketsOnOneQuartBanks() {
        var bank = new Bank();
        assertTrue(DeltaBankCane.enabled(bank.delta));
        assertFalse(DeltaBankCane.enabled(bank.river));
        int hits = 0;
        for (int seed = 0; seed < 1024; seed++) {
            bank.place(seed);
            if (bank.writes.isEmpty()) continue;
            hits++;
            assertEquals(5, bank.writes.size());
            var roots = bank.writes.keySet().stream().filter(p -> p.getY() == 144).toList();
            assertEquals(2, roots.size());
            assertEquals(1, roots.get(0).distManhattan(roots.get(1)));
            bank.writes.forEach((p, state) -> {
                assertEquals(-8, p.getX());
                assertTrue(state.is(Blocks.SUGAR_CANE));
                assertTrue(state.canSurvive(bank.level, p));
            });
            var first = Map.copyOf(bank.writes);
            bank.place(seed);
            assertEquals(first, bank.writes);
        }
        assertTrue(hits >= 35 && hits <= 90, "bank frequency " + hits);
    }

    @Test void refuseBuiltDryObstructedAndUnclaimedBanks() {
        var bank = new Bank();
        int seed = 0;
        while (seed < 256 && bank.writes.isEmpty()) bank.place(seed++);
        assertFalse(bank.writes.isEmpty());
        seed--;
        for (int x : List.of(-9, -8)) {
            bank.place(seed, new BoundingBox(x, 125, 16, x, 126, 31));
            assertTrue(bank.writes.isEmpty());
        }
        bank.place(seed, new BoundingBox(-16, 141, 16, -15, 148, 31));
        assertFalse(bank.writes.isEmpty());
        bank.denyTop = true;
        bank.place(seed);
        assertTrue(bank.writes.isEmpty());
        bank.denyTop = false;
        for (var block : List.of(Blocks.DIRT.defaultBlockState(), Blocks.ICE.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3))) {
            bank.water = block;
            bank.place(seed);
            assertTrue(bank.writes.isEmpty());
        }
        bank.water = Blocks.WATER.defaultBlockState();
        for (var block : List.of(Blocks.CHEST, Blocks.SHORT_GRASS, Blocks.SUGAR_CANE, Blocks.OAK_PLANKS)) {
            for (int h = 143; h <= 146; h++) {
                bank.layer = h;
                bank.cover = block.defaultBlockState();
                bank.place(seed);
                assertTrue(bank.writes.isEmpty());
            }
        }
        bank.layer = -1;
        for (int h = 143; h <= 146; h++) {
            int cut = h;
            bank.chunk.fillBiomes((x, y, z) -> y == cut ? bank.river : bank.biome(x));
            bank.place(seed);
            assertTrue(bank.writes.isEmpty());
        }
        bank.chunk.fillBiomes((x, y, z) -> bank.river);
        bank.place(seed);
        assertTrue(bank.writes.isEmpty());
        bank.chunk.fillBiomes((x, y, z) -> bank.biome(x));
        bank.place(seed);
        assertFalse(bank.writes.isEmpty());
        var structure = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        bank.chunk.addReferenceForStructure(structure, 0L);
        bank.place(seed);
        assertTrue(bank.writes.isEmpty());
    }

    private static final class Bank {
        final Holder<Biome> delta = survey.biomes.get(Identifier.parse("realistic_worldgen:inland_delta")).orElseThrow();
        final Holder<Biome> river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        final Holder<Biome> desert = survey.biomes.get(Biomes.DESERT).orElseThrow();
        final ProtoChunk chunk = new ProtoChunk(new ChunkPos(-1, 1), UpgradeData.EMPTY,
                LevelHeightAccessor.create(128, 32), PalettedContainerFactory.create(survey.biomes), null);
        final Map<BlockPos, BlockState> writes = new HashMap<>();
        BlockState water = Blocks.WATER.defaultBlockState(), cover;
        int layer = -1;
        boolean denyTop;

        Bank() {
            chunk.fillBiomes((x, y, z) -> biome(x));
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            for (int x = -16; x < 0; x++) for (int z = 16; z < 32; z++)
                chunk.setBlockState(new BlockPos(x, 143, z), x < -8 ? water : Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        }

        Holder<Biome> biome(int x) { return x < -8 ? river : x < -4 ? delta : desert; }

        BlockState at(BlockPos p) {
            assertEquals(chunk.getPos().pack(), ChunkPos.pack(p));
            if (p.getX() < -8 && p.getY() == 143) return water;
            if (p.getX() == -8 && p.getY() == layer) return cover;
            return writes.getOrDefault(p, chunk.getBlockState(p));
        }

        final WorldGenLevel level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "ensureCanWrite" -> !denyTop || ((BlockPos) args[0]).getY() < 146;
                    case "getBlockState" -> at((BlockPos) args[0]);
                    case "getFluidState" -> at((BlockPos) args[0]).getFluidState();
                    case "setBlock" -> {
                        var p = (BlockPos) args[0];
                        assertTrue(at(p).is(Blocks.AIR));
                        writes.put(p, (BlockState) args[1]);
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });

        void place(long seed, BoundingBox... boxes) {
            writes.clear();
            DeltaBankCane.place(level, chunk, seed, List.of(boxes));
        }
    }
}
