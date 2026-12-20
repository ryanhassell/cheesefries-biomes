package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.fabric.WindCombedGrassBlock.Heading;
import org.realisticworldgen.planet.GaleSteppe;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.SubBiomes;

/** Rock shelter complements the earlier sand-rim bushes. Never replace the combed grass. */
public final class SteppeLeeBush {
    private static final Identifier STEPPE = Identifier.parse("realistic_worldgen:gale_steppe");

    private SteppeLeeBush() {}

    public static void place(WorldGenLevel level, ChunkAccess chunk, PlanetModel model, List<BoundingBox> boxes) {
        var pos = chunk.getPos();
        int cx = pos.getMinBlockX() + 8, cz = pos.getMinBlockZ() + 8;
        int top = Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, cx, cz);
        if (top < chunk.getMinY() || !chunk.getBiome(cx, top, cz).is(STEPPE)) return;
        var gale = GaleSteppe.of(model);
        scatter(level, chunk, model.seed, boxes, (x, z) ->
                Heading.ofWindHeading(GaleSteppe.headingOf(gale.headingIndex(x + .5, z + .5))));
    }

    interface Wind {
        Heading at(int x, int z);
    }

    static void scatter(WorldGenLevel level, ChunkAccess chunk, long seed, List<BoundingBox> boxes, Wind wind) {
        var pos = chunk.getPos();
        // One draw per interior row (~7% per exposed tile), capped at one bush per chunk.
        // The one-block margin keeps even diagonal shelter checks in this chunk.
        for (int row = 1; row <= 14; row++) {
            int z = pos.getMinBlockZ() + row;
            int x = pos.getMinBlockX() + 1 + (int) (14 * SubBiomes.roll(seed, pos.x(), z, 0x6A1E5EEDL));
            int y = Heights.free(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
            if (y <= chunk.getMinY() + 1 || y >= chunk.getMaxY()
                    || !chunk.getBiome(x, y - 1, z).is(STEPPE) || !chunk.getBiome(x, y, z).is(STEPPE)) continue;
            var p = new BlockPos(x, y, z);
            if (!soil(level.getBlockState(p.below())) || !level.getBlockState(p).is(Blocks.AIR)
                    || !level.getBlockState(p.above()).isAir() || level.getBlockState(p.below(2)).isAir()) continue;
            var heading = wind.at(x, z);
            int rx = x - heading.dx, rz = z - heading.dz;
            if (!chunk.getBiome(rx, y, rz).is(STEPPE) || protectedSite(boxes, x, z, rx, rz)) continue;
            var rock = new BlockPos(rx, y, rz);
            if (!level.getBlockState(rock).is(BlockTags.BASE_STONE_OVERWORLD)
                    || Heights.top(chunk, Heightmap.Types.OCEAN_FLOOR, rx, rz) > y + 2) continue;
            var seat = level.getBlockState(rock.below());
            if (!soil(seat) && !seat.is(BlockTags.BASE_STONE_OVERWORLD)) continue;
            var bush = Blocks.BUSH.defaultBlockState();
            if (level.ensureCanWrite(p) && bush.canSurvive(level, p)
                    && level.setBlock(p, bush, Block.UPDATE_CLIENTS)) return;
        }
    }

    private static boolean protectedSite(List<BoundingBox> boxes, int x, int z, int rx, int rz) {
        for (var box : boxes) {
            if (box.intersects(x, z, x, z) || box.intersects(rx, rz, rx, rz)) return true;
        }
        return false;
    }

    private static boolean soil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT);
    }
}
