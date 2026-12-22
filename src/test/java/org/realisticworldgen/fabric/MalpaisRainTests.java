package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MalpaisRainTests {
    @Test void sparseEvenOnAnEntireFreshPlain() {
        var feet = new BlockPos(-1, 97, 8);
        var sites = new HashSet<BlockPos>();
        int full = 0, reduced = 0, light = 0;
        for (long tick = 0; tick < 2400; tick++) {
            assertNull(MalpaisRain.probe(feet, tick, ParticleStatus.MINIMAL, 1, 0));
            assertNull(MalpaisRain.probe(feet, tick, ParticleStatus.ALL, 0, 0));
            assertNull(MalpaisRain.probe(feet, tick, ParticleStatus.ALL, 1, .1F));
            var p = MalpaisRain.probe(feet, tick, ParticleStatus.ALL, 1, 0);
            if (p != null) {
                assertTrue(p.distSqr(feet) >= 4 && p.distSqr(feet) <= 64);
                sites.add(p);
                full++;
            }
            if (MalpaisRain.probe(feet, tick, ParticleStatus.DECREASED, 1, 0) != null) reduced++;
            if (MalpaisRain.probe(feet, tick, ParticleStatus.ALL, .1F, 0) != null) light++;
        }
        assertTrue(full > 150 && full <= 300 && sites.size() > 80);
        assertTrue(reduced > 50 && reduced < full && light > 20 && light < full);
    }

    @Test void onlyExposedFlowSkinInTheLoadedNamedColumn() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var plain = survey.biomes.get(MalpaisRain.MALPAIS).orElseThrow();
        var cone = survey.biomes.get(Identifier.parse("realistic_worldgen:volcano")).orElseThrow();
        var c = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(80, 32),
                PalettedContainerFactory.create(survey.biomes), null);
        c.fillBiomes((x,y,z) -> plain);
        c.setPersistedStatus(ChunkStatus.FEATURES);
        var p = new BlockPos(-1, 97, 8);
        var cap = Blocks.POLISHED_BASALT; // Stand-in for the registered pahoehoe block in a vanilla bootstrap.
        c.setBlockState(p.below(2), Blocks.SMOOTH_BASALT.defaultBlockState(), 0);
        c.setBlockState(p.below(), cap.defaultBlockState(), 0);
        assertEquals(p, MalpaisRain.impact(c, p, cap));
        assertNull(MalpaisRain.impact(null, p, cap));
        assertNull(MalpaisRain.impact(c, p.east(16), cap));
        assertNull(MalpaisRain.impact(c, p.above(5), cap));
        for (var cover : List.of(Blocks.SNOW.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true),
                Blocks.OAK_LEAVES.defaultBlockState(), Blocks.STONE.defaultBlockState())) {
            c.setBlockState(p.above(2), cover, 0);
            assertNull(MalpaisRain.impact(c, p, cap));
            c.setBlockState(p.above(2), Blocks.AIR.defaultBlockState(), 0);
        }
        c.setBlockState(p.below(2), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(MalpaisRain.impact(c, p, cap));
        c.setBlockState(p.below(2), Blocks.SMOOTH_BASALT.defaultBlockState(), 0);
        c.setBlockState(p.below(), Blocks.SMOOTH_BASALT.defaultBlockState(), 0);
        assertNull(MalpaisRain.impact(c, p, cap));
        c.setBlockState(p.below(), cap.defaultBlockState(), 0);
        assertEquals(p, MalpaisRain.impact(c, p, cap));
        c.fillBiomes((x,y,z) -> cone);
        assertNull(MalpaisRain.impact(c, p, cap));
    }
}
