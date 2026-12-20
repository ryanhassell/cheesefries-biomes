package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.planet.SubBiomes;

/** The lower fan's seasonal grass. The delta biome already selects the low dry banks
 * of a terminal reach, including ground set back from today's waterline. */
public final class DeltaBankGrass {
    private static final Identifier DELTA = Identifier.parse("realistic_worldgen:inland_delta");

    private DeltaBankGrass() {}

    public static void place(WorldGenLevel level, ChunkAccess chunk, long seed, List<BoundingBox> boxes) {
        var pos = chunk.getPos();
        if (SubBiomes.roll(seed, pos.x(), pos.z(), 0xDE17A0L) >= 1.0 / 3) return;
        int x = pos.getMinBlockX() + (int) (16 * SubBiomes.roll(seed, pos.x(), pos.z(), 0xDE17A1L));
        int z = pos.getMinBlockZ() + (int) (16 * SubBiomes.roll(seed, pos.x(), pos.z(), 0xDE17A2L));
        if (!plant(level, chunk, boxes, x, z)) return;

        // One small tuft at most. Clip the satellites at chunk edges and recheck each site.
        int dx = (int) (3 * SubBiomes.roll(seed, x, z, 0xDE17A3L)) - 1;
        int dz = (int) (3 * SubBiomes.roll(seed, x, z, 0xDE17A4L)) - 1;
        if (dx != 0 && ((x + dx) >> 4) == pos.x()) plant(level, chunk, boxes, x + dx, z);
        if (dz != 0 && ((z + dz) >> 4) == pos.z()) plant(level, chunk, boxes, x, z + dz);
    }

    private static boolean plant(WorldGenLevel level, ChunkAccess chunk, List<BoundingBox> boxes, int x, int z) {
        int y = Heights.free(chunk, Heightmap.Types.WORLD_SURFACE_WG, x, z);
        if (y <= chunk.getMinY() || y >= chunk.getMaxY() || !chunk.getBiome(x, y, z).is(DELTA)
                || !chunk.getBiome(x, y - 1, z).is(DELTA) || !chunk.getBiome(x, y + 1, z).is(DELTA)) return false;
        for (var box : boxes) {
            if (box.intersects(x, z, x, z)) return false;
        }
        var base = new BlockPos(x, y, z);
        var top = base.above();
        if (!level.ensureCanWrite(base) || !level.ensureCanWrite(top)
                || !level.getBlockState(base).isAir() || !level.getBlockState(top).isAir()) return false;
        var soil = level.getBlockState(base.below());
        var grass = Blocks.TALL_GRASS.defaultBlockState();
        if (!(soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.DIRT)) || !grass.canSurvive(level, base)) return false;
        DoublePlantBlock.placeAt(level, grass, base, Block.UPDATE_CLIENTS);
        return true;
    }
}
