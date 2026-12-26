package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.ArrayList;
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
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.HypogeneCaves;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;

import static org.junit.jupiter.api.Assertions.*;

class AragoniteLedgesTests {
    private static final BlockPos TIP = new BlockPos(-776, 70, -250);
    private static final List<BlockPos> SPRAY = List.of(TIP, TIP.east(), TIP.south(), TIP.west());
    private static PalettedContainerFactory factory;

    @BeforeAll static void load() throws IOException {
        factory = PalettedContainerFactory.create(new BiomeSurvey(BiomePackTests.ROOT).biomes);
    }

    @Test void highShelvesAboveAMirrorPool() {
        // A small real cave inventory with a furnished hall and an ordinary hypogene chamber.
        var config = new PlanetConfig(16384, 32, 8, .5, 1, .45, 63, PlanetConfig.Topology.BOUNDED, true);
        var caves = HypogeneCaves.of(new PlanetModel(10L, config));
        assertEquals(1, caves.gardens().size());
        var body = caves.gardens().getFirst();
        var hall = body.hall();
        assertTrue(caves.furnished(body).poolCells() > 0);
        var sites = new ArrayList<BlockPos>();
        for (int z = body.minZ() >> 4; z <= body.maxZ() >> 4; z++) {
            for (int x = body.minX() >> 4; x <= body.maxX() >> 4; x++) {
                var cell = new ChunkPos(x, z);
                var group = AragoniteLedges.pick(caves, hall, cell);
                if (group.isEmpty()) continue;
                assertTrue(group.size() == 3 || group.size() == 4);
                for (var p : group) {
                    int y = p.getY();
                    assertEquals(cell.pack(), ChunkPos.pack(p));
                    assertTrue(y > hall.waterTop && y >= hall.floorHigh - 1);
                    assertEquals(hall.floorAt(p.getX(), p.getZ()), y);
                    assertEquals(HypogeneCaves.Code.HOST, caves.code(p.getX(), y - 1, p.getZ()));
                    assertEquals(HypogeneCaves.Code.AIR, caves.code(p.getX(), y, p.getZ()));
                    assertTrue(p.distManhattan(group.getFirst()) <= 1);
                }
                sites.addAll(group);
            }
        }
        assertEquals(7, sites.size());
        assertTrue(sites.containsAll(SPRAY));
        assertTrue(sites.contains(new BlockPos(-755, 71, -251)));
    }

    private static ProtoChunk shelf() {
        var chunk = new ProtoChunk(new ChunkPos(-49, -16), UpgradeData.EMPTY, LevelHeightAccessor.create(48, 64), factory, null);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        for (var p : SPRAY) chunk.setBlockState(p.below(), Blocks.CALCITE.defaultBlockState(), 0);
        return chunk;
    }

    @Test void requiresAnIntactDryLedgeForTheWholeSpray() {
        // Stand-in for the Worldgen block before Fabric registers its blocks.
        var bush = Blocks.AMETHYST_CLUSTER;
        var clear = shelf();
        AragoniteLedges.plant(clear, SPRAY, bush);
        for (var p : SPRAY) {
            assertTrue(clear.getBlockState(p).is(bush));
            assertTrue(clear.getBlockState(p.below()).is(Blocks.CALCITE));
        }
        var end = SPRAY.getLast();
        for (var hit : List.of(end, end.below(), end.above())) {
            for (var block : List.of(Blocks.WATER, Blocks.CHEST, Blocks.OAK_PLANKS, Blocks.GLOW_LICHEN)) {
                var chunk = shelf();
                chunk.setBlockState(hit, block.defaultBlockState(), 0);
                AragoniteLedges.plant(chunk, SPRAY, bush);
                assertTrue(chunk.getBlockState(hit).is(block));
                for (var p : SPRAY) assertFalse(chunk.getBlockState(p).is(bush));
            }
        }
    }

    @Test void avoidsStructuresAndNegativeChunkAliases() {
        var mine = VanillaRegistries.createWorldLookup().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.MINESHAFT).value();
        var chunk = shelf();
        chunk.addReferenceForStructure(mine, 1L);
        AragoniteLedges.plant(chunk, SPRAY, Blocks.AMETHYST_CLUSTER);
        for (var p : SPRAY) assertTrue(chunk.getBlockState(p).isAir());

        var neighbor = shelf();
        var aliased = new ArrayList<>(SPRAY);
        aliased.set(3, TIP.west().east(16));
        AragoniteLedges.plant(neighbor, aliased, Blocks.AMETHYST_CLUSTER);
        for (var p : SPRAY) assertTrue(neighbor.getBlockState(p).isAir());
    }
}
