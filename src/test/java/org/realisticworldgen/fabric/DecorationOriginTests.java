package org.realisticworldgen.fabric;

import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.RetroGen;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DecorationOriginTests {
    private static PalettedContainerFactory factory;

    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var registry = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        registry.register(Biomes.PLAINS, new Biome.BiomeBuilder().temperature(.8F).downfall(.4F)
                .specialEffects(new BiomeSpecialEffects.Builder().waterColor(0).build())
                .generationSettings(BiomeGenerationSettings.EMPTY).mobSpawnSettings(MobSpawnSettings.EMPTY).build(),
                RegistrationInfo.BUILT_IN);
        registry.freeze();
        factory = PalettedContainerFactory.create(registry);
    }

    private static ProtoChunk chunk() {
        return new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32), factory, null);
    }

    private static ProtoChunk upgraded(String target, long inhabited) throws Exception {
        // MoveNoiseBiomesFix output for an old completed or partially generated chunk.
        var input = TagParser.parseCompoundFully("""
                {statuses_to_rerun:["minecraft:biomes"],target_status:"minecraft:%s"}
                """.formatted(target));
        var chunk = chunk();
        chunk.setInhabitedTime(inhabited);
        chunk.setPersistedStatus(ChunkStatus.NOISE_BIOMES);
        chunk.setRetroGen(RetroGen.CODEC.parse(NbtOps.INSTANCE, input).getOrThrow());
        chunk.setPersistedStatus(chunk.updateRetroGenStatus(ChunkStatus.BIOMES));
        return chunk;
    }

    @Test void oldFullChunksRemainProtectedAfterTheUpgradeFlagClears() throws Exception {
        for (long time : new long[]{0, 1200}) {
            var old = upgraded("full", time);
            assertSame(ChunkStatus.FULL, old.getPersistedStatus());
            assertNull(old.getRetroGen());
            assertFalse(DecorationOrigin.fresh(old));
        }
    }

    @Test void newAndResumedChunksStillDecorateAtFirstCompletion() throws Exception {
        var fresh = chunk();
        fresh.setPersistedStatus(ChunkStatus.SPAWN);
        assertTrue(DecorationOrigin.fresh(fresh));
        var resumed = upgraded("spawn", 0);
        assertSame(ChunkStatus.SPAWN, resumed.getPersistedStatus());
        assertTrue(DecorationOrigin.fresh(resumed));
    }
}
