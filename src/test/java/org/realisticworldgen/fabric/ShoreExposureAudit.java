package org.realisticworldgen.fabric;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.realisticworldgen.planet.Coasts;
import org.realisticworldgen.planet.Fumaroles;
import org.realisticworldgen.planet.GaleSteppe;
import org.realisticworldgen.planet.IceShelves;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Shores;

/** MB-158. surveyBiomes --args="<Biomes jar> small 847 shore 260".
 * Compare the paired preset to the same source without Gale Steppe. Rooting is a soil
 * proxy on modeled terrain, not a count of generated trees or final surface blocks. */
final class ShoreExposureAudit {
    static JsonObject withoutSteppe(JsonObject preset) {
        var copy = preset.deepCopy();
        var source = copy.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                .getAsJsonObject("generator").getAsJsonObject("biome_source");
        if (source.remove("gale_steppe") == null) throw new IllegalArgumentException("Missing Gale Steppe binding");
        return copy;
    }

    private static BiomeSurvey.Lookup lookup(PlanetModel model, PlanetChunkGenerator generator, boolean enabled) {
        var source = (PlanetBiomeSource) generator.getBiomeSource();
        if (source.hasGaleSteppe() != enabled) throw new IllegalStateException("Unexpected Gale Steppe binding");
        source.bind(model);
        return BiomeSurvey.Lookup.create(model.seed, generator.getMinY(), generator.getGenDepth(),
                BiomeSurvey.workerResolver(source.createResolver(null)));
    }

    static void run(Path jar, String preset, long seed, int windows) throws IOException {
        if (windows <= 0) throw new IllegalArgumentException("Expected a positive window count");
        try (var fs = FileSystems.newFileSystem(jar)) {
            var survey = new BiomeSurvey(fs.getPath("/"));
            var json = BiomePackTests.read(fs.getPath("/resourcepacks/planet_presets/" + BiomePackTests.PRESETS + preset + ".json"));
            var generator = survey.decode(json);
            var control = survey.decode(withoutSteppe(json));
            var model = terrain(seed, generator.config, survey.encode(generator));
            System.out.printf("MB-158 preset=%s seed=%d side=%d requested=%d%n", preset, seed, model.config.side(), windows);
            new ShoreExposureAudit(model, lookup(model, generator, true), lookup(model, control, false)).measure(windows);
        }
    }

    // PlanetConfig alone omits the generator's saved terrain switches. Use the decoded
    // generator for both arms, including legacy false when a switch was absent.
    static PlanetModel terrain(long seed, PlanetConfig config, JsonObject generator) {
        var model = new PlanetModel(seed, config, ignored -> {},
                enabled(generator, "alpine_lake_beds"), enabled(generator, "coastal_karst"),
                enabled(generator, "tapered_sea_stacks"), enabled(generator, "raised_shores"));
        IceShelves.configureFront(model, enabled(generator, "bounded_ice_fronts"));
        return model;
    }

    private static boolean enabled(JsonObject generator, String field) {
        return generator.has(field) && generator.get(field).getAsBoolean();
    }

    private final PlanetModel model;
    private final int sea;
    private final BiomeSurvey.Lookup enabled, disabled;
    private final Band shore = new Band(), back = new Band();
    private final HashSet<Long> seen = new HashSet<>();

    private ShoreExposureAudit(PlanetModel model, BiomeSurvey.Lookup enabled, BiomeSurvey.Lookup disabled) {
        this.model = model;
        sea = model.config.seaLevel();
        this.enabled = enabled;
        this.disabled = disabled;
    }

    private static final class Band {
        int dry, beach, trees, bare, controlBare, changed, steppe;
        int treesOverSediment, controlTreesOverSediment;
        void report(String label) {
            System.out.printf("%s dry=%d shoreBiome=%d treeBearing=%d bareTreeBiome=%d controlBare=%d changed=%d steppe=%d%n",
                    label, dry, beach, trees, bare, controlBare, changed, steppe);
            System.out.printf("%s treesOverSediment=%d controlTreesOverSediment=%d%n",
                    label, treesOverSediment, controlTreesOverSediment);
        }
    }

    static String verdict(int shore, int bare, int back, int backBare) {
        if (shore < 20000 || back == 0) return "INCOMPLETE";
        return bare * 1000L > 15L * shore || backBare * 1000L > 30L * back ? "OVER_LIMIT" : "WITHIN_LIMIT";
    }

    private void measure(int requested) {
        var grid = model.grid;
        var cells = new ArrayList<Integer>();
        var gale = GaleSteppe.of(model);
        int strongest = -1;
        for (int i = 0; i < grid.count; i++) {
            if (model.height(i) > sea && model.coasts.kind(i) != Coasts.Kind.NONE) cells.add(i);
            if (gale.cellPotential(i) > GaleSteppe.BAR
                    && (strongest < 0 || gale.cellPotential(i) > gale.cellPotential(strongest))) strongest = i;
        }
        System.out.printf("coastalCells=%d steppePotentialCells=%d%n", cells.size(), gale.cells());
        // A separate positive control. A coarse candidate alone does not prove the named biome was resolved.
        boolean found = false;
        if (strongest >= 0) {
            var c = grid.block(grid.face(strongest), grid.x(strongest), grid.z(strongest));
            found = witness((int) Math.floor(c[0]), (int) Math.floor(c[1]));
        }
        if (!found) System.out.println("No positive control near strongest cell");
        Collections.shuffle(cells, new Random(model.seed));
        int windows = 0;
        for (int cell : cells) {
            var c = grid.block(grid.face(cell), grid.x(cell), grid.z(cell));
            if (window((int) Math.floor(c[0]), (int) Math.floor(c[1])) && ++windows == requested) break;
        }
        shore.report("shore");
        back.report("backshore");
        System.out.printf("windows=%d positiveControl=%s soilProxy=%s%n", windows, found,
                windows != requested || !found ? "INCOMPLETE" : verdict(shore.dry, shore.bare, back.dry, back.bare));
    }

    private boolean witness(int x, int z) {
        for (int ring = 0; ring <= 4; ring++) {
            for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                int bx = x + i * 16, bz = z + j * 16;
                var s = model.column(bx, bz);
                if (!GaleSteppe.of(model).claims(bx, s.top(sea), bz)) continue;
                var pos = new BlockPos(bx, s.top(sea), bz);
                if (enabled.block(pos).equals("realistic_worldgen:gale_steppe") && !disabled.block(pos).equals(enabled.block(pos))) {
                    System.out.printf("steppe=%s control=%s%n", pos, disabled.block(pos));
                    return true;
                }
            }
        }
        return false;
    }

    // Follow the historical eight rays to a land-to-sea crossing. Reject inland channels and lakes.
    private boolean window(int cx, int cz) {
        for (int ray = 0; ray < 8; ray++) {
            double dx = Math.cos(ray * Math.PI / 4), dz = Math.sin(ray * Math.PI / 4);
            int x = cx, z = cz;
            var previous = model.column(x, z);
            for (int t = 4; t <= 1.5 * model.config.cellWidth(); t += 4) {
                int nx = (int) Math.floor(cx + dx * t), nz = (int) Math.floor(cz + dz * t);
                var s = model.column(nx, nz);
                if (previous.height() > sea && !Double.isFinite(previous.water()) && Shores.sea(s, sea)) {
                    sample(x, z);
                    return true;
                }
                x = nx;
                z = nz;
                previous = s;
            }
        }
        return false;
    }

    // Use the entire twelve-block halo even at a chunk edge. Distances are Chebyshev blocks.
    static int distance(boolean[][] wet, int x, int z) {
        int nearest = 13;
        for (int j = -12; j <= 12; j++) for (int i = -12; i <= 12; i++) {
            if (wet[z + j][x + i]) nearest = Math.min(nearest, Math.max(Math.abs(i), Math.abs(j)));
        }
        return nearest;
    }

    private void sample(int cx, int cz) {
        boolean[][] wet = new boolean[48][48];
        for (int z = 0; z < 48; z++) for (int x = 0; x < 48; x++)
            wet[z][x] = Shores.sea(model.column(cx + x - 24, cz + z - 24), sea);
        for (int j = 12; j < 36; j++) for (int i = 12; i < 36; i++) {
            int x = cx + i - 24, z = cz + j - 24;
            int d = distance(wet, i, j);
            if (d > 12 || d == 0 || !seen.add(((long) x << 32) ^ (z & 0xffffffffL))) continue;
            var s = model.column(x, z);
            if (s.height() <= sea || Double.isFinite(s.water())) continue;
            var pos = new BlockPos(x, s.top(sea), z);
            var biome = enabled.manager().getBiome(pos);
            var other = disabled.manager().getBiome(pos);
            var band = d <= 4 ? shore : back;
            band.dry++;
            if (GroundCover.shore(biome)) band.beach++;
            if (treeBearing(biome)) band.trees++;
            if (bare(s, pos, biome)) band.bare++;
            if (bare(s, pos, other)) band.controlBare++;
            if (treesOverSediment(enabled, pos, biome, sea, s.height(), s.water())) band.treesOverSediment++;
            if (treesOverSediment(disabled, pos, other, sea, s.height(), s.water())) band.controlTreesOverSediment++;
            if (!biome.unwrapKey().equals(other.unwrapKey())) {
                if (band.changed++ == 0) System.out.printf("firstChange=%s distance=%d from=%s to=%s%n",
                        pos, d, disabled.block(pos), enabled.block(pos));
            }
            if (biome.unwrapKey().orElseThrow().identifier().toString().equals("realistic_worldgen:gale_steppe")) band.steppe++;
        }
    }

    // 26.4.1 also places sapling-checked poplars here. Keep the census independent of
    // the shared wood-source set used to place branches on floodplains.
    static boolean treeBearing(Holder<Biome> biome) {
        return GroundCover.treeBearing(biome) || biome.is(Biomes.DAPPLED_FOREST);
    }

    // Heightmap tree placements filter the biome one block above the modeled dry floor.
    // Keep this seam diagnostic separate from the historical ground-level soil limits.
    static boolean treesOverSediment(BiomeSurvey.Lookup lookup, BlockPos floor, Holder<Biome> ground,
                                      int sea, double height, double water) {
        if (height <= sea || Double.isFinite(water) || !GroundCover.sedimented(sea, height, water, ground)) return false;
        var above = lookup.manager().getBiome(floor.above());
        return treeBearing(above) && !above.is(Biomes.MANGROVE_SWAMP);
    }

    private boolean bare(PlanetModel.Sample s, BlockPos p, Holder<Biome> biome) {
        if (!treeBearing(biome) || biome.is(Biomes.MANGROVE_SWAMP)) return false;
        var slope = Fumaroles.dryGround(sea, s.height(), s.water()) ? model.surfaceSlope(p.getX(), p.getZ()) : 0;
        return GroundCover.soilBlocks(false, slope, s.temperature(), s.moisture(), s.uplift(), model.seed, p.getX(), p.getZ()) == 0;
    }
}
