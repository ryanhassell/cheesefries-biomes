package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;

/** IceShelfBlocks lays firn as solid snow. Keep the exception local to the shelf's own bear row. */
public final class ShelfBearHabitat {
    private static final Identifier SHELF = Identifier.parse("realistic_worldgen:ice_shelf");

    private ShelfBearHabitat() {}

    public static boolean allows(BiomeSource source, LevelReader level, BlockPos pos, EntitySpawnReason reason) {
        if (reason != EntitySpawnReason.NATURAL || !(source instanceof PlanetBiomeSource planet)
                || planet.named(PlanetBiomeSource.Named.ICE_SHELVES).filter(h -> h.is(SHELF)).isEmpty()) return false;
        var biome = level.getBiome(pos);
        // Leave explicit alternate-substrate packs and the vanilla frozen oceans to vanilla.
        if (!biome.is(SHELF) || biome.is(BiomeTags.POLAR_BEARS_SPAWN_ON_ALTERNATE_BLOCKS)
                || !Blocks.GRASS_BLOCK.defaultBlockState().is(BlockTags.ANIMALS_SPAWNABLE_ON)) return false;
        var floor = pos.below();
        return level.getBlockState(floor).is(Blocks.SNOW_BLOCK) && level.getBiome(floor).is(SHELF)
                && level.getRawBrightness(pos, 0) > 8;
    }
}
