package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.planet.CrystalCaves;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.RockFamily;

/** A small sealed pocket just inside the limestone skin of an existing crystal chamber. */
public final class CrystalPockets {
    private CrystalPockets() {}

    public static void place(PlanetModel model, ChunkAccess chunk) {
        var pos = chunk.getPos();
        var caves = CrystalCaves.of(model);
        if (!caves.touches(pos.getMinBlockX(), pos.getMinBlockZ())) return;
        for (var c : caves.in(pos.getMinBlockX(), pos.getMinBlockZ())) {
            // Exactly one owner and one roll per chamber. Never seek another chunk on failure.
            if (!owner(c.x, c.z, chunk) || !selected(c.seed)) continue;
            if (!chunk.getAllStarts().isEmpty()
                    || chunk.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty())) return;
            var pocket = find(chunk, c::code, (int)Math.floor(c.floor), c.seed, RockContent.rock(RockFamily.LIMESTONE));
            if (pocket != null) {
                pocket.place(chunk, WorldgenContent.TRAVERTINE, WorldgenContent.SELENITE_CLUSTER);
                return;
            }
        }
    }

    static boolean owner(double x, double z, ChunkAccess chunk) {
        return ((int)Math.floor(x) >> 4) == chunk.getPos().x() && ((int)Math.floor(z) >> 4) == chunk.getPos().z();
    }

    static boolean selected(long seed) {
        return Noise.unit(seed ^ 0x67656f6465L) < .25; // geode
    }

    interface Mask {
        CrystalCaves.Block code(int x, int y, int z);
    }

    record Pocket(BlockPos cap, Direction out, Direction side, Direction tip, BlockPos tail, long hash) {
        void place(ChunkAccess chunk, Block band, Block common) {
            var rind = Blocks.CALCITE.defaultBlockState();
            var heart = cap.relative(out.getOpposite());
            var crystal = (Noise.unit(hash) < .125 ? Blocks.AMETHYST_CLUSTER : common)
                    .defaultBlockState().setValue(BlockStateProperties.FACING, out);
            // Leave the back as the native attachment. A bent seam on the face, a pale lip inside.
            chunk.setBlockState(cap, band.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
            chunk.setBlockState(cap.relative(side), rind, Block.UPDATE_SKIP_ON_PLACE);
            chunk.setBlockState(cap.relative(tip), rind, Block.UPDATE_SKIP_ON_PLACE);
            chunk.setBlockState(tail,
                    (hash & 2) == 0 ? rind : band.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
            chunk.setBlockState(heart.below(), rind, Block.UPDATE_SKIP_ON_PLACE);
            chunk.setBlockState(heart, crystal, Block.UPDATE_SKIP_ON_PLACE);
        }
    }

    static Pocket find(ChunkAccess chunk, Mask mask, int floor, long seed, Block host) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        Pocket best = null;
        for (int x = x0 + 1; x < x0 + 15; x++) for (int z = z0 + 1; z < z0 + 15; z++)
            for (int y = floor - 2; y <= floor + 6; y++) {
                if (mask.code(x, y, z) != CrystalCaves.Block.AIR
                        || mask.code(x, y - 1, z) != CrystalCaves.Block.AIR
                        || mask.code(x, y - 2, z) != CrystalCaves.Block.SHELL) continue;
                var eye = new BlockPos(x, y, z);
                if (!chunk.getBlockState(eye).isAir() || !chunk.getBlockState(eye.below()).isAir()
                        || !chunk.getBlockState(eye.below(2)).is(host)) continue;
                for (var into : Direction.Plane.HORIZONTAL) {
                    var cap = eye.relative(into);
                    long hash = Noise.mix(seed ^ cap.asLong());
                    if (best != null && hash >= best.hash) continue;
                    var heart = cap.relative(into);
                    var back = heart.relative(into);
                    if ((back.getX() >> 4) != chunk.getPos().x() || (back.getZ() >> 4) != chunk.getPos().z()
                            || !nativeShell(chunk, mask, cap, host) || !nativeShell(chunk, mask, heart, host)
                            || !chunk.getBlockState(back).is(host)) continue;
                    // Complete solid collar on both layers. Keep cluster roots, ores and later dressing intact.
                    if (!collar(chunk, mask, cap, into, host) || !collar(chunk, mask, heart, into, host)) continue;
                    var side = (hash & 4) == 0 ? into.getClockWise() : into.getCounterClockWise();
                    if (!chunk.getBlockState(eye.relative(side)).isAir()) side = side.getOpposite();
                    if (!chunk.getBlockState(eye.relative(side)).isAir()) continue;
                    var tip = (hash & 8) == 0 && chunk.getBlockState(eye.above()).isAir() ? Direction.UP : Direction.DOWN;
                    var tail = cap.relative((hash & 1) == 0 ? tip.getOpposite() : side.getOpposite());
                    var bend = tail.relative((hash & 1) == 0 ? side : tip);
                    if ((hash & 16) != 0 && nativeShell(chunk, mask, bend, host)) tail = bend;
                    best = new Pocket(cap, into.getOpposite(), side, tip, tail, hash);
                }
            }
        return best;
    }

    private static boolean collar(ChunkAccess chunk, Mask mask, BlockPos p, Direction into, Block host) {
        return nativeShell(chunk, mask, p.above(), host) && nativeShell(chunk, mask, p.below(), host)
                && nativeShell(chunk, mask, p.relative(into.getClockWise()), host)
                && nativeShell(chunk, mask, p.relative(into.getCounterClockWise()), host);
    }

    private static boolean nativeShell(ChunkAccess chunk, Mask mask, BlockPos p, Block host) {
        return mask.code(p.getX(), p.getY(), p.getZ()) == CrystalCaves.Block.SHELL && chunk.getBlockState(p).is(host);
    }
}
