package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.CrystalCaves;

import static org.junit.jupiter.api.Assertions.*;

class CrystalPocketsTests {
    private static PalettedContainerFactory factory;
    private static final BlockPos EYE = new BlockPos(-8, 53, -8);

    @BeforeAll static void load() throws IOException {
        factory = PalettedContainerFactory.create(new BiomeSurvey(BiomePackTests.ROOT).biomes);
    }

    private static ProtoChunk wall(BlockPos eye, Direction into) {
        var c = new ProtoChunk(new ChunkPos(-1, -1), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 128), factory, null);
        c.setPersistedStatus(ChunkStatus.BIOMES);
        c.setBlockState(eye.below(2), Blocks.STONE.defaultBlockState(), 0);
        for (int d = 1; d <= 3; d++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++)
            c.setBlockState(eye.relative(into, d).relative(into.getClockWise(), j).above(k),
                    Blocks.STONE.defaultBlockState(), 0);
        return c;
    }

    private static CrystalPockets.Pocket find(ProtoChunk c, BlockPos eye, BlockPos root, long seed) {
        return CrystalPockets.find(c, (x, y, z) -> {
            var p = new BlockPos(x, y, z);
            if (p.equals(root)) return CrystalCaves.Block.ROCK;
            if (p.equals(eye) || p.equals(eye.below())) return CrystalCaves.Block.AIR;
            return CrystalCaves.Block.SHELL;
        }, 48, seed, Blocks.STONE);
    }

    @Test void sealedHarvestOnEveryBearing() {
        for (var into : Direction.Plane.HORIZONTAL) {
            var c = wall(EYE, into);
            var cap = EYE.relative(into);
            var heart = cap.relative(into);
            var pocket = find(c, EYE, null, 23);
            assertNotNull(pocket);
            assertEquals(cap, pocket.cap());
            assertEquals(pocket, find(c, EYE, null, 23));
            pocket.place(c, Blocks.TUFF, Blocks.LARGE_AMETHYST_BUD);
            assertTrue(c.getBlockState(cap).is(Blocks.TUFF));
            assertTrue(c.getBlockState(EYE).isAir() && c.getBlockState(EYE.below()).isAir());
            var core = c.getBlockState(heart);
            assertEquals(into.getOpposite(), core.getValue(BlockStateProperties.FACING));
            assertFalse(core.getValue(BlockStateProperties.WATERLOGGED));
            for (var d : Direction.values()) {
                var q = heart.relative(d);
                assertTrue(c.getBlockState(q).isFaceSturdy(c, q, d.getOpposite()));
            }
            assertTrue(c.getBlockState(heart.relative(into)).is(Blocks.STONE));
            assertNull(find(c, EYE, null, 23));
        }
    }

    @Test void noSeamWrapOreWaterSupportsOrBlockedFaces() {
        var c = wall(EYE, Direction.EAST);
        assertTrue(CrystalPockets.owner(-.5, -.5, c));
        assertFalse(CrystalPockets.owner(-16.5, -.5, c));
        assertNull(find(c, EYE, EYE.east().above(), 1));
        for (var p : new BlockPos[]{EYE, EYE.below(), EYE.below(2), EYE.east(), EYE.east(2),
                EYE.east(3), EYE.east().north(), EYE.east(2).below()}) {
            var old = c.getBlockState(p);
            for (var veto : new net.minecraft.world.level.block.Block[]{Blocks.DIAMOND_ORE, Blocks.WATER,
                    Blocks.BUDDING_AMETHYST, Blocks.BRICKS}) {
                c.setBlockState(p, veto.defaultBlockState(), 0);
                assertNull(find(c, EYE, null, 1));
                assertTrue(c.getBlockState(p).is(veto));
            }
            c.setBlockState(p, old, 0);
        }
        // ProtoChunk wraps local indices, so a missing owner check would read the opposite edge.
        for (var into : Direction.Plane.HORIZONTAL) {
            var near = EYE.relative(into, into.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 5 : 6);
            assertNull(find(wall(near, into), near, null, 1));
        }
    }

    @Test void rareRollAndIrregularFaces() {
        var c = wall(EYE, Direction.EAST);
        var forms = new HashSet<BlockPos>();
        int rolls = 0, rare = 0;
        for (long seed = 0; seed < 2048; seed++) if (CrystalPockets.selected(seed)) {
            rolls++;
            var pocket = find(c, EYE, null, seed);
            forms.add(pocket.tail());
            pocket.place(c, Blocks.TUFF, Blocks.LARGE_AMETHYST_BUD);
            var core = c.getBlockState(EYE.east(2));
            if (core.is(Blocks.AMETHYST_CLUSTER)) rare++;
            else assertTrue(core.is(Blocks.LARGE_AMETHYST_BUD));
            for (int i = 1; i <= 2; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++)
                c.setBlockState(EYE.offset(i, j, k), Blocks.STONE.defaultBlockState(), 0);
        }
        assertTrue(rolls > 400 && rolls < 620);
        assertTrue(rare > 25 && rare < 100);
        assertEquals(8, forms.size());
    }
}
