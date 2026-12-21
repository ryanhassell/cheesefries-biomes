package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;

/** The raw mountain rocks that take the place of stone in a block field. */
public final class BlockFieldHorns {
    private static final Identifier FIELD = Identifier.parse("realistic_worldgen:block_field");

    private BlockFieldHorns() {}

    public static boolean hitsRock(BiomeSource source, LevelReader level, BlockPos front) {
        if (!(source instanceof PlanetBiomeSource planet)
                || planet.named(PlanetBiomeSource.Named.BLOCK_FIELD).filter(h -> h.is(FIELD)).isEmpty()) return false;
        // Respect packs that remove stone as a horn target.
        if (!Blocks.STONE.defaultBlockState().is(BlockTags.SNAPS_GOAT_HORN)) return false;
        return fieldRock(level, front) || fieldRock(level, front.above());
    }

    private static boolean fieldRock(LevelReader level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return (state.is(Blocks.GRANITE) || state.is(Blocks.DIORITE) || state.is(Blocks.ANDESITE))
                && level.getBiome(pos).is(FIELD);
    }
}
