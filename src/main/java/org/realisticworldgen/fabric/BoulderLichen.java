package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.planet.BoulderBody.Voxels;
import org.realisticworldgen.planet.Ecoregions.Zone;
import org.realisticworldgen.planet.LandBoulders.Body;
import org.realisticworldgen.planet.Noise;

/** LB-7a. One short-lived plan per boulder pass. No level RNG or neighbour reads. */
public final class BoulderLichen {
    private static final long SALT = 0x5e24d158bca19f37L;
    private record Face(BlockPos cell, Direction support) {}
    private record Patch(long id, Direction support, BlockState rock) {}
    private final TreeMap<BlockPos, Patch> cells = new TreeMap<>();

    public static boolean eligible(Body body, Zone zone) {
        if (body.width() < 3) return false;
        // Match the existing LandBoulderRock dry set, including the polar band.
        boolean dry = (zone.lattice() && zone.band == 0) || zone == Zone.WARM_DESERT
                || zone == Zone.HOT_DESERT || zone == Zone.BADLANDS;
        double chance = zone.forest() ? .50 : dry ? .08 : zone.lattice() ? .30 : 0;
        return Noise.unit(body.seed() ^ SALT) < chance;
    }

    // Grow on the whole body before clipping. Only count horizontal faces above the foot.
    public void plan(Body body, Voxels shape, int foot, BlockState rock) {
        List<Face> candidates = new ArrayList<>();
        int sides = 0;
        for (int[] v : shape.shellCells()) {
            for (Direction out : Direction.Plane.HORIZONTAL) {
                int i = v[0] + out.getStepX(), j = v[1], k = v[2] + out.getStepZ();
                if (shape.contains(i, j, k)) continue;
                sides++;
                if (out != Direction.NORTH && out != Direction.EAST) continue;
                if (shape.contains(i, j - 1, k)) continue; // no lichen on top of another step
                candidates.add(new Face(new BlockPos(body.x() + i, foot + j, body.z() + k), out.getOpposite()));
            }
        }
        int left = Math.min(14, sides * 8 / 100);
        if (left < 2) return;
        Random random = new Random(Noise.mix(body.seed() + SALT));
        Collections.shuffle(candidates, random);
        int patches = 1 + random.nextInt(3);
        // Local to this body, so overlaps with a neighbouring body cannot reroll the pattern at a seam.
        List<BlockPos> used = new ArrayList<>(left);
        for (Face seed : candidates) {
            if (left < 2 || patches == 0) break;
            if (used.contains(seed.cell)) continue;
            int limit = Math.min(left, 2 + random.nextInt(6));
            List<BlockPos> patch = new ArrayList<>(limit);
            patch.add(seed.cell);
            for (int n = 0; n < patch.size() && patch.size() < limit; n++) {
                for (Face next : candidates) {
                    if (next.support == seed.support && next.cell.distManhattan(patch.get(n)) == 1
                            && !used.contains(next.cell) && !patch.contains(next.cell)) {
                        patch.add(next.cell);
                        if (patch.size() == limit) break;
                    }
                }
            }
            if (patch.size() < 2) continue;
            Patch value = new Patch(body.id(), seed.support, rock);
            for (BlockPos cell : patch) cells.merge(cell, value, (a, b) -> a.id <= b.id ? a : b);
            used.addAll(patch);
            left -= patch.size();
            patches--;
        }
    }

    // The Store interface is package-private in Worldgen. As with its moss tops, recheck the
    // actual rock after clipped columns, blocked placements and moss substitutions.
    public void finish(Object store, int minX, int minZ, int minY, int maxY) {
        LandBoulderBlocks.Store blocks = (LandBoulderBlocks.Store) store;
        cells.forEach((pos, patch) -> {
            BlockPos support = pos.relative(patch.support);
            int y = pos.getY();
            if (y < minY || y > maxY - 2 || !inside(pos, minX, minZ) || !inside(support, minX, minZ)) return;
            if (blocks.get(support.getX(), y, support.getZ()) != patch.rock
                    || !blocks.get(pos.getX(), y, pos.getZ()).is(Blocks.AIR)) return;
            blocks.set(pos.getX(), y, pos.getZ(), Blocks.GLOW_LICHEN.defaultBlockState()
                    .setValue(MultifaceBlock.getFaceProperty(patch.support), true));
        });
    }

    private static boolean inside(BlockPos pos, int x, int z) {
        return pos.getX() >= x && pos.getX() < x + 16 && pos.getZ() >= z && pos.getZ() < z + 16;
    }
}
