package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.planet.CaveDecorDials;
import org.realisticworldgen.planet.CaveEnvironment;
import org.realisticworldgen.planet.CaveRegistry;
import org.realisticworldgen.planet.CaveSolver;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.SolverCarve;

/** MB-55. One low ceiling spray in the dry interior of a land-connected solution cave. */
public final class AnthoditeRoofs {
    // CaveDressing also coats natural calcite ceilings with banded travertine.
    private static final Identifier TRAVERTINE = Identifier.parse("realistic_worldgen:travertine");
    private static final Identifier KARST = Identifier.parse("realistic_worldgen:karst");
    private static final Identifier LIMESTONE = Identifier.parse("realistic_worldgen:limestone");

    public static void place(PlanetModel model, ChunkAccess chunk, WorldGenRegion region) {
        var env = model.derived(CaveEnvironment.class);
        var cell = chunk.getPos();
        if (env == null || !cell.equals(region.getCenter())
                || !env.carve().solver().touches(cell.getMinBlockX(), cell.getMinBlockZ())) return;
        var solver = env.carve().solver();
        var nearby = solver.segmentsNear(cell.getMinBlockX() + 8, cell.getMinBlockZ() + 8, 24);
        // Preserve the existing room even when two networks reach this chunk.
        if (!place(env, chunk, region, nearby, CaveSolver.Type.ROOM))
            place(env, chunk, region, nearby, CaveSolver.Type.EPIPHREATIC);
    }

    private static boolean place(CaveEnvironment env, ChunkAccess chunk, WorldGenRegion region,
                                 int[] nearby, CaveSolver.Type type) {
        var solver = env.carve().solver();
        var cell = chunk.getPos();
        for (int id : nearby) {
            if (!candidate(solver, id, type)) continue;
            var room = solver.segment(id);
            var middle = center(room);
            var edge = rim(room, middle);
            if ((!cell.equals(middle) && !cell.equals(edge)) || !dry(env.seg(id))) continue;
            if (!inland(env.carve(), room) || id != choose(env, solver.systems().get(room.system()))) continue;
            // Both chunks elect the same one from pure solver spans. No neighbour block reads.
            var sites = arches(env, room, middle);
            if (sites.size() < 2) {
                var other = arches(env, room, edge);
                if (other.size() > sites.size()) sites = other;
            }
            if (sites.isEmpty() || ChunkPos.pack(sites.getFirst().tip()) != cell.pack()) continue;
            decorate(env, id, chunk, sites, mines(chunk, region));
            return true;
        }
        return false;
    }

    // A room cut at the near seam can have its entire low arch in the adjacent chunk.
    static ChunkPos rim(CaveSolver.Segment room, ChunkPos middle) {
        double dx = (room.x0() + room.x1()) * .5 - middle.getMinBlockX() - 8;
        double dz = (room.z0() + room.z1()) * .5 - middle.getMinBlockZ() - 8;
        return Math.abs(dx) > Math.abs(dz)
                ? new ChunkPos(middle.x() + (dx < 0 ? -1 : 1), middle.z())
                : new ChunkPos(middle.x(), middle.z() + (dz < 0 ? -1 : 1));
    }

    static ChunkPos center(CaveSolver.Segment room) {
        return new ChunkPos((int)Math.floor((room.x0() + room.x1()) * .5) >> 4,
                (int)Math.floor((room.z0() + room.z1()) * .5) >> 4);
    }

    // CR-4. Keep the fixed drip cap. A dry room can still lack a land entrance.
    static boolean dry(CaveEnvironment.Seg e) {
        if (!(e.water() == CaveSolver.Water.AIR && e.carbonate() >= .55 && e.cold() < .6 && e.drip() <= .75)) return false;
        // CR-5. A passage has no ROOM show floor. Require a hall-sized dry tube under intact cover.
        return switch (e.type()) {
            case ROOM -> e.show() >= .5;
            case EPIPHREATIC -> e.radius() >= HALL_RADIUS && e.cover() >= 8;
            default -> false;
        };
    }

    private static final double HALL_RADIUS = 5;

    // Both ends must keep the hall cross-section. A single wide junction can
    // otherwise qualify every narrow branch that tapers away from it.
    static boolean hall(double w0, double h0, double w1, double h1) {
        return w0 * h0 >= HALL_RADIUS * HALL_RADIUS && w1 * h1 >= HALL_RADIUS * HALL_RADIUS;
    }

    private static boolean candidate(CaveSolver solver, int i, CaveSolver.Type type) {
        if (solver.type(i) != type || solver.water(i) != CaveSolver.Water.AIR) return false;
        if (type == CaveSolver.Type.ROOM) return true;
        int a = solver.vertexA(i), b = solver.vertexB(i);
        return hall(solver.halfWidth(a), solver.halfHeight(a), solver.halfWidth(b), solver.halfHeight(b));
    }

    static int choose(CaveEnvironment env, CaveSolver.Network system) {
        int room = choose(env, system, CaveSolver.Type.ROOM);
        return room >= 0 ? room : choose(env, system, CaveSolver.Type.EPIPHREATIC);
    }

    private static int choose(CaveEnvironment env, CaveSolver.Network system, CaveSolver.Type type) {
        var solver = env.carve().solver();
        int best = -1;
        double score = -1;
        for (int i = system.from; i < system.to; i++) {
            if (!candidate(solver, i, type)) continue;
            var e = env.seg(i);
            if (!dry(e)) continue;
            double rank = .5 * e.carbonate() + .3 * (1 - e.drip())
                    + .2 * Math.min(1, e.radius() / CaveDecorDials.SHOW_R1);
            if (rank > score && inland(env.carve(), solver.segment(i))) {
                best = i;
                score = rank;
            }
        }
        return best;
    }

    // Require an actual entrance of this network beyond the roost zone. Bound the lookup locally.
    private static boolean inland(SolverCarve carve, CaveSolver.Segment room) {
        double x = (room.x0() + room.x1()) * .5, z = (room.z0() + room.z1()) * .5;
        boolean land = false;
        for (var mouth : carve.mouthsNear((int)Math.floor(x) - 8, (int)Math.floor(z) - 8, 256)) {
            if (mouth.system() != room.system()) continue;
            double distance = Math.hypot(x - mouth.x(), z - mouth.z());
            if (distance <= 112) return false;
            if (distance > 256 || mouth.top() < carve.model().config.seaLevel()) continue;
            var s = carve.model().column((int)Math.floor(mouth.x()), (int)Math.floor(mouth.z()));
            if (!Double.isFinite(s.water()) && !Double.isFinite(s.fallingWater())) land = true;
        }
        return land;
    }

    record Arch(BlockPos tip, int rise, double rank) {}

    static List<Arch> arches(CaveEnvironment env, CaveSolver.Segment room, ChunkPos cell) {
        int x0 = cell.getMinBlockX(), z0 = cell.getMinBlockZ();
        var carve = env.carve();
        var v = carve.volume(x0, z0);
        if (v == null) return List.of();
        var context = env.context(x0, z0);
        var candidates = new ArrayList<Arch>();
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int[] spans = v.spans(x, z);
            for (int i = 0; i < spans.length; i += 2) {
                int floor = spans[i], y = spans[i + 1];
                if (y - floor < 3 || y - floor > 5 || v.code(x, floor, z) != SolverCarve.AIR
                        || v.code(x, y, z) != SolverCarve.AIR || v.entrance(x, y, z)
                        || v.breakdownScar(x, y, z) || !carve.segmentHollowAt(room.index(), x, y, z)
                        || context.owner(x, y, z) != room.index()) continue;
                candidates.add(new Arch(new BlockPos(x, y, z), y - floor, env.hash(x, y, z, 0xA470D17EL)));
            }
        }
        return candidates;
    }

    // Read only vanilla mineshaft starts already in the centre's FEATURES dependency cache.
    // Unknown, local, out-of-range or unresolved structures still veto the whole chunk.
    static List<BoundingBox> mines(ChunkAccess chunk, WorldGenRegion region) {
        if (!chunk.getAllStarts().isEmpty()) return null;
        var pieces = new ArrayList<BoundingBox>();
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (entry.getValue().isEmpty()) continue;
            if (entry.getKey().getClass() != MineshaftStructure.class) return null;
            for (long ref : entry.getValue()) {
                int x = ChunkPos.getX(ref), z = ChunkPos.getZ(ref);
                if (chunk.getPos().getChessboardDistance(new ChunkPos(x, z)) > 8 || !region.hasChunk(x, z)) return null;
                var cached = region.getChunk(x, z, ChunkStatus.STRUCTURE_STARTS, false);
                if (cached == null) return null;
                var start = cached.getStartForStructure(entry.getKey());
                if (start == null || start.getPieces().isEmpty() || start.getChunkPos().pack() != ref
                        || start.getStructure() != entry.getKey()) return null;
                for (var piece : start.getPieces()) pieces.add(piece.getBoundingBox());
            }
        }
        return pieces;
    }

    static boolean clear(ChunkAccess chunk, Arch arch, List<BoundingBox> mines) {
        var p = arch.tip();
        int floor = p.getY() - arch.rise() - 1;
        if (mines == null || ChunkPos.pack(p) != chunk.getPos().pack() || floor < chunk.getMinY()
                || p.getY() >= chunk.getMaxY() || arch.rise() < 3 || arch.rise() > 5) return false;
        if (!awayFromMines(p, floor, mines)) return false;
        for (int dy = 0; dy <= arch.rise(); dy++)
            if (!chunk.getBlockState(p.below(dy)).isAir()) return false;
        var base = p.atY(floor);
        var ground = chunk.getBlockState(base);
        if (!ground.getFluidState().isEmpty() || !ground.isFaceSturdy(chunk, base, Direction.UP)) return false;
        return carbonate(chunk, p.above(), Direction.DOWN);
    }

    private static boolean carbonate(ChunkAccess chunk, BlockPos pos, Direction face) {
        var state = chunk.getBlockState(pos);
        var rock = state.getBlock().builtInRegistryHolder();
        return (state.is(Blocks.CALCITE) || rock.is(KARST) || rock.is(LIMESTONE) || rock.is(TRAVERTINE))
                && state.getFluidState().isEmpty() && state.isFaceSturdy(chunk, pos, face);
    }

    private static boolean awayFromMines(BlockPos p, int floor, List<BoundingBox> mines) {
        // The entire mine must be over a section below the floor. Keep off the horizontal
        // footprint of every piece as well, with a two-block buffer for supports.
        for (var b : mines) {
            if (b.maxY() + 16 >= floor || (p.getX() >= b.minX() - 2 && p.getX() <= b.maxX() + 2
                    && p.getZ() >= b.minZ() - 2 && p.getZ() <= b.maxZ() + 2)) return false;
        }
        return true;
    }

    static boolean shelf(ChunkAccess chunk, BlockPos p, List<BoundingBox> mines) {
        return mines != null && ChunkPos.pack(p) == chunk.getPos().pack()
                && p.getY() > chunk.getMinY() && p.getY() < chunk.getMaxY()
                && chunk.getBlockState(p).isAir() && chunk.getBlockState(p.above()).isAir()
                && carbonate(chunk, p.below(), Direction.UP) && awayFromMines(p, p.getY() - 1, mines);
    }

    // Leave the tuft's standing place and its four neighbours free. One connected
    // fringe of frostwork on a dry shelf in the same room, at most 36 columns.
    private static List<BlockPos> fringe(CaveEnvironment env, int id, ChunkAccess chunk, Arch anchor,
                                         List<BoundingBox> mines) {
        var foot = anchor.tip().below(anchor.rise());
        var cell = chunk.getPos();
        var carve = env.carve();
        var v = carve.volume(cell.getMinBlockX(), cell.getMinBlockZ());
        var context = env.context(cell.getMinBlockX(), cell.getMinBlockZ());
        var cells = new ArrayList<BlockPos>();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            int distance = Math.abs(dx) + Math.abs(dz);
            if (distance < 2 || distance > 4) continue;
            int x = foot.getX() + dx, z = foot.getZ() + dz;
            if ((x >> 4) != cell.x() || (z >> 4) != cell.z()) continue;
            for (int y = foot.getY() - 1; y <= foot.getY() + 1; y++) {
                if (v.code(x, y, z) != SolverCarve.AIR || v.code(x, y + 1, z) != SolverCarve.AIR
                        || (v.code(x, y - 1, z) != SolverCarve.KEEP && v.code(x, y - 1, z) != SolverCarve.ROCK) || v.entrance(x, y, z)
                        || v.breakdownScar(x, y, z) || !carve.segmentHollowAt(id, x, y, z)
                        || context.owner(x, y, z) != id) continue;
                var p = new BlockPos(x, y, z);
                if (shelf(chunk, p, mines)) cells.add(p);
            }
        }
        cells.sort(java.util.Comparator.comparingDouble(p -> env.hash(p.getX(), p.getY(), p.getZ(), 0xF4057L)));
        return cluster(cells);
    }

    static List<BlockPos> cluster(List<BlockPos> ranked) {
        for (var center : ranked) {
            var group = new ArrayList<BlockPos>(4);
            group.add(center);
            for (var p : ranked) {
                if (p.getY() == center.getY() && center.distManhattan(p) == 1) group.add(p);
                if (group.size() == 4) break;
            }
            if (group.size() >= 3) return group;
        }
        return List.of();
    }

    static boolean patch(CaveSolver.Type type, int tufts, boolean floorCluster) {
        return type == CaveSolver.Type.ROOM || tufts >= 3 || floorCluster;
    }

    static void decorate(CaveEnvironment env, int id, ChunkAccess chunk, List<Arch> sites, List<BoundingBox> mines) {
        if (mines == null) return;
        var eligible = new ArrayList<Arch>();
        Arch anchor = null;
        for (var arch : sites) {
            if (!clear(chunk, arch, mines)) continue;
            eligible.add(arch);
            if (anchor == null || arch.rank() < anchor.rank()) anchor = arch;
        }
        if (anchor == null) return;
        var spray = new ArrayList<Arch>(5);
        for (var a : eligible) {
            var p = a.tip();
            if (Math.abs(p.getX() - anchor.tip().getX()) + Math.abs(p.getZ() - anchor.tip().getZ()) <= 1
                    && Math.abs(p.getY() - anchor.tip().getY()) <= 1) spray.add(a);
        }
        var bushes = fringe(env, id, chunk, anchor, mines);
        boolean reserved = false;
        for (var system : CaveRegistry.of(env.carve().model()).systems()) {
            if (system.type() == CaveRegistry.Type.SOLVER || !system.measurable()
                    || !system.touches(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())) continue;
            for (var a : spray) for (int dy = -a.rise() - 1; dy <= 1; dy++)
                if (system.owns(a.tip().getX(), a.tip().getY() + dy, a.tip().getZ())) return;
            for (var p : bushes) for (int dy = -1; dy <= 1; dy++)
                if (system.owns(p.getX(), p.getY() + dy, p.getZ())) reserved = true;
        }
        // A gallery must support a connected cluster on at least one surface.
        if (!patch(env.seg(id).type(), spray.size(), !reserved && !bushes.isEmpty())) return;
        var tuft = WorldgenContent.ANTHODITE_TUFT.defaultBlockState();
        for (var a : spray) chunk.setBlockState(a.tip(), tuft, Block.UPDATE_SKIP_ON_PLACE);
        if (reserved || bushes.isEmpty()) return;
        var bush = WorldgenContent.ARAGONITE_BUSH.defaultBlockState();
        for (var p : bushes) chunk.setBlockState(p, bush, Block.UPDATE_SKIP_ON_PLACE);
    }
}
