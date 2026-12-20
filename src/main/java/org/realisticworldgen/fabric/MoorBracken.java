package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

/** Fill only gaps left after neighbouring heather and vanilla patches have finished scattering. */
final class MoorBracken {
    private static final Identifier MOOR = Identifier.parse("realistic_worldgen:heather_moor");

    private MoorBracken() {}

    // Called once on generation, never on reload. Do not request a level or another chunk here.
    static void place(PlanetChunkGenerator generator, ChunkAccess chunk, long seed) {
        if (!(generator.getBiomeSource() instanceof PlanetBiomeSource source)
                || !source.moorDeltaClaimsEnabled() || !source.hasHeatherMoor()) return;
        var pos = chunk.getPos();
        int x0 = pos.getMinBlockX(), z0 = pos.getMinBlockZ();
        int top = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, x0 + 8, z0 + 8);
        if (top < chunk.getMinY() || !chunk.getBiome(x0 + 8, top, z0 + 8).is(MOOR)) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;
        if (!chunk.getAllStarts().isEmpty()) return;

        // Private stream corresponding to the original bracken draws after heather in step 5.
        var random = new WorldgenRandom(new XoroshiroRandomSource(0));
        random.setFeatureSeed(random.setDecorationSeed(seed, x0, z0), 1, 5);
        for (int i = 0; i < 44; i++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            int y = Heights.free(chunk, Heightmap.Types.OCEAN_FLOOR, x, z);
            if (y <= chunk.getMinY() + 1 || y > chunk.getMaxY()
                    || !chunk.getBiome(x, y, z).is(MOOR) || !chunk.getBiome(x, y - 1, z).is(MOOR)) continue;
            var p = new BlockPos(x, y, z);
            var turf = chunk.getBlockState(p.below());
            if (!chunk.getBlockState(p).is(Blocks.AIR) || !soil(turf) || !turf.is(BlockTags.SUPPORTS_VEGETATION)) continue;
            var dirt = chunk.getBlockState(p.below(2));
            if (!(dirt.is(Blocks.DIRT) || dirt.is(Blocks.COARSE_DIRT)) || !rising(chunk, p)) continue;
            // Write directly to the new chunk before its first send. Ferns need no level callbacks.
            chunk.setBlockState(p, Blocks.FERN.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
        }
    }

    private static boolean rising(ChunkAccess chunk, BlockPos p) {
        for (var side : Direction.Plane.HORIZONTAL) {
            var q = p.relative(side, 3);
            // At a seam infer the grade from the downhill sample inside our own chunk.
            if ((q.getX() >> 4) != chunk.getPos().x() || (q.getZ() >> 4) != chunk.getPos().z())
                q = p.relative(side.getOpposite(), 3).below(2);
            if (soil(chunk.getBlockState(q))) return true;
        }
        return false;
    }

    private static boolean soil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL);
    }
}
