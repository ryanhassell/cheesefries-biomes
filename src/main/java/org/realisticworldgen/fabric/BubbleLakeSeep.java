package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Noise;

/** SB-C2. One rising packet of gas over an organic bed close to an exposed lake bank. */
public record BubbleLakeSeep(BlockPos surface, int depth) {
    private static final ResourceKey<Block> PEAT = ResourceKey.create(Registries.BLOCK, Identifier.parse("realistic_worldgen:peat"));
    private static final ResourceKey<Block> MOSS = ResourceKey.create(Registries.BLOCK, Identifier.parse("realistic_worldgen:sphagnum_moss"));
    private static final ResourceKey<Block> RED_MOSS = ResourceKey.create(Registries.BLOCK, Identifier.parse("realistic_worldgen:red_sphagnum"));
    private static final int REACH = 4;
    private static final int MAX_DEPTH = 4;

    // Each eight-second sweep visits sixteen jittered sites. World coordinates fix the
    // vents, while the release varies between sweeps. No level RNG or stored chunk refs.
    public static BlockPos candidate(int x, int y, int z, long time) {
        long sweep = Math.floorDiv(time, 160);
        int slot = (Math.floorMod(time, 160) / 10 * 11) & 15;
        int tx = Math.floorDiv(x + 3, 6) - 2 + (slot & 3);
        int tz = Math.floorDiv(z + 3, 6) - 2 + (slot >> 2);
        long site = site(tx, tz);
        if (Noise.unit(site ^ sweep) >= .7) return null;
        return new BlockPos(tx * 6 + Math.floorMod(site, 6), y, tz * 6 + Math.floorMod(site >> 32, 6));
    }

    // The same fixed vent as the summer trail, independent of its intermittent release.
    private static long site(int tx, int tz) {
        return Noise.mix(((long) tx << 32) ^ (tz & 0xffffffffL) ^ 0x51EEB17L);
    }

    static boolean siteAt(BlockPos pos) {
        int x = pos.getX(), z = pos.getZ();
        long site = site(Math.floorDiv(x, 6), Math.floorDiv(z, 6));
        return Math.floorMod(x, 6) == Math.floorMod(site, 6)
                && Math.floorMod(z, 6) == Math.floorMod(site >> 32, 6);
    }

    static boolean opened(BubbleLakeIce.Loaded loaded, BlockPos gap) {
        return siteAt(gap) && sample(loaded, gap, true) != null;
    }

    public static int pulse(long time, ParticleStatus status) {
        int tick = Math.floorMod(time, 10);
        if (status == ParticleStatus.MINIMAL || tick > 6 || (tick & 1) != 0) return -1;
        if (status == ParticleStatus.DECREASED && tick != 0 && tick != 6) return -1;
        return tick / 2;
    }

    public double height(int pulse) {
        return surface.getY() + 1.12 - depth + (depth - .44) * pulse / 3;
    }

    private static boolean organic(BlockState state) {
        // The Worldgen organic sediment palette, plus exposed bog material.
        return state.is(Blocks.MUD) || state.is(Blocks.MUDDY_MANGROVE_ROOTS)
                || state.is(PEAT) || state.is(MOSS) || state.is(RED_MOSS);
    }

    public static BubbleLakeSeep sample(BubbleLakeIce.Loaded loaded, BlockPos near) {
        return sample(loaded, near, false);
    }

    private static BubbleLakeSeep sample(BubbleLakeIce.Loaded loaded, BlockPos near, boolean opened) {
        int x = near.getX(), z = near.getZ();
        var chunk = loaded.get(x >> 4, z >> 4);
        if (chunk == null) return null;
        int y = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
        // Fabric AFTER follows removal but precedes IceBlock.playerDestroy's refill.
        // Keep the original waterline for the bank and depth, requiring real water below the gap.
        if (opened) {
            if (y != near.getY() - 1 || !chunk.getBlockState(near).isAir()) return null;
            y++;
        }
        if (Math.abs(near.getY() - y) > 6 || y <= chunk.getMinY() || y >= chunk.getMaxY()
                || !chunk.getBiome(x, y, z).is(BubbleLakeIce.LAKE)) return null;
        var top = new BlockPos(x, y, z);
        if (!chunk.getBlockState(top.above()).isAir()) return null;
        int first = opened ? 1 : 0;
        for (int depth = first; depth <= MAX_DEPTH && y - depth >= chunk.getMinY(); depth++) {
            var block = chunk.getBlockState(top.below(depth));
            if (block.is(Blocks.WATER) && block.getFluidState().isSource()) continue;
            if (depth == first || !organic(block) || !chunk.getBiome(x, y - depth + 1, z).is(BubbleLakeIce.LAKE))
                return null;
            // Sample the bank at water level, independent of which biome owns the dry side.
            for (var side : Direction.Plane.HORIZONTAL) {
                var bank = top.relative(side, REACH);
                int bx = bank.getX() >> 4, bz = bank.getZ() >> 4;
                var shore = bx == (x >> 4) && bz == (z >> 4) ? chunk : loaded.get(bx, bz);
                if (shore == null) continue;
                if (!shore.getBlockState(bank.above()).isAir()) {
                    bank = bank.above();
                    if (bank.getY() >= shore.getMaxY() || !shore.getBlockState(bank.above()).isAir()) continue;
                }
                var soil = shore.getBlockState(bank);
                // Air just above the soil can be a cavity under a roof or ice shelf.
                if ((soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.DIRT) || soil.is(Blocks.PODZOL) || organic(soil))
                        && Heights.top(shore, Heightmap.Types.WORLD_SURFACE, bank.getX(), bank.getZ()) == bank.getY())
                    return new BubbleLakeSeep(top, depth);
            }
            return null;
        }
        return null;
    }
}
