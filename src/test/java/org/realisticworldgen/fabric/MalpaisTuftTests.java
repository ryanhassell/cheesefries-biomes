package org.realisticworldgen.fabric;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.wood.Wood;
import org.realisticworldgen.planet.Volcanoes;

import static org.junit.jupiter.api.Assertions.*;

class MalpaisTuftTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    static Volcanoes.Succession flow(double age, double wet, Volcanoes.Cover cover) {
        var ground = new Volcanoes.Ground(cover, cover, 4, 0, age, 1);
        return new Volcanoes.Succession(null, Volcanoes.Part.FIELD, age, ground, wet, 0);
    }

    static final class Patch implements DecoGround, VolcanoDecoration.Site {
        final int minX;
        final long seed;
        final Map<BlockPos, BlockState> cells = new HashMap<>();
        Volcanoes.Succession flow = flow(.7, .25, Volcanoes.Cover.PAHOEHOE);
        boolean boxed, wet, noSupport, blocked;
        BlockPos tuft;

        Patch(long seed, int minX) {
            this.seed = seed;
            this.minX = minX;
        }
        public long seed() { return seed; }
        public Volcanoes.Succession at(int x, int z) { return flow; }
        public Wood wood(int x, int z) { return Wood.OAK; }
        public boolean forest(int x, int z) { return false; }
        public int minY() { return -64; }
        public int maxY() { return 319; }
        public boolean inside(int x, int z) { return x >= minX && x < minX + 16 && z >= 0 && z < 16; }
        public int floor(int x, int z) { return 80; }
        public int top(int x, int z) {
            for (int y = 82; y > 80; y--) if (!get(x, y, z).isAir()) return y;
            return 80;
        }
        public boolean boxed(int x, int y, int z) { return boxed; }
        public boolean canopied(int x, int z) { return false; }
        public boolean wetOrFrozen(int x, int y, int z) { return wet; }
        public BlockState get(int x, int y, int z) {
            assertTrue(inside(x, z), "read over seam");
            if (blocked && y == 81) return Blocks.CHEST.defaultBlockState();
            if (noSupport && y == 79) return Blocks.AIR.defaultBlockState();
            return cells.getOrDefault(new BlockPos(x, y, z), y <= 80
                    ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        public void set(int x, int y, int z, BlockState state) {
            assertTrue(inside(x, z));
            if (state.is(Blocks.SHORT_DRY_GRASS)) {
                assertNull(tuft);
                assertTrue(get(x, y, z).is(Blocks.AIR));
                assertTrue(get(x, y - 1, z).is(Blocks.COARSE_DIRT));
                tuft = new BlockPos(x, y, z);
            }
            cells.put(new BlockPos(x, y, z), state);
        }
        void scatter() {
            MalpaisTufts.scatter(this, this, minX, 0, (x, y, z) -> true, (pos, grass) -> true);
        }
    }

    @Test void weatheringWindowAndClimate() {
        assertTrue(MalpaisTufts.dryFlow(flow(.60, .34, Volcanoes.Cover.AA)));
        assertTrue(MalpaisTufts.dryFlow(flow(.79, .30, Volcanoes.Cover.PAHOEHOE)));
        assertFalse(MalpaisTufts.dryFlow(flow(.59, .30, Volcanoes.Cover.AA)));
        assertFalse(MalpaisTufts.dryFlow(flow(.80, .30, Volcanoes.Cover.AA)));
        assertFalse(MalpaisTufts.dryFlow(flow(.70, .35, Volcanoes.Cover.AA)));
        assertFalse(MalpaisTufts.dryFlow(flow(.70, .30, Volcanoes.Cover.ANDESITE)));
        assertFalse(MalpaisTufts.dryFlow(null));
    }

    @Test void dryGrassAcrossTheBiomeEdgeDoesNotSuppressTheFlow() {
        var g = new Patch(847, -16);
        // Seed 847 in chunk (-1, 0) samples these columns on rows 1, 8 and 11.
        var existing = new BlockPos(-10, 81, 1);
        var target = new BlockPos(-13, 81, 8);
        var spare = new BlockPos(-8, 81, 11);
        for (var p : new BlockPos[]{existing, target, spare})
            g.set(p.getX(), 80, p.getZ(), Blocks.COARSE_DIRT.defaultBlockState());
        g.cells.put(existing, Blocks.SHORT_DRY_GRASS.defaultBlockState());

        g.scatter(); // Same habitat throughout, so the first tuft still counts.
        assertNull(g.tuft);
        MalpaisTufts.Habitat flow = (x, y, z) -> z >= 6;
        MalpaisTufts.scatter(g, g, -16, 0, flow, (p, grass) -> true);
        assertEquals(target, g.tuft);
        MalpaisTufts.scatter(g, g, -16, 0, flow, (p, grass) -> true);
        assertTrue(g.cells.get(existing).is(Blocks.SHORT_DRY_GRASS));
        assertTrue(g.get(spare.getX(), 81, spare.getZ()).isAir());
    }

    @Test void emptySoilAtBasaltMarginsOnly() {
        var g = new Patch(847, -16);
        for (int x = -15; x < -1; x++) for (int z = 1; z <= 14; z += 2)
            g.set(x, 80, z, Blocks.COARSE_DIRT.defaultBlockState());
        var before = Map.copyOf(g.cells);
        MalpaisTufts.scatter(g, g, -16, 0, (x, y, z) -> false, (p, s) -> true);
        MalpaisTufts.scatter(g, g, -16, 0, (x, y, z) -> y == 80, (p, s) -> true);
        MalpaisTufts.scatter(g, g, -16, 0, (x, y, z) -> z % 2 == 1 && x < -2 && x > -15, (p, s) -> true);
        MalpaisTufts.scatter(g, g, -16, 0, (x, y, z) -> true, (p, s) -> false);
        g.boxed = true;
        g.scatter();
        g.boxed = false;
        g.wet = true;
        g.scatter();
        g.wet = false;
        g.blocked = true;
        g.scatter();
        g.blocked = false;
        g.noSupport = true;
        g.scatter();
        g.noSupport = false;
        assertEquals(before, g.cells);
        g.scatter();
        assertNotNull(g.tuft);
        var completed = Map.copyOf(g.cells);
        g.scatter();
        assertEquals(completed, g.cells);
        assertEquals(before.size() + 1, g.cells.size());
    }
}
