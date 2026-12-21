package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Noise;

/** An occasional flower for rabbit keepers among the herbs of a coastal fog oasis. */
final class LomasForage {
    private static final Identifier LOMAS = Identifier.parse("realistic_worldgen:lomas");

    private LomasForage() {}

    static void place(PlanetChunkGenerator generator, ChunkAccess chunk, long seed) {
        // One independent draw in half the chunks. Never redirect a blocked site.
        var cell = chunk.getPos();
        long draw = Noise.mix(seed ^ 0x10A5F04A6EL ^ cell.pack());
        if (draw < 0 || !(generator.getBiomeSource() instanceof PlanetBiomeSource source)
                || source.named(PlanetBiomeSource.Named.LOMAS).filter(h -> h.is(LOMAS)).isEmpty()) return;
        int x = cell.getMinBlockX() + (int) (draw & 15);
        int z = cell.getMinBlockZ() + (int) ((draw >>> 4) & 15);
        int y = Heights.free(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
        if (y <= chunk.getMinY() + 1 || y > chunk.getMaxY()
                || !chunk.getBiome(x, y, z).is(LOMAS) || !chunk.getBiome(x, y - 1, z).is(LOMAS)) return;
        if (!chunk.getAllStarts().isEmpty()) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;

        // LomasStands leaves most of the fog belt as bare grit with rootless tillandsias.
        // Only the turf over dirt in the green patches supports the rooted herb flush.
        var p = new BlockPos(x, y, z);
        var turf = chunk.getBlockState(p.below());
        if (!turf.is(Blocks.GRASS_BLOCK) || !turf.is(BlockTags.SUPPORTS_VEGETATION)
                || !chunk.getBlockState(p.below(2)).is(Blocks.DIRT) || !chunk.getBlockState(p).is(Blocks.AIR)
                || !BuiltInRegistries.ITEM.wrapAsHolder(Items.DANDELION).is(ItemTags.RABBIT_FOOD)) return;
        for (var direction : Direction.Plane.HORIZONTAL) {
            var q = p.relative(direction);
            if ((q.getX() >> 4) != cell.x() || (q.getZ() >> 4) != cell.z()) continue;
            var herb = chunk.getBlockState(q);
            if (!(herb.is(Blocks.SHORT_GRASS) || herb.is(Blocks.FERN)
                    || herb.is(Blocks.OXEYE_DAISY) || herb.is(Blocks.AZURE_BLUET))) continue;
            if (!chunk.getBiome(q.getX(), y, q.getZ()).is(LOMAS)) continue;
            chunk.setBlockState(p, Blocks.DANDELION.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
            return;
        }
    }
}
