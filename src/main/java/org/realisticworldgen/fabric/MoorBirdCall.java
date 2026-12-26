package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.Year;

public final class MoorBirdCall {
    public static final Identifier MOOR = Identifier.parse("realistic_worldgen:heather_moor");
    private static final Identifier BOG = Identifier.parse("realistic_worldgen:peat_bog");
    private static final int[][] RING = {{8,0},{6,6},{0,8},{-6,6},{-8,0},{-6,-6},{0,-8},{6,-6}};

    private MoorBirdCall() {}

    // One opportunity in the middle 40 seconds of each 100, at least a minute apart.
    // Use game time for spacing even when the daylight clock stops or jumps.
    public static boolean due(long time, int dayTick, float season, float night, float storm) {
        if (time % 20 != 0 || dayTick < 200 || dayTick >= 4200 || night > .2F || storm >= .2F) return false;
        long window = Math.floorDiv(time, 2000L);
        int second = Math.floorMod(time, 2000) / 20;
        if (second != 30 + (int) (40 * Noise.unit(window ^ 0xB17D1L))) return false;
        return Noise.unit(window ^ 0xB17D2L) < (Year.spring(season) - .6F) * 1.8;
    }

    @FunctionalInterface
    public interface Loaded {
        ChunkAccess get(int chunkX, int chunkZ);
    }

    // Recheck the listener since Air's shared biome survey may be a second old.
    // The existing subtitle names the bog, so only call over an exposed lawn of living moss on peat.
    public static BlockPos source(Loaded loaded, BlockPos feet, long time, Block green, Block red, Block peat) {
        var call = select(loaded, feet, time, green, red, peat, null);
        return call == null ? null : call.source();
    }

    public record Call(BlockPos source, boolean grouse) {}

    // The bog voice keeps first choice. Only use a heather site if the same ring has no bog lawn.
    public static Call select(Loaded loaded, BlockPos feet, long time, Block green, Block red, Block peat, Block heather) {
        var here = loaded.get(feet.getX() >> 4, feet.getZ() >> 4);
        if (here == null || feet.getY() < here.getMinY() || feet.getY() > here.getMaxY()
                || !here.getBiome(feet.getX(), feet.getY(), feet.getZ()).is(MOOR)) return null;
        int start = (int) Noise.mix(time ^ 0xB17D3L);
        BlockPos cover = null;
        for (int i = 0; i < RING.length; i++) {
            var step = RING[Math.floorMod(start + i, RING.length)];
            int x = feet.getX() + step[0], z = feet.getZ() + step[1];
            var chunk = loaded.get(x >> 4, z >> 4);
            if (chunk == null) continue;
            int y = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
            if (y <= chunk.getMinY() || y + 1 > chunk.getMaxY() || Math.abs(y + 1 - feet.getY()) > 4) continue;
            var biome = chunk.getBiome(x, y, z);
            if (biome.is(BOG) && chunk.getBiome(x, y + 1, z).is(BOG)) {
                var pos = new BlockPos(x, y, z);
                var lawn = chunk.getBlockState(pos);
                if ((lawn.is(green) || lawn.is(red)) && chunk.getBlockState(pos.below()).is(peat))
                    return new Call(pos.above(), false);
            } else if (cover == null && heather != null && biome.is(MOOR) && chunk.getBiome(x, y + 1, z).is(MOOR)) {
                var pos = new BlockPos(x, y, z);
                if (!chunk.getBlockState(pos).is(heather)) continue;
                var ground = chunk.getBlockState(pos.below());
                if (ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.DIRT)
                        || ground.is(Blocks.COARSE_DIRT) || ground.is(Blocks.PODZOL)) cover = pos;
            }
        }
        return cover == null ? null : new Call(cover, true);
    }
}
