package org.realisticworldgen.fabric;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Fabric also reports GENERATE when a saved full chunk finishes a biome upgrade. */
public interface DecorationOrigin {
    boolean biomes$firstCompletion();

    static boolean allows(LevelChunk chunk) {
        return chunk instanceof DecorationOrigin origin && origin.biomes$firstCompletion();
    }

    static boolean fresh(ProtoChunk source) {
        // The 26.3 biome rerun advances straight to its saved target and clears
        // retrogen. Check the source before conversion makes every chunk FULL.
        return source.getHighestGeneratedStatus().isBefore(ChunkStatus.FULL);
    }
}
