package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.planet.SubBiomes;

/** SB-ID2. A pocket of papyrus at the waterline. Harvest three cane and leave both roots. */
public final class DeltaBankCane {
    private static final Identifier DELTA = Identifier.parse("realistic_worldgen:inland_delta");
    private static final Identifier CANE = Identifier.parse("minecraft:patch_sugar_cane");

    private DeltaBankCane() {}

    public static void place(WorldGenLevel level, ChunkAccess chunk, long seed, List<BoundingBox> boxes) {
        var cell = chunk.getPos();
        if (SubBiomes.roll(seed, cell.x(), cell.z(), 0xDE17CA0L) >= .25) return;
        int x = cell.getMinBlockX() + 1 + (int) (14 * SubBiomes.roll(seed, cell.x(), cell.z(), 0xDE17CA1L));
        int z = cell.getMinBlockZ() + 1 + (int) (14 * SubBiomes.roll(seed, cell.x(), cell.z(), 0xDE17CA2L));
        int top = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE_WG, x, z);
        if (top < chunk.getMinY() || !enabled(chunk.getBiome(x, top, z))
                || !chunk.getAllStarts().isEmpty()) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;

        // A delta bank can be just one biome quart wide. Look only within three steps of the chosen bank.
        boolean right = SubBiomes.roll(seed, x, z, 0xDE17CA3L) < .5;
        for (int i = 0; i < 4; i++) for (Direction out : Direction.Plane.HORIZONTAL) {
            int bx = x + i * out.getStepX(), bz = z + i * out.getStepZ();
            if (!inside(cell, bx, bz)) continue;
            int y = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE_WG, bx, bz);
            if (y <= chunk.getMinY() || y + 3 > chunk.getMaxY()) continue;
            var a = new BlockPos(bx, y, bz);
            var b = a.relative(right ? out.getClockWise() : out.getCounterClockWise());
            if (!inside(cell, b.getX(), b.getZ())
                    || Heights.top(chunk, Heightmap.Types.WORLD_SURFACE_WG, b.getX(), b.getZ()) != y
                    || !root(level, chunk, boxes, a, out) || !root(level, chunk, boxes, b, out)) continue;
            var cane = Blocks.SUGAR_CANE.defaultBlockState();
            for (int h = 1; h <= 3; h++) {
                if (!level.setBlock(a.above(h), cane, Block.UPDATE_CLIENTS)) return;
                if (h < 3 && !level.setBlock(b.above(h), cane, Block.UPDATE_CLIENTS)) return;
            }
            return;
        }
    }

    // Honour packs removing cane from the biome. Leave vanilla's placed-feature list and random stream alone.
    static boolean enabled(Holder<Biome> biome) {
        if (!biome.is(DELTA)) return false;
        for (var step : biome.value().getGenerationSettings().features())
            for (var feature : step) if (feature.is(CANE)) return true;
        return false;
    }

    private static boolean inside(ChunkPos cell, int x, int z) {
        // Survival reads the four neighbours. Leave a block inside every chunk boundary.
        int dx = x - cell.getMinBlockX(), dz = z - cell.getMinBlockZ();
        return dx >= 1 && dx <= 14 && dz >= 1 && dz <= 14;
    }

    private static boolean root(WorldGenLevel level, ChunkAccess chunk, List<BoundingBox> boxes, BlockPos soil, Direction out) {
        int x = soil.getX(), y = soil.getY(), z = soil.getZ();
        if (!chunk.getBiome(x, y, z).is(DELTA)) return false;
        var water = soil.relative(out);
        var channel = chunk.getBiome(water.getX(), y, water.getZ());
        if (!channel.is(DELTA) && !channel.is(BiomeTags.IS_RIVER)) return false;
        for (var box : boxes) {
            if (box.intersects(x, z, x, z) || box.intersects(water.getX(), water.getZ(), water.getX(), water.getZ()))
                return false;
        }
        var bed = level.getBlockState(soil);
        if (!(bed.is(Blocks.GRASS_BLOCK) || bed.is(Blocks.DIRT) || bed.is(Blocks.MUD) || bed.is(Blocks.SAND))
                || !level.getBlockState(water).is(Blocks.WATER) || !level.getFluidState(water).isSource()
                || !level.getBlockState(water.above()).is(Blocks.AIR)) return false;
        for (int h = 1; h <= 3; h++) {
            var p = soil.above(h);
            if (!chunk.getBiome(x, y + h, z).is(DELTA) || !level.ensureCanWrite(p)
                    || !level.getBlockState(p).is(Blocks.AIR)) return false;
        }
        for (var side : Direction.Plane.HORIZONTAL)
            if (level.getBlockState(soil.above().relative(side)).is(Blocks.SUGAR_CANE)) return false;
        return Blocks.SUGAR_CANE.defaultBlockState().canSurvive(level, soil.above());
    }
}
