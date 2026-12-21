package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.planet.SubBiomes;

/** A little moss in the damp hollows between established heather. */
public final class MoorHollowMoss {
    private static final Identifier MOOR = Identifier.parse("realistic_worldgen:heather_moor");

    private MoorHollowMoss() {}

    public static void place(WorldGenLevel level, ChunkAccess chunk, long seed, List<BoundingBox> boxes) {
        var pos = chunk.getPos();
        // One surface biome check outside the moor. Keep the entire hollow in this chunk.
        int cx = pos.getMinBlockX() + 8, cz = pos.getMinBlockZ() + 8;
        int top = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, cx, cz);
        if (top < chunk.getMinY() || !chunk.getBiome(cx, top, cz).is(MOOR)) return;
        for (int i = 0; i < 8; i++) {
            int x = pos.getMinBlockX() + 3 + (int) (10 * SubBiomes.roll(seed, cx, cz, 0x4D05A0L + 2 * i));
            int z = pos.getMinBlockZ() + 3 + (int) (10 * SubBiomes.roll(seed, cx, cz, 0x4D05A1L + 2 * i));
            int y = Heights.free(chunk, Heightmap.Types.OCEAN_FLOOR, x, z);
            if (y <= chunk.getMinY() || y >= chunk.getMaxY()) continue;
            var p = new BlockPos(x, y, z);
            if (!hollow(level, chunk, p.below()) || !lay(level, chunk, boxes, p)) continue;
            for (var side : Direction.Plane.HORIZONTAL) {
                var beside = p.relative(side);
                if (SubBiomes.roll(seed, beside.getX(), beside.getZ(), 0x4D05C0L) < .55)
                    lay(level, chunk, boxes, beside);
            }
            return;
        }
    }

    // Include the sheltered toe of a slope as well as a trough. Two sides
    // must rise and none can drain downhill within three blocks.
    private static boolean hollow(WorldGenLevel level, ChunkAccess chunk, BlockPos floor) {
        int higher = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var sample = floor.relative(side, 3);
            int y = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, sample.getX(), sample.getZ());
            int rise = y - floor.getY();
            if (rise < 0 || rise > 2 || !soil(level, sample.atY(y))) return false;
            if (rise > 0) higher++;
        }
        if (higher < 2) return false;
        // The outer samples can be on the far bank of a narrow cut. Only a
        // level path to a drop drains the hollow. A raised lip stops that path.
        for (var side : Direction.Plane.HORIZONTAL) {
            for (int step = 1; step < 3; step++) {
                int x = floor.getX() + step * side.getStepX();
                int z = floor.getZ() + step * side.getStepZ();
                int y = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, x, z);
                if (y < floor.getY()) return false;
                if (y > floor.getY()) break;
            }
        }
        return true;
    }

    private static boolean soil(WorldGenLevel level, BlockPos p) {
        var state = level.getBlockState(p);
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)
                || state.is(Blocks.PODZOL) || state.is(Blocks.COARSE_DIRT);
    }

    private static boolean lay(WorldGenLevel level, ChunkAccess chunk, List<BoundingBox> boxes, BlockPos p) {
        int x = p.getX(), y = p.getY(), z = p.getZ();
        if (!chunk.getBiome(x, y, z).is(MOOR) || !chunk.getBiome(x, y - 1, z).is(MOOR)
                || Heights.free(chunk, Heightmap.Types.WORLD_SURFACE, x, z) != y) return false;
        for (var box : boxes) if (box.intersects(x, z, x, z)) return false;
        if (!level.ensureCanWrite(p) || !level.getBlockState(p).is(Blocks.AIR)
                || !level.getBlockState(p.above()).isAir() || !soil(level, p.below())) return false;
        var moss = Blocks.MOSS_CARPET.defaultBlockState();
        return moss.canSurvive(level, p) && level.setBlock(p, moss, Block.UPDATE_CLIENTS);
    }
}
