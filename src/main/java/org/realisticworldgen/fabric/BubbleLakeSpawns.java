package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;

/** Bubble Lakes occupy still spill basins. The bottom water block cannot support a surface spawn. */
public final class BubbleLakeSpawns {
    private static final Identifier LAKE = Identifier.parse("realistic_worldgen:bubble_lakes");

    private BubbleLakeSpawns() {}

    public static int waterline(int sea, EntityType<?> type, LevelAccessor level, EntitySpawnReason reason, BlockPos pos) {
        if (reason != EntitySpawnReason.NATURAL || (type != EntityTypes.SALMON && type != EntityTypes.SQUID)
                || pos.getY() <= sea || !(level instanceof ServerLevel server)
                || !(server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)
                || !level.getBiome(pos).is(LAKE) || !enabled(generator.getBiomeSource())
                || !level.getBlockState(pos).is(Blocks.WATER)) return sea;

        var model = generator.model();
        int x = pos.getX(), z = pos.getZ();
        var column = model.column(x, z);
        if (!Double.isFinite(column.water()) || column.channelDistance() < 1
                || Double.isFinite(column.fallingWater())) return sea;
        int lake = model.lakeAt(x, z, column.height());
        if (lake < 0 || model.lakes.lakes().get(lake).level() != column.water()) return sea;
        int bed = column.top(sea);
        // Density or digging can lower this marginal bed. Keep the ocean band if water
        // below sea level already supports a vanilla attempt there.
        if (bed == sea - 1 && level.getFluidState(pos.atY(bed)).is(FluidTags.WATER)) return sea;
        return reference(sea, pos.getY(), bed, (int) column.water());
    }

    static boolean enabled(BiomeSource source) {
        return source instanceof PlanetBiomeSource planet && planet.bubbleLakeClaimsEnabled()
                && planet.named(PlanetBiomeSource.Named.BUBBLE_LAKES).filter(h -> h.is(LAKE)).isPresent();
    }

    // Leave columns that already reach the ocean band alone. Never extend the lake into tanks or caves.
    static int reference(int sea, int y, int bed, int surface) {
        // Both predicates need water below the candidate, so the first viable Y is bed + 2.
        return bed + 2 > sea && y > sea && y > bed && y < surface ? surface : sea;
    }
}
