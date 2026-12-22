package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Lithology;
import org.realisticworldgen.planet.RockFamily;
import org.realisticworldgen.planet.SubBiomes;

/** SB-HM2. A short streak of weathered granite washed into an open rill between heather. */
final class MoorGrus {
    private static final Identifier MOOR = Identifier.parse("realistic_worldgen:heather_moor");

    private MoorGrus() {}

    static void place(PlanetChunkGenerator generator, ChunkAccess chunk, long seed) {
        if (!(generator.getBiomeSource() instanceof PlanetBiomeSource source)) return;
        var pair = find(source, chunk, seed);
        if (pair == null) return;
        var rock = generator.model().lithology;
        pair.lay(chunk, rock.unit(pair.head.getX(), pair.head.getZ(), pair.head.getY()),
                rock.unit(pair.foot.getX(), pair.foot.getZ(), pair.foot.getY()),
                RockContent.gravel(RockFamily.GRANITE).defaultBlockState());
    }

    record Rill(BlockPos head, BlockPos foot) {
        void lay(ChunkAccess chunk, Lithology.Unit first, Lithology.Unit second, BlockState gravel) {
            if (first != Lithology.Unit.GRANITE || second != Lithology.Unit.GRANITE) return;
            chunk.setBlockState(head, gravel, Block.UPDATE_SKIP_ON_PLACE);
            chunk.setBlockState(foot, gravel, Block.UPDATE_SKIP_ON_PLACE);
        }
    }

    static Rill find(PlanetBiomeSource source, ChunkAccess chunk, long seed) {
        var cell = chunk.getPos();
        if (!source.moorDeltaClaimsEnabled() || SubBiomes.roll(seed, cell.x(), cell.z(), 0x47525553L) >= .25
                || source.named(PlanetBiomeSource.Named.HEATHER_MOOR).filter(h -> h.is(MOOR)).isEmpty()) return null;
        int cx = cell.getMinBlockX() + 8, cz = cell.getMinBlockZ() + 8;
        int top = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, cx, cz);
        if (top < chunk.getMinY() || !chunk.getBiome(cx, top, cz).is(MOOR) || chunk.isUpgrading()
                || !chunk.getAllStarts().isEmpty() || !chunk.getBlockEntitiesPos().isEmpty()) return null;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return null;

        // Both banks rise, with one step down into the rill and another down out of it.
        // Even the far sample stays in this chunk. No digging through cover or changing heights.
        for (int i = 0; i < 12; i++) {
            int x = cx - 5 + (int) (10 * SubBiomes.roll(seed, cx, cz, 0x47525600L + 2 * i));
            int z = cz - 5 + (int) (10 * SubBiomes.roll(seed, cx, cz, 0x47525601L + 2 * i));
            int y = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, x, z);
            if (y <= chunk.getMinY() + 1 || y >= chunk.getMaxY() - 1) continue;
            var head = new BlockPos(x, y, z);
            if (!bare(chunk, head)) continue;
            for (var down : Direction.Plane.HORIZONTAL) {
                if (!turf(chunk, head.relative(down, 3).below())
                        || !turf(chunk, head.relative(down.getOpposite(), 2).above())
                        || !turf(chunk, head.relative(down.getClockWise(), 2).above())
                        || !turf(chunk, head.relative(down.getCounterClockWise(), 2).above())) continue;
                var foot = head.relative(down);
                if (bare(chunk, foot)) return new Rill(head, foot);
            }
        }
        return null;
    }

    private static boolean turf(ChunkAccess chunk, BlockPos p) {
        int x = p.getX(), z = p.getZ();
        if (Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, x, z) != p.getY()
                || !chunk.getBiome(x, p.getY(), z).is(MOOR)) return false;
        var state = chunk.getBlockState(p);
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.COARSE_DIRT);
    }

    private static boolean bare(ChunkAccess chunk, BlockPos p) {
        if (!turf(chunk, p) || !chunk.getBlockState(p.above()).is(Blocks.AIR)
                || !chunk.getBiome(p.getX(), p.getY() + 1, p.getZ()).is(MOOR)) return false;
        var support = chunk.getBlockState(p.below());
        return support.is(Blocks.DIRT) || support.is(Blocks.COARSE_DIRT) || support.is(Blocks.GRANITE);
    }
}
