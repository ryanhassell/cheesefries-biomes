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
        for (int id : solver.segmentsNear(cell.getMinBlockX() + 8, cell.getMinBlockZ() + 8, 24)) {
            if (solver.type(id) != CaveSolver.Type.ROOM || solver.water(id) != CaveSolver.Water.AIR) continue;
            var room = solver.segment(id);
            var middle = center(room);
            var edge = rim(room, middle);
            if ((!cell.equals(middle) && !cell.equals(edge)) || !dry(env.seg(id))) continue;
            if (id != choose(env, solver.systems().get(room.system()))) continue;
            // Both chunks elect the same one from pure solver spans. No neighbour block reads.
            var sites = arches(env, room, middle);
            if (sites.size() < 2) {
                var other = arches(env, room, edge);
                if (other.size() > sites.size()) sites = other;
            }
            if (sites.isEmpty() || ChunkPos.pack(sites.getFirst().tip()) != cell.pack()) continue;
            decorate(model, chunk, sites, mines(chunk, region), WorldgenContent.ANTHODITE_TUFT);
            return;
        }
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

    // CR-4. Cap drip at three quarters of full supply (two networks on Small 847).
    static boolean dry(CaveEnvironment.Seg e) {
        return e.type() == CaveSolver.Type.ROOM && e.water() == CaveSolver.Water.AIR
                && e.carbonate() >= .55 && e.cold() < .6 && e.show() >= .5 && e.drip() <= .75;
    }

    static int choose(CaveEnvironment env, CaveSolver.Network system) {
        var solver = env.carve().solver();
        int best = -1;
        double score = -1;
        for (int i = system.from; i < system.to; i++) {
            if (solver.type(i) != CaveSolver.Type.ROOM || solver.water(i) != CaveSolver.Water.AIR) continue;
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
        // The entire mine must be over a section below the floor. Keep off the horizontal
        // footprint of every piece as well, with a two-block buffer for supports.
        for (var b : mines) {
            if (b.maxY() + 16 >= floor || (p.getX() >= b.minX() - 2 && p.getX() <= b.maxX() + 2
                    && p.getZ() >= b.minZ() - 2 && p.getZ() <= b.maxZ() + 2)) return false;
        }
        for (int dy = 0; dy <= arch.rise(); dy++)
            if (!chunk.getBlockState(p.below(dy)).isAir()) return false;
        var base = p.atY(floor);
        var ground = chunk.getBlockState(base);
        if (!ground.getFluidState().isEmpty() || !ground.isFaceSturdy(chunk, base, Direction.UP)) return false;
        var roof = chunk.getBlockState(p.above());
        var rock = roof.getBlock().builtInRegistryHolder();
        return (roof.is(Blocks.CALCITE) || rock.is(KARST) || rock.is(LIMESTONE) || rock.is(TRAVERTINE))
                && roof.getFluidState().isEmpty() && roof.isFaceSturdy(chunk, p.above(), Direction.DOWN);
    }

    static void decorate(PlanetModel model, ChunkAccess chunk, List<Arch> sites, List<BoundingBox> mines, Block tuft) {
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
        for (var system : CaveRegistry.of(model).systems()) {
            if (system.type() == CaveRegistry.Type.SOLVER || !system.measurable()
                    || !system.touches(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())) continue;
            for (var a : spray) for (int dy = -a.rise() - 1; dy <= 1; dy++)
                if (system.owns(a.tip().getX(), a.tip().getY() + dy, a.tip().getZ())) return;
        }
        for (var a : spray) chunk.setBlockState(a.tip(), tuft.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
    }
}
