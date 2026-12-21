package org.realisticworldgen.biomes.client;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirEffect;
import org.realisticworldgen.fabric.BubbleLakeIce;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.planet.Noise;

public final class BubbleLakeVoice implements ClientModInitializer, AirEffect {
    private long lastPlayed = Long.MIN_VALUE;

    @Override public void onInitializeClient() {
        Air.install(this, new MoorBirdVoice(), new DeltaVoice(), new DuckweedWakeEffect());
    }

    @Override public String name() { return "singing lake ice"; }
    @Override public double want(Air.State state) { return 0; }
    @Override public void emit(Air.State state, double share) {}

    @Override public void voice(Air.State state) {
        if (!state.skyOpen || state.underwater || state.biome == null || !state.biome.is(BubbleLakeIce.LAKE)
                || !BubbleLakeIce.due(state.time, state.timeOfDay) || !BubbleLakeIce.rested(state.time, lastPlayed)
                || !state.player.onGround() || state.player.isPassenger() || state.player.isSpectator()) return;
        var ice = BlockPos.containing(state.x, state.player.getY() - .01, state.z);
        if (!BubbleLakeIce.supported(state.level.getChunkSource()::getChunkNow, ice, WorldgenContent.SEASONAL_ICE)) return;
        float pitch = BubbleLakeIce.MIN_PITCH + .24F * (float) Noise.unit(state.time ^ 0x1CE51ABL);
        if (Air.speak(state, SoundEvents.ICE_BLOCK_AMBIENT,
                ice.getX() + .5, ice.getY() + .5, ice.getZ() + .5, BubbleLakeIce.VOLUME, pitch)) {
            lastPlayed = state.time;
        }
    }
}
