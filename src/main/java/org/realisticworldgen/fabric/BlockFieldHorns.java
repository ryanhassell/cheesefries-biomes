package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;

/** The mountain rocks that take the place of stone in block fields and on volcanic cones. */
public final class BlockFieldHorns {
    private static final Identifier FIELD = Identifier.parse("realistic_worldgen:block_field");
    private static final Identifier VOLCANO = Identifier.parse("realistic_worldgen:volcano");

    private BlockFieldHorns() {}

    public static boolean hitsRock(BiomeSource source, LevelReader level, BlockPos front) {
        if (!(source instanceof PlanetBiomeSource planet)) return false;
        // Respect packs that remove stone as a horn target.
        if (!Blocks.STONE.defaultBlockState().is(BlockTags.SNAPS_GOAT_HORN)) return false;
        return mountainRock(planet, level, front) || mountainRock(planet, level, front.above());
    }

    private static boolean mountainRock(PlanetBiomeSource planet, LevelReader level, BlockPos pos) {
        var state = level.getBlockState(pos);
        boolean field = state.is(Blocks.GRANITE) || state.is(Blocks.DIORITE) || state.is(Blocks.ANDESITE);
        boolean cone = state.is(Blocks.BASALT) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.BLACKSTONE)
                || state.is(Blocks.ANDESITE) || state.is(Blocks.TUFF);
        if (!field && !cone) return false;
        // Andesite belongs to both palettes. Check the actual impact cell and its own enabled slot.
        var biome = level.getBiome(pos);
        if (field && biome.is(FIELD))
            return planet.named(PlanetBiomeSource.Named.BLOCK_FIELD).filter(h -> h.is(FIELD)).isPresent();
        return cone && biome.is(VOLCANO)
                && planet.named(PlanetBiomeSource.Named.VOLCANO).filter(h -> h.is(VOLCANO)).isPresent();
    }
}
