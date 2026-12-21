package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DuckweedWakeTests {
    @Test void onlyARealCrossingOfFloatingFilmBids() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var palette = PalettedContainerFactory.create(survey.biomes);
        var chunk = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32), palette, null);
        var pos = new BlockPos(-1, 145, 8);
        // A distinct stand-in keeps the vanilla test registry untouched.
        var film = Blocks.MOSS_CARPET;
        chunk.setBlockState(pos, film.defaultBlockState(), 0);
        DuckweedWake.Loaded west = (x, z) -> x == -1 && z == 0 ? chunk : null;
        for (var support : List.of(Blocks.AIR, Blocks.ICE, Blocks.OAK_PLANKS, Blocks.LAVA)) {
            chunk.setBlockState(pos.below(), support.defaultBlockState(), 0);
            assertNull(DuckweedWake.sample(west, film, .1, 144.5, 8.5, .25, 0));
        }
        chunk.setBlockState(pos.below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 2), 0);
        assertNull(DuckweedWake.sample(west, film, .1, 144.5, 8.5, .25, 0));
        chunk.setBlockState(pos.below(), Blocks.WATER.defaultBlockState(), 0);
        assertNull(DuckweedWake.sample((x,z) -> null, film, .1, 144.5, 8.5, .25, 0));
        assertNull(DuckweedWake.sample(west, film, .1, 145.5, 8.5, .25, 0));
        assertNull(DuckweedWake.sample(west, film, .1, 144.5, 8.5, -.25, 0));
        for (double speed : List.of(.06, .10, .20, .25, .4, .65)) {
            var wake = DuckweedWake.sample(west, film, .1, 144.5, 8.5, speed, 0);
            assertEquals(pos, wake.pos());
            assertSame(film.defaultBlockState(), wake.film());
            assertEquals(1, wake.sideZ(), 1e-9);
            assertEquals(0, wake.sideX(), 1e-9);
            assertTrue(wake.ticks() <= 20 && speed * wake.ticks() <= 2);
            if (speed >= .10) assertTrue(speed * (wake.ticks() + 1) > 2);
        }
        assertSame(film.defaultBlockState(), chunk.getBlockState(pos));
        assertSame(Blocks.WATER.defaultBlockState(), chunk.getBlockState(pos.below()));
        for (var other : List.of(Blocks.LILY_PAD, Blocks.AIR, Blocks.OAK_PLANKS)) {
            chunk.setBlockState(pos, other.defaultBlockState(), 0);
            assertNull(DuckweedWake.sample(west, film, .1, 144.5, 8.5, .25, 0));
        }
    }

    @Test void interpolatedBoatsUseHorizontalTravelInEitherDirection() {
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            assertTrue(DuckweedWake.moving(.25 * dx, .25 * dz));
            assertFalse(DuckweedWake.moving(.05 * dx, .05 * dz));
            assertFalse(DuckweedWake.moving(.7 * dx, .7 * dz));
        }
        assertFalse(DuckweedWake.moving(.5, .5));
        assertTrue(DuckweedWake.moving(.05, .05));
    }

    @Test void ignoreJitterAndCorrectionsBeforeLookingAtTheWorld() {
        for (double speed : List.of(0., .05, .7, 16., Double.NaN))
            assertNull(DuckweedWake.sample((x,z) -> fail("unexpected lookup"), null, 0, 0, 0, speed, 0));
        assertTrue(DuckweedWake.offset(.4) > DuckweedWake.offset(0));
        for (int i = 0; i <= 100; i++) {
            double offset = DuckweedWake.offset(i / 100.);
            assertTrue(offset >= 0 && offset < .7);
        }
        assertEquals(0, DuckweedWake.offset(1), 1e-9);
    }
}
