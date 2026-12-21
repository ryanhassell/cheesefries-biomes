package org.realisticworldgen.fabric;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.bird.BirdBurrowBlock.Bank;
import org.realisticworldgen.fabric.bird.BirdEggs.Species;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.NestSites.Terrain;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.BoulderBody.Voxels;
import org.realisticworldgen.planet.LandBoulderRock;
import org.realisticworldgen.planet.LandBoulders;
import org.realisticworldgen.planet.PlanetModel;

/** LB-7b. A ptarmigan can build a scrape on an exposed boulder top in its own range.
 * No prebuilt clutches. The bird still has to find, claim, build and tend the nest. */
public final class PtarmiganScrapes {
    private PtarmiganScrapes() {}

    public static Terrain forSearch(Terrain terrain, NestSites.Finder finder, Species species, BlockPos from) {
        if (!applies(finder, species) || !(terrain instanceof NestSites.LevelTerrain live)
                || !(live.level() instanceof LevelAccessor level)) return terrain;
        PlanetModel model = MobSpawns.planet(level);
        if (model == null) return terrain;
        var tops = new Tops(model, from);
        return new Scrapes(terrain, p -> level.getBlockState(p.above()).isAir() && tops.test(p));
    }

    static boolean applies(NestSites.Finder finder, Species species) {
        return species == Species.PTARMIGAN && finder == NestSites.Finder.GROUND;
    }

    // Resolve at most once per search, only after the bird has found exposed rock.
    private static final class Tops implements Predicate<BlockPos> {
        private final PlanetModel model;
        private final BlockPos from;
        private List<LandBoulders.Site> sites;

        Tops(PlanetModel model, BlockPos from) {
            this.model = model;
            this.from = from;
        }

        public boolean test(BlockPos p) {
            if (sites == null) {
                int r = NestSites.REACH + 2; // NestSites.gather also scans two blocks around each anchor
                sites = LandBoulders.of(model).near(from.getX() - r, from.getZ() - r, from.getX() + r, from.getZ() + r);
            }
            int x = p.getX(), z = p.getZ();
            for (var site : sites) for (var body : site.bodies()) {
                if (!body.meets(x, z, x, z)) continue;
                int foot = model.column(body.x(), body.z()).top(model.config.seaLevel());
                if (onTop(body, foot, p)) return MobSpawns.ptarmiganColumn(model, x, z);
            }
            return false;
        }
    }

    static boolean onTop(LandBoulders.Body body, int foot, BlockPos p) {
        if (p.getY() < foot) return false;
        var shape = Voxels.of(LandBoulderRock.formOf(body));
        return shape.highest(p.getX() - body.x(), p.getZ() - body.z()) == p.getY() - foot;
    }

    // The finder also checks air, water and a sturdy floor. Keep all its existing ground.
    record Scrapes(Terrain base, Predicate<BlockPos> boulder) implements Terrain {
        public boolean ground(BlockPos p) {
            return base.ground(p) || (base.stone(p) && base.sky(p.above()) && boulder.test(p));
        }

        public boolean loaded(BlockPos p) { return base.loaded(p); }
        public boolean air(BlockPos p) { return base.air(p); }
        public boolean solid(BlockPos p) { return base.solid(p); }
        public boolean water(BlockPos p) { return base.water(p); }
        public boolean stone(BlockPos p) { return base.stone(p); }
        public boolean flat(BlockPos p) { return base.flat(p); }
        public boolean dark(BlockPos p) { return base.dark(p); }
        public boolean sky(BlockPos p) { return base.sky(p); }
        public boolean hollowVacant(BlockPos p) { return base.hollowVacant(p); }
        public boolean bloomNear(BlockPos p) { return base.bloomNear(p); }
        public Bank earth(BlockPos p) { return base.earth(p); }
        public double topY(BlockPos p) { return base.topY(p); }
        public boolean openAt(double x, double y, double z) { return base.openAt(x, y, z); }
    }
}
