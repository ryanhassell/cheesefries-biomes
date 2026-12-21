package org.realisticworldgen.fabric;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.BoulderBody.Voxels;
import org.realisticworldgen.planet.Ecoregions.Zone;
import org.realisticworldgen.planet.LandBoulderRock;
import org.realisticworldgen.planet.LandBoulders.Body;
import org.realisticworldgen.planet.LandBoulders.Kind;

import static org.junit.jupiter.api.Assertions.*;

class BoulderLichenTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    static Body body(long seed, int width) {
        return new Body(seed, 0, Kind.ERRATIC, 0, 8, width, seed, 0, -8, 0, 7, 15);
    }

    @Test void climateAndWidth() {
        int forest = 0, open = 0, dry = 0;
        for (int i = 0; i < 1024; i++) {
            Body b = body(i, 8);
            if (BoulderLichen.eligible(b, Zone.COOL_FOREST)) forest++;
            if (BoulderLichen.eligible(b, Zone.COOL_PLAINS)) open++;
            if (BoulderLichen.eligible(b, Zone.HOT_DESERT)) dry++;
            assertFalse(BoulderLichen.eligible(b, Zone.WATER));
            assertFalse(BoulderLichen.eligible(body(i, 2), Zone.COOL_FOREST));
        }
        assertTrue(forest > 409 && forest < 615);
        assertTrue(open > 225 && open < 390);
        assertTrue(dry > 40 && dry < 125);
    }

    static class Chunk implements LandBoulderBlocks.Store {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        int minX;
        public BlockState get(int x, int y, int z) {
            assertTrue(x >= minX && x < minX + 16 && z >= 0 && z < 16, "cross-chunk read");
            return blocks.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
        public void set(int x, int y, int z, BlockState state) {
            assertTrue(get(x, y, z).is(Blocks.AIR));
            assertTrue(state.is(Blocks.GLOW_LICHEN));
            assertFalse(state.getValue(BlockStateProperties.WATERLOGGED));
            assertEquals(7, state.getLightEmission());
            var faces = MultifaceBlock.availableFaces(state);
            assertEquals(1, faces.size());
            Direction d = faces.iterator().next();
            assertTrue(d == Direction.WEST || d == Direction.SOUTH);
            assertTrue(get(x + d.getStepX(), y, z + d.getStepZ()).is(Blocks.GRANITE));
            blocks.put(new BlockPos(x, y, z), state);
        }
        void run(BoulderLichen plan, int first) {
            minX = first;
            plan.finish(this, minX, 0, -58, 319);
            minX = first == 0 ? -16 : 0;
            plan.finish(this, minX, 0, -58, 319);
        }
    }

    @Test void bothChunkOrdersAndClippedSupports() {
        int decorated = 0, across = 0;
        for (int seed = 0; seed < 64; seed++) {
            Body b = body(seed, 9);
            if (!BoulderLichen.eligible(b, Zone.COOL_FOREST)) continue;
            Voxels shape = Voxels.of(LandBoulderRock.formOf(b));
            var plan = new BoulderLichen();
            var rock = Blocks.GRANITE.defaultBlockState();
            plan.plan(b, shape, 70, rock);
            var forward = new Chunk();
            int sides = 0;
            for (int[] v : shape.shellCells()) {
                forward.blocks.put(new BlockPos(v[0], 70 + v[1], 8 + v[2]), rock);
                for (Direction out : Direction.Plane.HORIZONTAL) {
                    if (!shape.contains(v[0] + out.getStepX(), v[1], v[2] + out.getStepZ())) sides++;
                }
            }
            var before = Map.copyOf(forward.blocks);
            var reverse = new Chunk();
            reverse.blocks.putAll(before);
            forward.run(plan, -16);
            reverse.run(plan, 0);
            assertEquals(forward.blocks, reverse.blocks);
            int count = forward.blocks.size() - before.size();
            assertTrue(count <= 14 && count * 100 <= sides * 8);
            if (count == 0) continue;
            decorated++;
            // Two plans for a shared face. The lower body id wins even when submitted last.
            var twin = new Body(-1, 0, b.kind(), b.x(), b.z(), b.width(), b.seed(), b.t(),
                    b.minX(), b.minZ(), b.maxX(), b.maxZ());
            for (boolean lowerFirst : new boolean[]{false, true}) {
                var overlap = new BoulderLichen();
                if (lowerFirst) overlap.plan(twin, shape, 70, rock);
                overlap.plan(b, shape, 70, Blocks.DIORITE.defaultBlockState());
                if (!lowerFirst) overlap.plan(twin, shape, 70, rock);
                var replay = new Chunk();
                replay.blocks.putAll(before);
                replay.run(overlap, 0);
                assertEquals(forward.blocks, replay.blocks);
            }
            var retry = new Chunk();
            retry.blocks.putAll(before);
            boolean east = false, west = false;
            for (var entry : forward.blocks.entrySet()) {
                if (entry.getValue() == rock) continue;
                BlockPos p = entry.getKey();
                if (p.getX() < 0) west = true; else east = true;
                assertFalse(shape.contains(p.getX(), p.getY() - 71, p.getZ() - 8));
                retry.blocks.put(p, Blocks.WATER.defaultBlockState());
            }
            if (east && west) across++;
            var protectedCells = Map.copyOf(retry.blocks);
            retry.run(plan, 0);
            assertEquals(protectedCells, retry.blocks);
            retry.blocks.clear();
            retry.run(plan, -16);
            assertTrue(retry.blocks.isEmpty());
            before.keySet().forEach(p -> retry.blocks.put(p, Blocks.DIORITE.defaultBlockState()));
            retry.run(plan, 0);
            assertEquals(before.size(), retry.blocks.size());
            retry.blocks.clear();
            retry.blocks.putAll(before);
            retry.minX = 0;
            plan.finish(retry, 0, 0, 120, 319);
            assertEquals(before, retry.blocks);
            forward.run(plan, 0);
            assertEquals(reverse.blocks, forward.blocks);
        }
        assertTrue(decorated >= 16 && across > 0);
    }
}
