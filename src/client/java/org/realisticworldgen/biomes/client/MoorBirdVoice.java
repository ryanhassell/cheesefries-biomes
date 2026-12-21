package org.realisticworldgen.biomes.client;

import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirEffect;
import org.realisticworldgen.fabric.MoorBirdCall;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.planet.Noise;

/** Spring mornings on the moor. Worldgen already voices the bog at twilight. */
final class MoorBirdVoice implements AirEffect {
    @Override public String name() { return "moor bird"; }
    @Override public double want(Air.State state) { return 0; }
    @Override public void emit(Air.State state, double share) {}

    @Override public void voice(Air.State state) {
        if (!state.skyOpen || state.underwater || state.underground
                || !MoorBirdCall.due(state.time, state.timeOfDay, state.season, state.night,
                        Math.max(state.thunder, Math.max(state.rain, state.snow)))
                || state.biome == null || !state.biome.is(MoorBirdCall.MOOR) || state.player.isSpectator()) return;
        var source = MoorBirdCall.source(state.level.getChunkSource()::getChunkNow, state.player.blockPosition(),
                state.time, WorldgenContent.SPHAGNUM_MOSS, WorldgenContent.RED_SPHAGNUM, WorldgenContent.PEAT);
        if (source == null) return;
        float pitch = .96F + .08F * (float) Noise.unit(state.time ^ 0xB17D5L);
        Air.speak(state, "ambient.peat_bog.bird", source.getX() + .5, source.getY() + .5, source.getZ() + .5,
                .45F, pitch);
    }
}
