package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.CaveEnvironment;
import org.realisticworldgen.planet.CaveSolver;

import static org.junit.jupiter.api.Assertions.*;

class AnthoditeRoofsTests {
    private static final BlockPos TIP = new BlockPos(-4640, 120, -211);
    private static final List<BlockPos> SPRAY = List.of(TIP, TIP.east().above(), TIP.south());
    private static PalettedContainerFactory factory;

    @BeforeAll static void load() throws IOException {
        factory = PalettedContainerFactory.create(new BiomeSurvey(BiomePackTests.ROOT).biomes);
    }

    private static CaveEnvironment.Seg room(CaveSolver.Type type, CaveSolver.Water water,
                                            double carbonate, double cold, double drip) {
        return new CaveEnvironment.Seg(780, type, water, 0, .47, drip, carbonate, cold, .1,
                .8, 31, 38, 8.3, drip, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test void onlyDryCarbonateRooms() {
        var air = CaveSolver.Water.AIR;
        var type = CaveSolver.Type.ROOM;
        assertTrue(AnthoditeRoofs.dry(room(type, air, .8, 0, .6911)));
        assertTrue(AnthoditeRoofs.dry(room(type, air, .55, .59, .75)));
        assertFalse(AnthoditeRoofs.dry(room(type, air, .54, 0, .2)));
        assertFalse(AnthoditeRoofs.dry(room(type, air, 1, .6, .2)));
        assertFalse(AnthoditeRoofs.dry(room(type, air, 1, 0, .76)));
        assertFalse(AnthoditeRoofs.dry(room(type, CaveSolver.Water.LAKE, 1, 0, .2)));
        assertFalse(AnthoditeRoofs.dry(room(type, CaveSolver.Water.FLOODED, 1, 0, .2)));
        assertFalse(AnthoditeRoofs.dry(room(CaveSolver.Type.SHAFT, air, 1, 0, .2)));
    }

    private static ProtoChunk roof() {
        var c = new ProtoChunk(new ChunkPos(-290, -14), UpgradeData.EMPTY, LevelHeightAccessor.create(48, 128), factory, null);
        c.setPersistedStatus(ChunkStatus.BIOMES);
        for (var p : SPRAY) {
            c.setBlockState(p.above(), Blocks.CALCITE.defaultBlockState(), 0);
            c.setBlockState(p.below(5), Blocks.STONE.defaultBlockState(), 0);
        }
        return c;
    }

    private static AnthoditeRoofs.Arch arch(BlockPos tip) {
        return new AnthoditeRoofs.Arch(tip, 4, .1);
    }

    @Test void rejectsObstructionThroughStandingHeightWithoutClearingOrLosingTheNeighbor() {
        for (var p : SPRAY) assertTrue(AnthoditeRoofs.clear(roof(), arch(p), List.of()));
        var end = SPRAY.getLast();
        for (int dy = -4; dy <= 1; dy++) {
            var hit = end.above(dy);
            for (var block : List.of(Blocks.WATER, Blocks.OAK_PLANKS, Blocks.CHEST, Blocks.GLOW_LICHEN,
                    Blocks.POINTED_DRIPSTONE, Blocks.SMALL_DRIPLEAF)) {
                var blocked = roof();
                blocked.setBlockState(hit, block.defaultBlockState(), 0);
                assertFalse(AnthoditeRoofs.clear(blocked, arch(end), List.of()));
                assertTrue(blocked.getBlockState(hit).is(block));
                assertTrue(AnthoditeRoofs.clear(blocked, arch(TIP), List.of()));
            }
        }
        var c = roof();
        c.setBlockState(end.above(), Blocks.DRIPSTONE_BLOCK.defaultBlockState(), 0);
        assertFalse(AnthoditeRoofs.clear(c, arch(end), List.of()));
        for (var floor : List.of(Blocks.WATER, Blocks.AIR)) {
            c.setBlockState(TIP.below(5), floor.defaultBlockState(), 0);
            assertFalse(AnthoditeRoofs.clear(c, arch(TIP), List.of()));
        }
    }

    @Test void skipsUnresolvedStructuresAndAliasedNeighborCells() {
        var c = roof();
        assertFalse(AnthoditeRoofs.clear(c, arch(TIP.west(16)), List.of()));
        assertFalse(AnthoditeRoofs.clear(c, arch(TIP), null));
        var mine = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        // Out of generation range must reject before even consulting the cache.
        c.addReferenceForStructure(mine, new ChunkPos(-299, -14).pack());
        assertNull(AnthoditeRoofs.mines(c, null));
    }

    @Test void everyMinePieceNeedsBothVerticalAndHorizontalClearance() {
        var c = roof();
        var far = new BoundingBox(-4637, 7, -211, -4628, 28, -209);
        var under = new BoundingBox(-4641, 7, -211, -4640, 28, -209);
        var buffer = new BoundingBox(-4638, 7, -211, -4628, 28, -209);
        var tall = new BoundingBox(-4637, 7, -211, -4628, 99, -209);
        assertTrue(AnthoditeRoofs.clear(c, arch(TIP), List.of(far)));
        for (var hazard : List.of(under, buffer, tall))
            assertFalse(AnthoditeRoofs.clear(c, arch(TIP), List.of(far, hazard)));
    }

    @Test void nearestArchAcrossTheSmall847SeamIsWest() {
        var room = new CaveSolver.Segment(1898, 99, 5, CaveSolver.Type.ROOM, CaveSolver.Water.AIR,
                2472.596, -1176.865, 125.23, 12.91, 7.23, 2465.501, -1170.856, 125.23, 12.91, 7.23);
        var middle = AnthoditeRoofs.center(room);
        assertEquals(new ChunkPos(154, -74), middle);
        assertEquals(new ChunkPos(153, -74), AnthoditeRoofs.rim(room, middle));
    }

    @Test void frostworkNeedsOneFlatConnectedShelfAndNeverMakesAFullCross() {
        var p = new BlockPos(-4638, 115, -211);
        assertTrue(AnthoditeRoofs.cluster(List.of(p, p.east(), p.north().above(), p.south(2))).isEmpty());
        assertTrue(AnthoditeRoofs.cluster(List.of(p, p.east().north(), p.west().south())).isEmpty());
        var corner = List.of(p.east(), p.north(), p);
        assertEquals(List.of(p, p.east(), p.north()), AnthoditeRoofs.cluster(corner));
        var wide = List.of(p, p.south(), p.west(), p.east(), p.north(), p.north(2));
        assertEquals(wide.subList(0, 4), AnthoditeRoofs.cluster(wide));
    }

    @Test void dryBareCarbonateOnlyWithinTheOwningChunkAndClearOfMines() {
        var c = roof();
        var p = new BlockPos(-4638, 115, -211);
        var clear = List.<BoundingBox>of();
        for (var block : List.of(Blocks.STONE, Blocks.MOSS_BLOCK, Blocks.CLAY, Blocks.OAK_PLANKS, Blocks.WATER)) {
            c.setBlockState(p.below(), block.defaultBlockState(), 0);
            assertFalse(AnthoditeRoofs.shelf(c, p, clear));
        }
        c.setBlockState(p.below(), Blocks.CALCITE.defaultBlockState(), 0);
        assertTrue(AnthoditeRoofs.shelf(c, p, clear));
        assertFalse(AnthoditeRoofs.shelf(c, p.west(16), clear));
        assertFalse(AnthoditeRoofs.shelf(c, p, null));
        assertFalse(AnthoditeRoofs.shelf(c, p, List.of(new BoundingBox(-4636, 6, -211, -4628, 27, -209))));
        for (var pos : List.of(p, p.above())) {
            for (var block : List.of(Blocks.WATER, Blocks.POINTED_DRIPSTONE, Blocks.CHEST, Blocks.GLOW_LICHEN)) {
                c.setBlockState(pos, block.defaultBlockState(), 0);
                assertFalse(AnthoditeRoofs.shelf(c, p, clear));
                assertTrue(c.getBlockState(pos).is(block));
            }
            c.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
        }
    }

    private static CaveEnvironment.Seg passage(CaveSolver.Type type, CaveSolver.Water water,
                                               double radius, double cover, double drip) {
        return new CaveEnvironment.Seg(914, type, water, 4, .72, drip, 1, 0, .2,
                .183, cover, 52, radius, drip, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test void dryCoveredHallMayHostWithoutTheRoomOnlyShowFloor() {
        var gallery = CaveSolver.Type.EPIPHREATIC;
        var air = CaveSolver.Water.AIR;
        assertTrue(AnthoditeRoofs.dry(passage(gallery, air, 5.24, 48.94, .7305)));
        assertTrue(AnthoditeRoofs.dry(passage(gallery, air, 5, 8, .75)));
        assertFalse(AnthoditeRoofs.dry(passage(gallery, air, 4.99, 48, .4)));
        assertFalse(AnthoditeRoofs.dry(passage(gallery, air, 7, 7.99, .4)));
        assertFalse(AnthoditeRoofs.dry(passage(gallery, air, 7, 45, .751)));
        for (var water : List.of(CaveSolver.Water.FLOODED, CaveSolver.Water.LAKE))
            assertFalse(AnthoditeRoofs.dry(passage(gallery, water, 7, 45, .2)));
        for (var type : List.of(CaveSolver.Type.PHREATIC, CaveSolver.Type.SHAFT,
                CaveSolver.Type.VADOSE, CaveSolver.Type.SUMP, CaveSolver.Type.ROOM))
            assertFalse(AnthoditeRoofs.dry(passage(type, air, 7, 45, .2)));
    }

    @Test void aGalleryNeedsARealPatchButAnExistingRoomCanKeepItsSingleTuft() {
        var type = CaveSolver.Type.EPIPHREATIC;
        assertFalse(AnthoditeRoofs.patch(type, 1, false));
        assertFalse(AnthoditeRoofs.patch(type, 2, false));
        assertTrue(AnthoditeRoofs.patch(type, 1, true));
        assertTrue(AnthoditeRoofs.patch(type, 3, false));
        assertTrue(AnthoditeRoofs.patch(CaveSolver.Type.ROOM, 1, false));
    }

    @Test void aWideJunctionCannotAdmitATaperedBranchInEitherDirection() {
        assertTrue(AnthoditeRoofs.hall(7.75, 3.52, 7.79, 3.54));
        assertTrue(AnthoditeRoofs.hall(5, 5, 5, 5));
        assertFalse(AnthoditeRoofs.hall(5, 4.99, 9, 8));
        assertFalse(AnthoditeRoofs.hall(9, 8, 5, 4.99));
    }
}
