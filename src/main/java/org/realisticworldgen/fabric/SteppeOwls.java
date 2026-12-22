package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.GaleSteppe;
import org.realisticworldgen.planet.PlanetModel;

/** SB-F1. Cool Gale Steppe falls below the warm grassland cutoff used by the owl. */
public final class SteppeOwls {
    private static final Identifier STEPPE = Identifier.parse("realistic_worldgen:gale_steppe");

    private SteppeOwls() {}

    static int centre(int block) {
        return (block & ~3) + 2;
    }

    // The stock memo asks before the block check. Use the same horizontal quart as PlanetBiomeSource.
    public static boolean column(PlanetModel model, int x, int z) {
        var law = GaleSteppe.of(model);
        if (law.cells() == 0) return false;
        int bx = centre(x), bz = centre(z);
        return law.weight(model.column(bx, bz), bx, bz) > 0;
    }

    // The final, loaded biome wins over a potential steppe hidden by another claim.
    // MobSpawns still checks free space, bare soil, daylight exposure and nearby trunks.
    public static boolean habitat(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || !server.hasChunkAt(pos)
                || !(server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)
                || !namedSteppe(generator.getBiomeSource(), server.getBiome(pos))) return false;
        // The stock also tries group members up to two blocks from its original column.
        var model = generator.model();
        return MobSpawns.dryLand(model.column(pos.getX(), pos.getZ()), model.config.seaLevel());
    }

    static boolean namedSteppe(BiomeSource source, Holder<Biome> actual) {
        return actual.is(STEPPE) && source instanceof PlanetBiomeSource planet
                && planet.named(PlanetBiomeSource.Named.GALE_STEPPE).filter(h -> h.is(STEPPE)).isPresent();
    }
}
