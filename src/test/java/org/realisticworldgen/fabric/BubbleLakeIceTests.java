package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class BubbleLakeIceTests {
    @Test void actualPlaybackAllowsTheLongestVanillaClipToFinish() {
        assertTrue(BubbleLakeIce.VOLUME * 4 <= .4F);
        assertTrue(BubbleLakeIce.GAP_TICKS >= Math.ceil(30.408 / BubbleLakeIce.MIN_PITCH * 20));
        assertTrue(BubbleLakeIce.rested(100, 20000));
        assertTrue(BubbleLakeIce.rested(0, Long.MIN_VALUE));
        assertFalse(BubbleLakeIce.rested(699, 0));
        assertTrue(BubbleLakeIce.rested(700, 0));
        int played = 0, deferred = 0;
        long previous = Long.MIN_VALUE;
        for (long time = 0; time < 2400000; time += 20) {
            if (!BubbleLakeIce.due(time, (int) (time % 24000))) continue;
            if (!BubbleLakeIce.rested(time, previous)) {
                deferred++;
                continue;
            }
            if (played > 0) assertTrue(time - previous >= 700);
            previous = time;
            played++;
        }
        assertTrue(played > 100 && deferred > 0);
    }

    @Test void dawnAndDuskPeakWithoutStacking() {
        int dawn = 0, noon = 0;
        long previous = -1000;
        for (long time = 0; time < 240000; time++) {
            boolean ping = BubbleLakeIce.due(time, 0);
            assertEquals(ping, BubbleLakeIce.due(time, 12000));
            assertEquals(BubbleLakeIce.due(time, 6000), BubbleLakeIce.due(time, 18000));
            if (BubbleLakeIce.due(time, 6000)) noon++;
            if (ping) {
                assertTrue(time - previous >= 340);
                previous = time;
                dawn++;
            }
        }
        assertTrue(dawn > 340 && dawn < 390);
        assertTrue(noon > 5 && noon < 50);
    }

    @Test void onlyTheNamedLakeInEnabledPresets() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        assertEquals(Identifier.parse("minecraft:block.ice.ambient"),
                BuiltInRegistries.SOUND_EVENT.getKey(SoundEvents.ICE_BLOCK_AMBIENT));
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertTrue(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).bubbleLakeClaimsEnabled());
            slots.addProperty("bubble_lake_claims", false);
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).bubbleLakeClaimsEnabled());
            slots.remove("bubble_lake_claims");
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).bubbleLakeClaimsEnabled());
            slots.addProperty("bubble_lake_claims", true);
            slots.remove("bubble_lakes");
            assertFalse(((PlanetBiomeSource) survey.decode(preset).getBiomeSource()).bubbleLakeClaimsEnabled());
        }
    }

    @Test void floatingSheetAtSignedCornerNeedsLoadedNeighboursAndSourceWater() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var lake = survey.biomes.get(BubbleLakeIce.LAKE).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        // Vanilla-only bootstrap has no Worldgen registration. Packed ice is an untagged stand-in.
        var sheet = BuiltInRegistries.BLOCK.getOptional(Identifier.parse("realistic_worldgen:seasonal_ice"))
                .orElse(Blocks.PACKED_ICE);
        var seam = new BlockPos(0, 96, 0);
        var order = List.of(new ChunkPos(-1, -1), new ChunkPos(0, -1), new ChunkPos(-1, 0), new ChunkPos(0, 0));
        for (var sequence : List.of(order, order.reversed())) {
            var floor = new Sheet(survey, lake, sheet);
            for (var pos : sequence) floor.add(pos);
            for (int x : List.of(-1, 0)) for (int z : List.of(-1, 0))
                assertTrue(floor.test(seam.offset(x, 0, z)));
            var west = floor.chunks.remove(ChunkPos.pack(seam.west()));
            assertFalse(floor.test(seam));
            floor.chunks.put(west.getPos().pack(), west);
            floor.set(seam.west(), Blocks.WATER.defaultBlockState());
            assertFalse(floor.test(seam));
            floor.set(seam.west(), sheet.defaultBlockState());
            for (var other : List.of(Blocks.WATER, Blocks.ICE, Blocks.BLUE_ICE, Blocks.FROSTED_ICE)) {
                floor.set(seam, other.defaultBlockState());
                assertFalse(floor.test(seam));
            }
            floor.set(seam, sheet.defaultBlockState());
            floor.set(seam.above(), Blocks.SNOW.defaultBlockState());
            assertFalse(floor.test(seam));
            floor.set(seam.above(), Blocks.AIR.defaultBlockState());
            floor.set(seam.below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
            assertFalse(floor.test(seam));
            floor.set(seam.below(), Blocks.WATER.defaultBlockState());
            floor.set(seam.below(2), Blocks.STONE.defaultBlockState());
            assertFalse(floor.test(seam));
            floor.set(seam.below(2), Blocks.WATER.defaultBlockState());
            assertTrue(floor.test(seam));
            var center = floor.chunks.get(ChunkPos.pack(seam));
            for (int y : List.of(96, 97)) {
                center.fillBiomes((x, by, z) -> by == y ? river : lake);
                assertFalse(floor.test(seam));
            }
        }
    }

    private record Sheet(BiomeSurvey survey, Holder<Biome> biome, Block ice, Map<Long, ProtoChunk> chunks) {
        Sheet(BiomeSurvey survey, Holder<Biome> biome, Block ice) {
            this(survey, biome, ice, new HashMap<>());
        }

        void add(ChunkPos pos) {
            var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, LevelHeightAccessor.create(80, 32),
                    PalettedContainerFactory.create(survey.biomes), null);
            chunk.fillBiomes((x, y, z) -> biome);
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            chunks.put(pos.pack(), chunk);
            for (int x = -2; x <= 1; x++) for (int z = -2; z <= 1; z++) {
                var p = new BlockPos(x, 96, z);
                if (ChunkPos.pack(p) != pos.pack()) continue;
                set(p, ice.defaultBlockState());
                set(p.below(), Blocks.WATER.defaultBlockState());
                set(p.below(2), Blocks.WATER.defaultBlockState());
            }
        }

        void set(BlockPos p, BlockState state) {
            chunks.get(ChunkPos.pack(p)).setBlockState(p, state, 0);
        }

        boolean test(BlockPos p) {
            return BubbleLakeIce.supported((x, z) -> chunks.get(ChunkPos.pack(x, z)), p, ice);
        }
    }
}
