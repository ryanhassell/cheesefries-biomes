package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.planet.SubBiomes;
import org.realisticworldgen.planet.Volcanoes;

/** SB-MP2. One tuft at most along the broken edge of an old, dry basalt flow's soil patch. */
public final class MalpaisTufts {
    private static final Identifier MALPAIS = Identifier.parse("realistic_worldgen:malpais");

    private MalpaisTufts() {}

    public static void place(Object ground, VolcanoDecoration.Site site, WorldGenLevel level, ChunkAccess chunk) {
        var origin = chunk.getPos();
        scatter((DecoGround) ground, site, origin.getMinBlockX(), origin.getMinBlockZ(),
                (x, y, z) -> chunk.getBiome(x, y, z).is(MALPAIS),
                (pos, grass) -> level.ensureCanWrite(pos) && grass.canSurvive(level, pos));
    }

    interface Habitat {
        boolean contains(int x, int y, int z);
    }

    interface Survival {
        boolean allows(BlockPos pos, BlockState grass);
    }

    static boolean dryFlow(Volcanoes.Succession s) {
        if (s == null || !s.bare() || s.wet() >= VolcanoColumn.DRY_MOISTURE) return false;
        var ground = s.ground();
        return (s.part() == Volcanoes.Part.FIELD || s.part() == Volcanoes.Part.LOBE)
                && Malpais.youngBasalt(ground) && ground.age() >= VolcanoDecoration.WOODLAND_FROM
                && ground.snow() == null && ground.chimney() == 0
                && (ground.strata() == null || ground.strata().lahar() == null);
    }

    private static boolean basalt(BlockState state) {
        return state.is(Blocks.BASALT) || state.is(Blocks.SMOOTH_BASALT);
    }

    static void scatter(DecoGround g, VolcanoDecoration.Site site, int minX, int minZ,
                        Habitat habitat, Survival survival) {
        // Sample only the interior. Check the final surface after the original plants have had first choice.
        for (int row = 1; row <= 14; row++) {
            int z = minZ + row;
            int x = minX + 1 + (int) (14 * SubBiomes.roll(site.seed(), minX >> 4, z, 0x4D505432L));
            int y = g.top(x, z);
            if (y < g.minY() + 2 || y + 3 >= g.maxY()) continue;
            var floor = g.get(x, y, z);
            // Only a tuft rooted in this habitat can consume its one placement.
            if (floor.is(Blocks.SHORT_DRY_GRASS) && habitat.contains(x, y, z)
                    && habitat.contains(x, y - 1, z)) return;
            if (!floor.is(Blocks.COARSE_DIRT)
                    || !basalt(g.get(x, y - 1, z)) || !g.get(x, y + 1, z).is(Blocks.AIR)
                    || !g.get(x, y + 2, z).is(Blocks.AIR) || g.boxed(x, y, z) || g.boxed(x, y + 1, z)
                    || !habitat.contains(x, y, z) || !habitat.contains(x, y + 1, z)) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int sx = x + side.getStepX(), sz = z + side.getStepZ();
                if (!basalt(g.get(sx, y, sz)) || g.boxed(sx, y, sz) || !habitat.contains(sx, y, sz)) continue;
                if (!dryFlow(site.at(x, z)) || wetEdge(g, x, y + 1, z)) break;
                var grass = Blocks.SHORT_DRY_GRASS.defaultBlockState();
                if (!survival.allows(new BlockPos(x, y + 1, z), grass)) break;
                g.set(x, y + 1, z, grass);
                return;
            }
        }
    }

    // A dry plant cannot share a face with water or its seasonally frozen surface.
    private static boolean wetEdge(DecoGround g, int x, int y, int z) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (g.wetOrFrozen(x + side.getStepX(), y, z + side.getStepZ())) return true;
        }
        return false;
    }
}
