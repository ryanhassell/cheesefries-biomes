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
}
