package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Noise;

/** SB-S1. Listen from the delta bank. The channel itself may be a river biome. */
public final class DeltaChannel {
    public static final Identifier DELTA = Identifier.parse("realistic_worldgen:inland_delta");
    private static final ResourceKey<Block> PAD = ResourceKey.create(Registries.BLOCK,
            Identifier.parse("realistic_worldgen:flowering_lily_pad"));
    private static final ResourceKey<Block> RUSH = ResourceKey.create(Registries.BLOCK,
            Identifier.parse("realistic_worldgen:bulrush"));
    private static final ResourceKey<Block> GYPSUM = ResourceKey.create(Registries.BLOCK,
            Identifier.parse("realistic_worldgen:gypsum"));
    private static final TagKey<Block> GRAVELS = TagKey.create(Registries.BLOCK,
            Identifier.parse("realistic_worldgen:gravels"));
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
                var plant = channel.getBlockState(top);
                // A closed flower still has a floating pad. A reed head can stand above a
                // waterlogged foot or stem. Keep the sound at the waterline in both cases.
                boolean lily = plant.is(Blocks.LILY_PAD) || plant.is(PAD);
                boolean reed = plant.is(RUSH);
                var water = reed ? reedWater(channel, top, plant) : lily ? top.below() : top;
                if (water == null || Math.abs(water.getY() + 1 - feet.getY()) > 3) continue;
                var state = reed || lily ? channel.getBlockState(water) : plant;
                boolean grass = state.is(Blocks.SEAGRASS);
                boolean tall = state.is(Blocks.TALL_SEAGRASS);
                if ((!reed && !grass && !tall && !state.is(Blocks.WATER)) || !state.getFluidState().isSource()) continue;
                var biome = channel.getBiome(x, water.getY(), z);
                if (!biome.is(DELTA) && (!biome.is(BiomeTags.IS_RIVER) || biome.is(BubbleLakeIce.LAKE))) continue;
                var bank = water.relative(out.getOpposite());
                var land = loaded.get(bank.getX() >> 4, bank.getZ() >> 4);
                if (land == null) continue;
                var soil = land.getBlockState(bank);
                var foot = exposedFoot(land, bank, soil);
                if (foot == null) continue;
                var pos = water.above();
                if (answerTo != null) {
                    double separation = answerTo.distSqr(pos);
                    if (separation < 9 || separation > 144) continue;
                }
                // A bare gypsum lip marks a habitat only while the channel has rooted grass.
                boolean needsBed = tall || soil.is(GYPSUM);
                if (needsBed || (cue != Cue.WATER && !grass && !reed && !lily)) {
                    grass = grassBed(channel, water, state);
                    if (needsBed && !grass) continue;
                }
                if (cue == Cue.WATER || lily || grass || reed || foot.is(Blocks.SUGAR_CANE) || foot.is(RUSH))
                    return new Call(pos, cue);
                if (bare == null) bare = pos;
            }
        }
        return bare == null || answerTo != null ? null : new Call(bare, Cue.WATER);
    }

    // SB-ID2 channels run two to four blocks deep. Follow only clear source
    // water to a rooted bed. A tall blade can reach the surface in two blocks.
    private static boolean grassBed(ChunkAccess channel, BlockPos pos, BlockState state) {
        for (int depth = 1; depth <= 4 && pos.getY() > channel.getMinY(); depth++) {
            if (state.is(Blocks.TALL_SEAGRASS)) {
                if (depth == 4 || state.getValue(DoublePlantBlock.HALF) != DoubleBlockHalf.UPPER) return false;
                pos = pos.below();
                var root = channel.getBlockState(pos);
                if (pos.getY() <= channel.getMinY() || !root.is(Blocks.TALL_SEAGRASS)
                        || root.getValue(DoublePlantBlock.HALF) != DoubleBlockHalf.LOWER) return false;
            } else if (!state.is(Blocks.SEAGRASS)) {
                if (depth == 4 || !state.is(Blocks.WATER) || !state.getFluidState().isSource()) return false;
                pos = pos.below();
                state = channel.getBlockState(pos);
                continue;
            }
            var bed = channel.getBlockState(pos.below());
            return bankMaterial(bed) || bed.is(Blocks.CLAY) || bed.is(GYPSUM);
        }
        return false;
    }

    // RiverMarginDecoration and hand planting both use a dry head and at most one middle.
    // Ignore detached heads and stale waterlogged fragments during block updates.
    private static BlockPos reedWater(ChunkAccess chunk, BlockPos top, BlockState head) {
        if (head.getValue(BulrushBlock.PART) != BulrushBlock.Part.TOP
                || head.getValue(BulrushBlock.WATERLOGGED)) return null;
        var pos = top.below();
        var stem = chunk.getBlockState(pos);
        if (!stem.is(RUSH)) return null;
        boolean middle = stem.getValue(BulrushBlock.PART) == BulrushBlock.Part.MIDDLE;
        var foot = middle ? pos.below() : pos;
        if (foot.getY() <= chunk.getMinY()) return null;
        var base = middle ? chunk.getBlockState(foot) : stem;
        if (!base.is(RUSH) || base.getValue(BulrushBlock.PART) != BulrushBlock.Part.BOTTOM
                || !base.getValue(BulrushBlock.WATERLOGGED)) return null;
        var soil = chunk.getBlockState(foot.below());
        if (!BulrushBlock.soil(soil) && !BulrushBlock.wetGround(soil)) return null;
        return stem.getValue(BulrushBlock.WATERLOGGED) ? pos : foot;
    }

    private static boolean gravel(BlockState state) {
        return state.is(Blocks.GRAVEL) || state.is(GRAVELS);
    }

    private static boolean bankMaterial(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.MUD)
                || state.is(Blocks.SAND) || gravel(state);
    }

    private static BlockState exposedFoot(ChunkAccess land, BlockPos bank, BlockState soil) {
        int x = bank.getX(), y = bank.getY(), z = bank.getZ();
        if (!land.getBiome(x, y, z).is(DELTA) || !land.getBiome(x, y + 1, z).is(DELTA)) return null;
        if (soil.is(GYPSUM))
            return Heights.top(land, Heightmap.Types.WORLD_SURFACE, x, z) == y ? land.getBlockState(bank.above()) : null;
        if (!bankMaterial(soil)) return null;
        // RiverMargins includes the one-block rim. Move only the plant check up,
        // leaving the sound at the water and rejecting taller walls and decks.
        var foot = land.getBlockState(bank.above());
        boolean raised = bankMaterial(foot);
        if (raised) {
            if (y + 2 > land.getMaxY() || !land.getBiome(x, y + 2, z).is(DELTA)) return null;
            bank = bank.above();
            soil = foot;
            foot = land.getBlockState(bank.above());
        }
        int height = Heights.top(land, Heightmap.Types.WORLD_SURFACE, x, z) - bank.getY();
        if (height < 0 || height > 3 || (height > 0 && gravel(soil))) return null;
        // A lower channel cannot support raised cane or a dry reed on mineral soil.
        if (raised && (foot.is(Blocks.SUGAR_CANE) || (foot.is(RUSH) && !soil.is(Blocks.MUD)))) return null;
        boolean reed = foot.is(RUSH);
        if (reed && (height < BulrushBlock.SHORTEST || soil.is(Blocks.SAND))) return null;
        for (int h = 1; h <= height; h++) {
            var cover = h == 1 ? foot : land.getBlockState(bank.above(h));
            if (reed) {
                if (!cover.is(RUSH) || cover.getValue(BulrushBlock.PART) != BulrushBlock.part(h - 1, height)
                        || cover.getValue(BulrushBlock.WATERLOGGED)) return null;
                continue;
            }
            if (!cover.is(Blocks.SUGAR_CANE) && !cover.is(Blocks.SHORT_GRASS) && !cover.is(Blocks.TALL_GRASS))
                return null;
        }
        return foot;
    }
}
