package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Noise;

/** SB-S1. Listen from the delta bank. The channel itself may be a river biome. */
public final class DeltaChannel {
    public static final Identifier DELTA = Identifier.parse("realistic_worldgen:inland_delta");
    private static final Direction[] RAYS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private DeltaChannel() {}

    public enum Cue { WATER, BIRD, FROG }
    public record Call(BlockPos source, Cue cue) {}

    // One opportunity per 40 seconds, separated by at least 21 seconds even with daylight paused.
    public static boolean due(long time, float storm) {
        if (time % 20 != 0 || storm >= .3F) return false;
        long window = Math.floorDiv(time, 800L);
        return Math.floorMod(time, 800) / 20 == 10 + (int) (20 * Noise.unit(window ^ 0xDE17A1L));
    }

    static Cue cue(long time, int dayTick, float night) {
        if (Noise.unit(time ^ 0xDE17A2L) < .25) return Cue.WATER;
        if (dayTick >= 500 && dayTick < 11000 && night < .25F) return Cue.BIRD;
        if (dayTick >= 13500 && dayTick < 22500 && night > .6F) return Cue.FROG;
        return Cue.WATER;
    }

    @FunctionalInterface
    public interface Loaded {
        ChunkAccess get(int chunkX, int chunkZ);
    }

    // The shared survey can lag behind a moving listener. Never fetch a missing chunk.
    // An answering frog needs a second patch of cover on the same night.
    public static Call listen(Loaded loaded, BlockPos feet, long time, int dayTick, float night, BlockPos answerTo) {
        var here = loaded.get(feet.getX() >> 4, feet.getZ() >> 4);
        if (here == null || feet.getY() < here.getMinY() || feet.getY() > here.getMaxY()
                || !here.getBiome(feet.getX(), feet.getY(), feet.getZ()).is(DELTA)) return null;
        var cue = cue(time, dayTick, night);
        if (answerTo != null && cue != Cue.FROG) return null;
        int start = (int) Noise.mix(time ^ 0xDE17A3L);
        BlockPos bare = null;
        for (int i = 0; i < 4; i++) {
            var out = RAYS[(start + i) & 3];
            for (int distance = 1; distance <= 6; distance++) {
                int x = feet.getX() + distance * out.getStepX(), z = feet.getZ() + distance * out.getStepZ();
                var channel = loaded.get(x >> 4, z >> 4);
                if (channel == null) break;
                int y = Heights.top(channel, Heightmap.Types.WORLD_SURFACE, x, z);
                if (y <= channel.getMinY() || y >= channel.getMaxY()) continue;
                var top = new BlockPos(x, y, z);
                boolean lily = channel.getBlockState(top).is(Blocks.LILY_PAD);
                var water = lily ? top.below() : top;
                if (Math.abs(water.getY() + 1 - feet.getY()) > 3) continue;
                var state = channel.getBlockState(water);
                boolean grass = state.is(Blocks.SEAGRASS);
                if ((!grass && !state.is(Blocks.WATER)) || !state.getFluidState().isSource()) continue;
                var biome = channel.getBiome(x, water.getY(), z);
                if (!biome.is(DELTA) && (!biome.is(BiomeTags.IS_RIVER) || biome.is(BubbleLakeIce.LAKE))) continue;
                var bank = water.relative(out.getOpposite());
                var land = loaded.get(bank.getX() >> 4, bank.getZ() >> 4);
                if (land == null || !exposed(land, bank)) continue;
                var pos = water.above();
                if (answerTo != null) {
                    double separation = answerTo.distSqr(pos);
                    if (separation < 9 || separation > 144) continue;
                }
                if (cue == Cue.WATER || lily || grass || land.getBlockState(bank.above()).is(Blocks.SUGAR_CANE))
                    return new Call(pos, cue);
                if (bare == null) bare = pos;
            }
        }
        return bare == null || answerTo != null ? null : new Call(bare, Cue.WATER);
    }

    private static boolean exposed(ChunkAccess land, BlockPos bank) {
        int x = bank.getX(), y = bank.getY(), z = bank.getZ();
        if (!land.getBiome(x, y, z).is(DELTA) || !land.getBiome(x, y + 1, z).is(DELTA)) return false;
        var soil = land.getBlockState(bank);
        if (!soil.is(Blocks.GRASS_BLOCK) && !soil.is(Blocks.DIRT) && !soil.is(Blocks.MUD) && !soil.is(Blocks.SAND))
            return false;
        int height = Heights.top(land, Heightmap.Types.WORLD_SURFACE, x, z) - y;
        if (height > 3) return false;
        for (int h = 1; h <= height; h++) {
            var cover = land.getBlockState(bank.above(h));
            if (!cover.is(Blocks.SUGAR_CANE) && !cover.is(Blocks.SHORT_GRASS) && !cover.is(Blocks.TALL_GRASS))
                return false;
        }
        return true;
    }
}
