package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Noise;

/** SB-MP2 / SB-C2. A rain strike on the exposed skin of a fresh ropy basalt flow. */
public final class MalpaisRain {
    public static final Identifier MALPAIS = Identifier.parse("realistic_worldgen:malpais");

    private MalpaisRain() {}

    // At most one column every eight ticks. Never draw from the level RNG for a probe.
    public static BlockPos probe(BlockPos feet, long time, ParticleStatus status, float rain, float snow) {
        if (status == ParticleStatus.MINIMAL || time % 8 != 0 || !(rain > 0) || snow > 0
                || (status == ParticleStatus.DECREASED && time % 16 != 0)) return null;
        long h = Noise.mix(feet.asLong() ^ (time >> 3) ^ 0x4D505241494EL);
        int dx = Math.floorMod(h, 17) - 8;
        int dz = Math.floorMod(h >> 32, 17) - 8;
        int distance = dx * dx + dz * dz;
        if (distance < 4 || distance > 64 || Noise.unit(h ^ 0x51EAL) >= .25 + .75 * rain) return null;
        return feet.offset(dx, 0, dz);
    }

    // VolcanoColumn.flowBlock reserves this cap for flow age < FRESH_FLOW.
    // Ordinary smooth basalt, even in the same biome, is not evidence of heat.
    public static BlockPos impact(ChunkAccess chunk, BlockPos near, Block cap) {
        int x = near.getX(), z = near.getZ();
        if (chunk == null || chunk.getPos().x() != (x >> 4) || chunk.getPos().z() != (z >> 4)
                || !chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) return null;
        int y = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
        if (y <= chunk.getMinY() || y >= chunk.getMaxY() || Math.abs(y + 1 - near.getY()) > 4) return null;
        var rock = new BlockPos(x, y, z);
        if (!chunk.getBlockState(rock).is(cap) || !chunk.getBlockState(rock.below()).is(Blocks.SMOOTH_BASALT)
                || !chunk.getBlockState(rock.above()).isAir() || !chunk.getBiome(x, y, z).is(MALPAIS)
                || !chunk.getBiome(x, y + 1, z).is(MALPAIS)) return null;
        return rock.above();
    }
}
