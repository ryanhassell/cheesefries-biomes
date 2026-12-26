package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.SeleniteHeatHint.inChamber;

class SeleniteHeatHintTests {
    private static ProtoChunk chunk(BiomeSurvey survey, int x) {
        var result = new ProtoChunk(new ChunkPos(x, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(-32, 64),
                PalettedContainerFactory.create(survey.biomes), null);
        result.setPersistedStatus(ChunkStatus.BIOMES);
        return result;
    }

    @Test void bothMinerAndCrystalMustBeInsideEvenInOneColumn() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var cave = survey.biomes.get(Identifier.parse("realistic_worldgen:crystal_caves")).orElseThrow();
        var other = survey.biomes.get(Biomes.DRIPSTONE_CAVES).orElseThrow();
        var here = chunk(survey, -1);
        here.fillBiomes((x, y, z) -> y < 0 ? cave : other);
        var feet = new BlockPos(-1, -2, 0);
        var reads = new ArrayList<Integer>();
        SeleniteHeatHint.Loaded loaded = (x, z) -> { reads.add(x); return here; };
        assertTrue(inChamber(feet, feet.above(), loaded));
        assertEquals(List.of(-1), reads);
        assertFalse(inChamber(feet, feet.above(2), loaded));
        assertFalse(inChamber(feet.above(2), feet, loaded));
    }

    @Test void onlyTheTwoLoadedChunksAcrossTheSignedEdge() throws IOException {
        var survey = new BiomeSurvey(BiomePackTests.ROOT);
        var cave = survey.biomes.get(Identifier.parse("realistic_worldgen:crystal_caves")).orElseThrow();
        var here = chunk(survey, -1);
        var there = chunk(survey, 0);
        here.fillBiomes((x, y, z) -> cave);
        there.fillBiomes((x, y, z) -> cave);
        var feet = new BlockPos(-1, -4, 0);
        var reads = new ArrayList<Integer>();
        SeleniteHeatHint.Loaded loaded = (x, z) -> {
            assertEquals(0, z);
            reads.add(x);
            return x == -1 ? here : there;
        };
        assertTrue(inChamber(feet, feet.east(), loaded));
        assertEquals(List.of(-1, 0), reads);
        assertFalse(inChamber(feet, feet.east(), (x, z) -> null));
        assertFalse(inChamber(feet, feet.east(), (x, z) -> x == -1 ? here : null));
        assertFalse(inChamber(feet, feet.east(), (x, z) -> here));
        var salt = survey.biomes.get(Identifier.parse("realistic_worldgen:salt_caves")).orElseThrow();
        there.fillBiomes((x, y, z) -> salt);
        assertFalse(inChamber(feet, feet.east(), loaded));
        assertFalse(inChamber(feet.east(), feet, loaded));
    }
}
