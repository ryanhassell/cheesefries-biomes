package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.planet.Noise;

/** SB-S1. On dry days, the same fresh rock that steams in rain ticks as it cools. */
public final class MalpaisCooling {
    private static final int[][] RING = {{4,0},{3,3},{0,4},{-3,3},{-4,0},{-3,-3},{0,-4},{3,-3}};

    private MalpaisCooling() {}

    // The clip lasts 12 seconds at normal pitch. Leave at least 90 seconds between starts.
    public static boolean due(long time, float rain, float snow, float thunder) {
        if (time % 20 != 0 || rain != 0 || snow != 0 || thunder != 0) return false;
        long window = Math.floorDiv(time, 3000L);
        return Math.floorMod(time, 3000) / 20 == 45 + (int) (60 * Noise.unit(window ^ 0xC001BA5AL));
    }

    @FunctionalInterface
    public interface Loaded {
        ChunkAccess get(int chunkX, int chunkZ);
    }

    public static BlockPos source(Loaded loaded, BlockPos feet, long time, Block cap) {
        // Air's biome hint can lag a crossing. Confirm both the listener and the actual flow.
        var here = loaded.get(feet.getX() >> 4, feet.getZ() >> 4);
        if (here == null || feet.getY() < here.getMinY() || feet.getY() > here.getMaxY()
                || !here.getBiome(feet.getX(), feet.getY(), feet.getZ()).is(MalpaisRain.MALPAIS)) return null;
        int start = (int) Noise.mix(time ^ 0xC001BA5BL);
        for (int i = 0; i < 4; i++) {
            var offset = RING[(start + 3 * i) & 7];
            var near = feet.offset(offset[0], 0, offset[1]);
            var chunk = loaded.get(near.getX() >> 4, near.getZ() >> 4);
            var site = MalpaisRain.impact(chunk, near, cap);
            if (site != null) return site;
        }
        return null;
    }
}
