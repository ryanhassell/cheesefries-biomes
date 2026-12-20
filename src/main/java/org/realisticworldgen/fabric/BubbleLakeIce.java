package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.planet.Noise;

/** A thermal ping underfoot on a continuous, floating sheet of seasonal lake ice. */
public final class BubbleLakeIce {
    public static final Identifier LAKE = Identifier.parse("realistic_worldgen:bubble_lakes");

    // The vanilla event multiplies the supplied volume by four. The longest of its
    // 23 clips lasts 30.41 seconds, or 34.56 seconds at our minimum pitch.
    public static final float VOLUME = .10F;
    public static final float MIN_PITCH = .88F;
    public static final int GAP_TICKS = 35 * 20;

    public static boolean rested(long now, long previous) {
        return previous == Long.MIN_VALUE || now < previous || now - previous >= GAP_TICKS;
    }

    private BubbleLakeIce() {}

    // One opportunity in the middle of each 30-second window. Never draw from the level RNG.
    public static boolean due(long time, int timeOfDay) {
        if (time % 20 != 0) return false;
        long window = Math.floorDiv(time, 600L);
        int second = Math.floorMod(time, 600) / 20;
        if (second != 8 + (int) (14 * Noise.unit(window ^ 0x1CE51A9L))) return false;
        int phase = Math.floorMod(timeOfDay, 12000);
        int distance = Math.min(phase, 12000 - phase);
        double twilight = Math.max(0, 1 - distance / 1800.0);
        return Noise.unit(window ^ 0x1CE51AAL) < .06 + .86 * twilight;
    }

    @FunctionalInterface
    public interface Loaded {
        ChunkAccess get(int chunkX, int chunkZ);
    }

    public static boolean supported(Loaded loaded, BlockPos ice, Block seasonalIce) {
        var chunk = loaded.get(ice.getX() >> 4, ice.getZ() >> 4);
        if (chunk == null || ice.getY() < chunk.getMinY() + 2 || ice.getY() >= chunk.getMaxY()
                || !chunk.getBiome(ice.getX(), ice.getY(), ice.getZ()).is(LAKE)
                || !chunk.getBiome(ice.getX(), ice.getY() + 1, ice.getZ()).is(LAKE)) return false;
        var sheet = chunk.getBlockState(ice);
        // Defer to vanilla if a pack already includes seasonal ice in its ordinary ice chorus.
        if (!sheet.is(seasonalIce) || sheet.is(BlockTags.TRIGGERS_AMBIENT_ICE_BLOCK_SOUNDS)
                || !chunk.getBlockState(ice.above()).isAir()) return false;
        for (int depth = 1; depth <= 2; depth++) {
            var water = chunk.getBlockState(ice.below(depth));
            if (!water.is(Blocks.WATER) || !water.getFluidState().isSource()) return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var p = ice.relative(side);
            var adjacent = loaded.get(p.getX() >> 4, p.getZ() >> 4);
            if (adjacent == null || !adjacent.getBlockState(p).is(seasonalIce)) return false;
        }
        return true;
    }
}
