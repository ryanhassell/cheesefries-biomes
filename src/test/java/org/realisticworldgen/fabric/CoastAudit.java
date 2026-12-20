package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.BioBays;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Sands;
import org.realisticworldgen.planet.Sediment;
import org.realisticworldgen.planet.Shores;

/** Inspect model sites and seeded biome gates. Placed blocks require a separate server test. */
final class CoastAudit {
    private static final String BAY = "realistic_worldgen:bioluminescent_bay";
    private static final List<Sands.Kind> BEACHES = List.of(Sands.Kind.OLIVINE, Sands.Kind.QUARTZ, Sands.Kind.PEBBLE);

    static void run(PlanetModel model, BiomeSurvey.Lookup lookup) {
        boolean detailed = model.config.side() == 16384;
        System.out.printf("COAST seed=%d side=%d%n", model.seed, model.config.side());
        var bays = BioBays.of(model);
        var all = bays.all();
        System.out.printf("BAYS cells=%d clusters=%d sites=%d rejected=%s%n",
                bays.candidateCells(), bays.clusterCount(), all.size(), bays.rejections());
        var query = new PlanetSites.Query(model, 0, 0, PlanetSites.wholePlanet(model), Integer.MAX_VALUE, Long.MAX_VALUE);
        var names = new ArrayList<>(List.of("bioluminescent_bay"));
        BEACHES.forEach(kind -> names.add(PlanetSites.beachId(kind)));
        var results = new HashMap<String, PlanetSites.Result>();
        for (var name : names) {
            var result = PlanetSites.kind(name).search().find(query);
            results.put(name, result);
            System.out.printf("LOCATE %s hits=%d candidates=%d examined=%d complete=%s%n",
                    name, result.hits().size(), result.candidates(), result.examined(), result.complete());
            if (!result.complete()) throw new AssertionError("Incomplete search");
            for (var hit : result.hits()) {
                var site = hit.site();
                System.out.printf("SITE %s %d %d %d%n", name, site.x(), site.y(), site.z());
            }
        }
        var sands = Sands.of(model);
        int points = 0, cone = 0, basalt = 0, olivine = 0;
        double maxCone = 0;
        int sea = model.config.seaLevel();
        for (int cell = 0; cell < model.grid.count; cell++) {
            if (!coastal(model, cell)) continue;
            for (var pos : PlanetSites.lattice(model, cell)) {
                var supply = sands.supply(pos[0], pos[1]);
                points++;
                if (supply.cone() > Sands.CONE_BAR) cone++;
                if (supply.basalt() > Sands.BASALT_BAR) basalt++;
                if (Sands.choose(supply, model.seed, pos[0], pos[1], 0) == Sands.Kind.OLIVINE) olivine++;
                maxCone = Math.max(maxCone, supply.cone());
            }
        }
        System.out.printf("SUPPLY points=%d basalt=%d cone=%d maxCone=%.5f olivine=%d%n",
                points, basalt, cone, maxCone, olivine);
        for (var bay : all) {
            System.out.printf("POOL x=%.1f z=%.1f area=%.1f depth=%.2f bounds=%d %d %d %d%n", bay.x, bay.z, bay.area,
                    bay.meanDepth, bay.minX(), bay.minZ(), bay.maxX(), bay.maxZ());
            if (detailed) water(model, lookup, bay);
        }
        if (!detailed) return;
        for (var kind : BEACHES) {
            var result = results.get(PlanetSites.beachId(kind));
            if (result.hits().isEmpty() && result.candidates() > 0 && kind != Sands.Kind.PEBBLE) {
                dense(model, lookup, kind, result.candidates());
            }
            for (var hit : result.hits()) {
                var site = hit.site();
                int x = site.x(), z = site.z();
                var c = model.column(x, z);
                var p = new BlockPos(x, c.top(sea), z);
                boolean shore = GroundCover.sedimented(sea, c.height(), c.water(), lookup.manager().getBiome(p));
                var choice = GroundCover.sand(sands, sea, x, z, c);
                System.out.printf("COVER %s %d %d %d raw=%s block=%s above=%s sediment=%s kind=%s%n",
                        kind, x, p.getY(), z, lookup.raw(p), lookup.block(p), lookup.block(p.above()), shore, choice);
            }
        }
    }

    // Revisit each column inside cells that the release locator examined but did not resolve.
    private static void dense(PlanetModel model, BiomeSurvey.Lookup lookup, Sands.Kind kind, int expected) {
        var sands = Sands.of(model);
        int sea = model.config.seaLevel();
        int cells = 0, chosen = 0, dryBand = 0, beach = 0, sandy = 0, eligible = 0, covered = 0;
        var sedimentCounts = new EnumMap<Sediment, Integer>(Sediment.class);
        int half = (int) model.config.cellWidth() / 2;
        for (int cell = 0; cell < model.grid.count; cell++) {
            if (!coastal(model, cell)) continue;
            var center = PlanetSites.cellCentre(model, cell);
            int cx = (int) Math.floor(center[0]), cz = (int) Math.floor(center[1]);
            var supply = sands.supply(cx, cz);
            // Same coarse tolerances as PlanetSites.beachGate, checked against its reported candidate count.
            boolean selected = switch (kind) {
                case OLIVINE -> supply.basalt() > Sands.BASALT_BAR - .25 && supply.cone() > Sands.CONE_BAR - .25;
                case QUARTZ -> supply.quartz() > Sands.QUARTZ_BAR - .25;
                default -> throw new IllegalArgumentException(kind.name());
            };
            if (!selected) continue;
            cells++;
            boolean firstShore = true;
            for (int x = cx - half; x < cx + half; x++) {
                for (int z = cz - half; z < cz + half; z++) {
                    if (sands.at(x, z, 0) != kind) continue;
                    chosen++;
                    var c = model.column(x, z);
                    if (Double.isFinite(c.water()) || c.height() <= sea || c.height() > sea + 4) continue;
                    dryBand++;
                    var shore = Shores.at(model, x, z, c);
                    if (shore != Shores.Kind.BEACH && shore != Shores.Kind.SNOWY_BEACH) continue;
                    beach++;
                    var sediment = Shores.sediment(model, x, z, c);
                    sedimentCounts.merge(sediment, 1, Integer::sum);
                    if (firstShore) {
                        System.out.printf("SHORE %s %d %d %d sediment=%s%n", kind, x, c.top(sea), z, sediment);
                        firstShore = false;
                    }
                    if (sediment != Sediment.SAND && sediment != Sediment.CARBONATE) continue;
                    sandy++;
                    if (GroundCover.sand(sands, sea, x, z, c) != kind) continue;
                    eligible++;
                    var p = new BlockPos(x, c.top(sea), z);
                    if (!GroundCover.sedimented(sea, c.height(), c.water(), lookup.manager().getBiome(p))) continue;
                    covered++;
                    if (covered <= 3) System.out.printf("MISSED %s %d %d %d biome=%s%n",
                            kind, x, p.getY(), z, lookup.block(p));
                }
            }
        }
        if (cells != expected) throw new AssertionError("Candidate cells " + cells + " != " + expected);
        System.out.printf("DENSE %s cells=%d chosen=%d dryBand=%d beach=%d sandy=%d eligible=%d sedimented=%d types=%s%n",
                kind, cells, chosen, dryBand, beach, sandy, eligible, covered, sedimentCounts);
    }

    private static boolean coastal(PlanetModel model, int cell) {
        boolean wet = false, dry = false;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            if (model.height(model.grid.neighbor(cell, i, j)) <= model.config.seaLevel()) wet = true;
            else dry = true;
        }
        return wet && dry;
    }

    private static void water(PlanetModel model, BiomeSurvey.Lookup lookup, BioBays.Bay bay) {
        int sea = model.config.seaLevel();
        boolean printed = false;
        int wet = 0, raw = 0, seeded = 0, match = 0, jelly = 0, comb = 0, stock = 0;
        var bays = BioBays.of(model);
        for (int x = bay.minX(); x <= bay.maxX(); x++) for (int z = bay.minZ(); z <= bay.maxZ(); z++) {
            if (bays.bayAt(x, z) != bay) continue;
            var c = model.column(x, z);
            if (!bays.water(c, x, z) || c.top(sea) >= sea) continue;
            wet++;
            var p = new BlockPos(x, sea, z);
            if (BAY.equals(lookup.raw(p))) raw++;
            boolean block = BAY.equals(lookup.block(p));
            if (block) seeded++;
            if (block && (x & 15) == 8 && (z & 15) == 8) match++;
            boolean fauna = MobSpawns.bioBayColumn(model, x, z);
            if (fauna) stock++;
            if (fauna && block && sea - c.top(sea) >= 2) comb++;
            for (int y = sea - 1; y > c.top(sea) && y >= sea - 13; y--) {
                if (!BAY.equals(lookup.block(p.atY(y)))) continue;
                if (block && fauna && !printed) {
                    System.out.printf("WATER %d %d %d bed=%d%n", x, y, z, c.top(sea));
                    printed = true;
                }
                jelly++;
                break;
            }
        }
        System.out.printf("ACCESS wet=%d raw=%d seeded=%d step16=%d jelly=%d stock=%d comb=%d%n",
                wet, raw, seeded, match, jelly, stock, comb);
    }
}
