package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** One pocket of fallen leaves at the edge of a low canopy in the stone forest. */
final class StoneForestLitter {
    private static final Identifier FOREST = Identifier.parse("realistic_worldgen:stone_forest");

    private StoneForestLitter() {}

    static void place(PlanetChunkGenerator generator, ChunkAccess chunk, long seed) {
        var cell = chunk.getPos();
        long key = ForestMushrooms.key(generator.config, seed ^ 0x570FE57L, cell.x(), cell.z());
        if (key < 0 || (key & 1) != 0 || !(generator.getBiomeSource() instanceof PlanetBiomeSource source)
                || source.named(PlanetBiomeSource.Named.STONE_FORESTS).filter(h -> h.is(FOREST)).isEmpty()) return;
        int x0 = cell.getMinBlockX(), z0 = cell.getMinBlockZ();
        var map = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        int top = Heights.top(chunk, map, x0 + 8, z0 + 8);
        if (top < chunk.getMinY() || !chunk.getBiome(x0 + 8, top, z0 + 8).is(FOREST)
                || !chunk.getAllStarts().isEmpty()) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;

        // Distinct columns, no sampling across a chunk boundary and no shared decoration RNG.
        for (int i = 0; i < 48; i++) {
            int offset = ((int) (key >>> 1) + i * 101) & 255;
            int x = x0 + (offset & 15), z = z0 + (offset >>> 4);
            int y = Heights.free(chunk, map, x, z);
            if (y <= chunk.getMinY() || y >= chunk.getMaxY()) continue;
            var p = new BlockPos(x, y, z);
            if (!floor(chunk, p)) continue;
            var at = chunk.getBlockState(p);
            if (at.is(Blocks.LEAF_LITTER)) return;
            if (!at.is(Blocks.AIR) || !besideCover(chunk, p)) continue;
            var litter = Blocks.LEAF_LITTER.defaultBlockState()
                    .setValue(BlockStateProperties.SEGMENT_AMOUNT, 1 + (int) ((key >>> 9) & 3))
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.from2DDataValue((int) (key >>> 11) & 3));
            chunk.setBlockState(p, litter, Block.UPDATE_SKIP_ON_PLACE);
            return;
        }
    }

    private static boolean floor(ChunkAccess chunk, BlockPos p) {
        var ground = chunk.getBlockState(p.below());
        return (ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.MOSS_BLOCK) || ground.is(Blocks.COARSE_DIRT))
                && chunk.getBiome(p.getX(), p.getY(), p.getZ()).is(FOREST)
                && chunk.getBiome(p.getX(), p.getY() - 1, p.getZ()).is(FOREST);
    }

    // A forager needs a level approach to the litter. Keep existing plants and the rock faces clear.
    private static boolean besideCover(ChunkAccess chunk, BlockPos p) {
        boolean leaves = false, approach = false;
        for (var side : Direction.Plane.HORIZONTAL) {
            var q = p.relative(side);
            if ((q.getX() >> 4) != chunk.getPos().x() || (q.getZ() >> 4) != chunk.getPos().z()) continue;
            var at = chunk.getBlockState(q);
            if (at.is(Blocks.AIR) && floor(chunk, q)) approach = true;
            if ((natural(at) && chunk.getBiome(q.getX(), q.getY(), q.getZ()).is(FOREST))
                    || (natural(chunk.getBlockState(q.above()))
                    && chunk.getBiome(q.getX(), q.getY() + 1, q.getZ()).is(FOREST))) leaves = true;
            if (leaves && approach) return true;
        }
        return false;
    }

    private static boolean natural(BlockState state) {
        return (state.is(Blocks.OAK_LEAVES) || state.is(Blocks.JUNGLE_LEAVES))
                && !state.getValue(BlockStateProperties.PERSISTENT) && state.getFluidState().isEmpty();
    }
}
