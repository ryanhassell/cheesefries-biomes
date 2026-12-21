package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.state.BlockState;

/** R381. Extend a mat by one rooted rosette. Harvest still takes shears. */
public final class RosetteOffsets {
    private static final TagKey<Block> CULTIVATED = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:cultivated_rosettes"));

    private RosetteOffsets() {}

    public static boolean accepts(BlockState state, BonemealSource source) {
        return source == BonemealSource.INTERACTION && state.is(CULTIVATED);
    }

    public static boolean hasRoom(LevelReader level, BlockPos pos, BlockState state, BonemealSource source) {
        return target(level, pos, state, source, null) != null;
    }

    public static void grow(LevelAccessor level, BlockPos pos, BlockState state, BonemealSource source,
                            RandomSource random) {
        var next = target(level, pos, state, source, random);
        if (next != null) level.setBlockAndUpdate(next, state);
    }

    private static BlockPos target(LevelReader level, BlockPos pos, BlockState state, BonemealSource source,
                                   RandomSource random) {
        if (!accepts(state, source) || level.getBlockState(pos) != state || !state.canSurvive(level, pos)) return null;
        BlockPos chosen = null;
        int count = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var next = pos.relative(side);
            if (!level.getWorldBorder().isWithinBounds(next) || !level.hasChunkAt(next)
                    || !level.getBlockState(next).is(Blocks.AIR) || !state.canSurvive(level, next)) continue;
            // Validation stops at the first opening. At use time choose uniformly among the openings still there.
            if (random == null) return next;
            if (random.nextInt(++count) == 0) chosen = next;
        }
        return chosen;
    }
}
