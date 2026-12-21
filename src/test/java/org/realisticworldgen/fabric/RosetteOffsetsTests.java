package org.realisticworldgen.fabric;

import com.mojang.serialization.JsonOps;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.border.WorldBorder;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RosetteOffsetsTests {
    @Test void rootedMatsExtendOnlyIntoFreeSupportedAir() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var data = BiomePackTests.read(BiomePackTests.ROOT.resolve(
                "data/cheesefries_biomes/tags/block/cultivated_rosettes.json"));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow();
        assertFalse(tag.replace());
        assertEquals(1, tag.entries().size());
        assertEquals("realistic_worldgen:tepui_rosette", data.getAsJsonArray("values").get(0).getAsString());

        var origin = new BlockPos(-1, 148, 15);
        var cells = new HashMap<BlockPos, BlockState>();
        var plant = rosette(true);
        var level = plot(cells, new WorldBorder());
        var source = BonemealSource.INTERACTION;
        var random = RandomSource.create(847);
        cells.put(origin, plant);
        cells.put(origin.below(), Blocks.STONE.defaultBlockState());
        for (var side : Direction.Plane.HORIZONTAL) cells.put(origin.relative(side).below(), Blocks.STONE.defaultBlockState());
        cells.put(origin.north(), Blocks.FERN.defaultBlockState());
        cells.put(origin.west(), Blocks.WATER.defaultBlockState());
        cells.put(origin.south().below(), Blocks.DIRT.defaultBlockState());
        var before = Map.copyOf(cells);
        assertFalse(RosetteOffsets.hasRoom(level, origin, plant, BonemealSource.MOB));
        RosetteOffsets.grow(level, origin, plant, BonemealSource.MOB, random);
        assertFalse(RosetteOffsets.accepts(rosette(false), source));
        assertEquals(before, cells);
        assertTrue(RosetteOffsets.hasRoom(level, origin, plant, source));
        cells.put(origin.east(), Blocks.TORCH.defaultBlockState());
        RosetteOffsets.grow(level, origin, plant, source, random);
        assertSame(Blocks.TORCH.defaultBlockState(), cells.remove(origin.east()));
        assertEquals(before, cells);
        RosetteOffsets.grow(level, origin, plant, source, random);
        assertFalse(RosetteOffsets.hasRoom(level, origin, plant, source));
        assertSame(plant, cells.remove(origin.east()));
        assertEquals(before, cells);
        cells.remove(origin.below());
        assertFalse(RosetteOffsets.hasRoom(level, origin, plant, source));
    }

    // Stand in for the plant's own support check without registering custom blocks in the shared test JVM.
    private static BlockState rosette(boolean enabled) {
        return new BlockState(Blocks.FERN, new Property<?>[0], new Comparable<?>[0]) {
            @Override public boolean is(TagKey<Block> tag) {
                return enabled && tag.location().equals(Identifier.parse("cheesefries_biomes:cultivated_rosettes"));
            }
            @Override public boolean canSurvive(LevelReader level, BlockPos pos) {
                return level.getBlockState(pos.below()).is(Blocks.STONE);
            }
        };
    }

    private static LevelAccessor plot(Map<BlockPos, BlockState> cells, WorldBorder border) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
                new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getWorldBorder" -> border;
                    case "hasChunkAt" -> true;
                    case "getBlockState" -> cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    case "setBlockAndUpdate" -> {
                        assertNull(cells.put((BlockPos) args[0], (BlockState) args[1]));
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });
    }
}
