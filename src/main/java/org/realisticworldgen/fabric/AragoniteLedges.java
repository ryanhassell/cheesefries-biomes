package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.planet.CaveRegistry;
import org.realisticworldgen.planet.ChandelierGardens;
import org.realisticworldgen.planet.HypogeneCaves;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetModel;

import static org.realisticworldgen.planet.HypogeneCaves.Code.AIR;
import static org.realisticworldgen.planet.HypogeneCaves.Code.HOST;

/** WN-C2. A few harvestable sprays on the dry upper shelves of furnished chandelier halls. */
public final class AragoniteLedges implements ModInitializer {
    private static final Identifier KARST = Identifier.parse("realistic_worldgen:karst");
    private static final Identifier LIMESTONE = Identifier.parse("realistic_worldgen:limestone");
    private record Gardens(HypogeneCaves.Body[] halls) {}

    @Override public void onInitialize() {
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            if (DecorationOrigin.allows(chunk)
                    && level.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator
                    && generator.getBiomeSource() instanceof PlanetBiomeSource source)
                place(generator.model(), source, chunk, WorldgenContent.ARAGONITE_BUSH);
        });
    }

    static void place(PlanetModel model, PlanetBiomeSource source, ChunkAccess chunk, Block bush) {
        // The carve already built this inventory. Never start a search on the chunk event.
        var caves = model.derived(HypogeneCaves.class);
        if (caves == null) return;
        var gardens = model.derived(Gardens.class);
        if (gardens == null) {
            var halls = caves.gardens().toArray(HypogeneCaves.Body[]::new);
            gardens = model.derive(Gardens.class, new Gardens(halls));
        }
        if (gardens.halls().length == 0) return;
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        for (var body : gardens.halls()) {
            if (body.maxX() < x || body.minX() > x + 15 || body.maxZ() < z || body.minZ() > z + 15) continue;
            var spray = pick(caves, body.hall(), chunk.getPos());
            if (!spray.isEmpty() && !reserved(model, source, x, z, spray)) plant(chunk, spray, bush);
            return;
        }
    }

    // Follow PlanetChunkGenerator.settleHypogeneCaves, including optional systems. A later
    // passage can also look like dry air over limestone. Leave its rim and headroom intact.
    private static boolean reserved(PlanetModel model, PlanetBiomeSource source, int x, int z, List<BlockPos> spray) {
        boolean later = false;
        for (var system : CaveRegistry.of(model).systems()) {
            var type = system.type();
            if (type == CaveRegistry.Type.HYPOGENE_CAVE) {
                later = true;
                continue;
            }
            if (!later || !system.measurable()) continue;
            boolean enabled = switch (type) {
                case LAVA_TUBE, LAVA_INFLATION, LAVA_COLLAPSE_PIT -> source.hasLavaTubes();
                case GLACIER_CAVE -> source.hasGlaciers() && GlacierReach.nearby(model, x, z) != null;
                case STEAM_CAVE -> source.hasGeyserBasins();
                default -> true;
            };
            if (!enabled || !system.touches(x, z)) continue;
            for (var p : spray) for (int dy = -1; dy <= 1; dy++)
                if (system.owns(p.getX(), p.getY() + dy, p.getZ())) return true;
        }
        return false;
    }

    // Choose before reading the live blocks. A blocked site never scatters replacements elsewhere.
    static List<BlockPos> pick(HypogeneCaves caves, ChandelierGardens.Hall hall, ChunkPos cell) {
        // At most one cluster per chunk, with an 8% chance per wall-side anchor.
        double best = .08;
        List<BlockPos> choice = List.of();
        for (int z = cell.getMinBlockZ(); z <= cell.getMaxBlockZ(); z++) {
            for (int x = cell.getMinBlockX(); x <= cell.getMaxBlockX(); x++) {
                if (hall.kindAt(x, z) < 2) continue;
                int y = hall.floorAt(x, z);
                if (y < hall.floorHigh - 1 || y <= hall.waterTop) continue;
                double rank = Noise.unit(hall.seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0x165667B19E3779F9L);
                if (rank >= best || !shelf(caves, x, y, z)) continue;
                var group = new ArrayList<BlockPos>(4);
                group.add(new BlockPos(x, y, z));
                boolean wall = false;
                for (var dir : Direction.Plane.HORIZONTAL) {
                    int u = x + dir.getStepX(), v = z + dir.getStepZ();
                    if (caves.code(u, y, v) == HOST) wall = true;
                    else if ((u >> 4) == cell.x() && (v >> 4) == cell.z()
                            && hall.kindAt(u, v) >= 2 && hall.floorAt(u, v) == y && shelf(caves, u, y, v))
                        group.add(new BlockPos(u, y, v));
                }
                if (wall && group.size() >= 3) {
                    best = rank;
                    choice = group;
                }
            }
        }
        return choice;
    }

    private static boolean shelf(HypogeneCaves caves, int x, int y, int z) {
        return caves.code(x, y - 1, z) == HOST && caves.code(x, y, z) == AIR && caves.code(x, y + 1, z) == AIR;
    }

    static void plant(ChunkAccess chunk, List<BlockPos> spray, Block bush) {
        if (!chunk.getAllStarts().isEmpty()) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;
        for (var p : spray) {
            if (ChunkPos.pack(p) != chunk.getPos().pack() || p.getY() <= chunk.getMinY() || p.getY() >= chunk.getMaxY()
                    || !chunk.getBlockState(p).isAir() || !chunk.getBlockState(p.above()).isAir()) return;
            var floor = chunk.getBlockState(p.below());
            var rock = floor.getBlock().builtInRegistryHolder();
            if (!(floor.is(Blocks.CALCITE) || rock.is(KARST) || rock.is(LIMESTONE))
                    || !floor.getFluidState().isEmpty() || !floor.isFaceSturdy(chunk, p.below(), Direction.UP)) return;
        }
        for (var p : spray) chunk.setBlockState(p, bush.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
    }
}
