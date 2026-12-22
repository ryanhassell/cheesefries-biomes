package org.realisticworldgen.biomes.client;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirEffect;
import org.realisticworldgen.fabric.BubbleLakeIce;
import org.realisticworldgen.fabric.BubbleLakeSeep;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.planet.Noise;

public final class BubbleLakeVoice implements ClientModInitializer, AirEffect {
    private BubbleLakeSeep seep;
    private long started;
    private long lastPlayed = Long.MIN_VALUE;

    @Override public void onInitializeClient() {
        Air.install(this, new MoorBirdVoice(), new DeltaVoice(), new DuckweedWakeEffect());
    }

    @Override public String name() { return "singing lake ice"; }
    @Override public double cap() { return 1; }

    @Override public double want(Air.State state) {
        int pulse = BubbleLakeSeep.pulse(state.time, state.particles);
        if (pulse < 0 || state.biome == null || state.player.isSpectator()
                || (state.underground && !state.underwater)) return 0;
        // A viewer on the bank may be outside the biome. Check the actual water column.
        BlockPos pos;
        if (pulse == 0) {
            seep = null;
            started = state.time;
            pos = BubbleLakeSeep.candidate(state.player.getBlockX(), state.player.getBlockY(),
                    state.player.getBlockZ(), state.time);
        } else {
            if (seep == null || state.time - started != 2 * pulse) return 0;
            pos = seep.surface();
        }
        if (pos == null || state.distanceSqr(pos.getX()+.5, pos.getY(), pos.getZ()+.5) > 16*16
                || !Air.inSight(state, pos.getX()+.5, pos.getY(), pos.getZ()+.5)) return 0;
        // Revalidate each pulse so newly formed ice and unloaded columns end the trail.
        var current = BubbleLakeSeep.sample(state.level.getChunkSource()::getChunkNow, pos);
        if (pulse != 0 && !seep.equals(current)) seep = null;
        else seep = current;
        return seep == null ? 0 : 1;
    }

    @Override public void emit(Air.State state, double share) {
        if (seep == null || Air.count(state, share) == 0) return;
        var pos = seep.surface();
        double offset = .08 * (Noise.unit(pos.asLong() ^ state.time) - .5);
        Air.draw(state, ParticleTypes.BUBBLE, pos.getX() + .5 + offset,
                seep.height((int) (state.time - started) / 2), pos.getZ() + .5 - offset, 0, .24, 0);
    }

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
