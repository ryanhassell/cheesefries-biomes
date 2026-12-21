package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluids;

/** RL-40. The two sides of a duckweed wake, measured from one passing stern. */
public record DuckweedWake(BlockPos pos, BlockState film, double x, double z, double sideX, double sideZ, int ticks) {
    @FunctionalInterface
    public interface Loaded {
        ChunkAccess get(int chunkX, int chunkZ);
    }

    public static boolean moving(double dx, double dz) {
        double speedSquared = dx * dx + dz * dz;
        return speedSquared >= .06 * .06 && speedSquared <= .65 * .65;
    }

    public static DuckweedWake sample(Loaded loaded, Block duckweed, double x, double y, double z, double dx, double dz) {
        // Ignore bobbing in place and large corrections. Follow travel even when rowing backwards.
        if (!moving(dx, dz)) return null;
        double speed = Math.sqrt(dx * dx + dz * dz);
        double ux = dx / speed, uz = dz / speed;
        double sternX = x - ux * .55, sternZ = z - uz * .55;
        var pos = BlockPos.containing(sternX, y + .75, sternZ);
        var chunk = loaded.get(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || pos.getY() <= chunk.getMinY() || pos.getY() > chunk.getMaxY()) return null;
        var film = chunk.getBlockState(pos);
        if (!film.is(duckweed) || !chunk.getFluidState(pos.below()).isSourceOfType(Fluids.WATER)) return null;
        // Two blocks at rowing speed. Settle within a second even if the boat slows to a stop.
        return new DuckweedWake(pos, film, sternX, sternZ, -uz, ux, Math.min(20, (int) (2 / speed)));
    }

    // Start against the hull, fan out, then drift back to the centre line.
    public static double offset(double progress) {
        return (.38 + 1.86 * progress) * (1 - progress);
    }
}
