package org.realisticworldgen.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdBurrowBlock.Bank;
import org.realisticworldgen.fabric.bird.BirdEggs.Species;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.NestSites.Finder;
import org.realisticworldgen.planet.BoulderBody.Voxels;
import org.realisticworldgen.planet.LandBoulderRock;
import org.realisticworldgen.planet.LandBoulders.Body;
import org.realisticworldgen.planet.LandBoulders.Kind;

import static org.junit.jupiter.api.Assertions.*;

class PtarmiganScrapeTests {
    private static final int FOOT = 71;

    static final class Shelf implements NestSites.Terrain {
        final BlockPos support;
        boolean ground, wet, covered, blocked, missing, weak, unloaded;

        Shelf(BlockPos support) { this.support = support; }
        public boolean loaded(BlockPos p) { return !unloaded && p.equals(support.above()); }
        public boolean air(BlockPos p) { return !blocked && p.equals(support.above()); }
        public boolean solid(BlockPos p) { return !weak && p.equals(support); }
        public boolean water(BlockPos p) { return wet; }
        public boolean stone(BlockPos p) { return !missing && p.equals(support); }
        public boolean ground(BlockPos p) { return ground && p.equals(support); }
        public boolean sky(BlockPos p) { return !covered; }
        public boolean flat(BlockPos p) { return false; }
        public boolean dark(BlockPos p) { return false; }
        public boolean hollowVacant(BlockPos p) { return false; }
        public Bank earth(BlockPos p) { return null; }
        public double topY(BlockPos p) { return p.getY() + 1; }
        public boolean openAt(double x, double y, double z) { return false; }
    }

    static NestSites.Found find(NestSites.Terrain terrain, BlockPos from, boolean free) {
        return NestSites.find(terrain, Finder.GROUND, Species.PTARMIGAN, from,
                RandomSource.create(847), List.of(), p -> free);
    }

    @Test void onlyThePtarmiganGroundFinder() {
        for (var species : Species.values()) for (var finder : Finder.values()) {
            assertEquals(finder == Finder.GROUND && species == Species.PTARMIGAN,
                    PtarmiganScrapes.applies(finder, species));
        }
    }

    @Test void exposedRockAtTheModelledTopOnly() {
        for (long seed : new long[]{847, 99, 42, 123}) {
            Body body = new Body(seed, 0, Kind.ERRATIC, -16, 15, 9, seed, 0, -23, 8, -9, 22);
            Voxels shape = Voxels.of(LandBoulderRock.formOf(body));
            int[] top = shape.footprint()[0];
            BlockPos p = new BlockPos(body.x() + top[0], FOOT + shape.highest(top[0], top[1]), body.z() + top[1]);
            var shelf = new Shelf(p);
            var sites = new PtarmiganScrapes.Scrapes(shelf, at -> PtarmiganScrapes.onTop(body, FOOT, at));
            assertFalse(PtarmiganScrapes.onTop(body, FOOT, p.below()));
            assertFalse(PtarmiganScrapes.onTop(body, FOOT, p.above()));
            assertFalse(PtarmiganScrapes.onTop(body, FOOT, p.east(32)));
            assertNull(find(shelf, p, true));
            assertEquals(p.above(), find(sites, p, true).pos());
            assertNull(find(sites, p, false));
            assertNull(find(new PtarmiganScrapes.Scrapes(shelf, at -> false), p, true));
            shelf.wet = true;
            assertNull(find(sites, p, true));
            shelf.wet = false;
            shelf.covered = true;
            assertNull(find(sites, p, true));
            shelf.covered = false;
            shelf.blocked = true;
            assertNull(find(sites, p, true));
            shelf.blocked = false;
            shelf.weak = true;
            assertNull(find(sites, p, true));
            shelf.weak = false;
            shelf.unloaded = true;
            assertNull(find(sites, p, true));
            shelf.unloaded = false;
            shelf.missing = true;
            assertNull(find(sites, p, true));
            shelf.ground = true;
            assertEquals(find(shelf, p, true), find(sites, p, true));
        }
    }
}
