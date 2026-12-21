package org.realisticworldgen.biomes.client;

import java.lang.ref.WeakReference;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirEffect;
import org.realisticworldgen.fabric.DeltaChannel;
import org.realisticworldgen.planet.Noise;

/** Local habitat cues, sharing the ambient sound budget with the other biomes. */
final class DeltaVoice implements AirEffect {
    private record Chorus(WeakReference<ClientLevel> level, long time, BlockPos first) {}
    private Chorus chorus;

    @Override public String name() { return "delta channels"; }
    @Override public double want(Air.State state) { return 0; }
    @Override public void emit(Air.State state, double share) {}

    @Override public void voice(Air.State state) {
        var pending = chorus;
        if (pending != null && (pending.level.get() != state.level || state.time < pending.time
                || state.time > pending.time + 80)) pending = chorus = null;
        boolean answer = pending != null && state.time == pending.time + 80;
        if (answer) chorus = null;
        long time = answer ? pending.time : state.time;
        if (!DeltaChannel.due(time, Math.max(state.rain, state.thunder)) || state.snow > 0 || state.freezing
                || !state.skyOpen || state.underwater || state.underground || state.biome == null
                || !state.biome.is(DeltaChannel.DELTA) || state.player.isSpectator()) return;
        var call = DeltaChannel.listen(state.level.getChunkSource()::getChunkNow, state.player.blockPosition(),
                time, state.timeOfDay, state.night, answer ? pending.first : null);
        if (call == null) return;
        var pos = call.source();
        double x = pos.getX() + .5, y = pos.getY() + .25, z = pos.getZ() + .5;
        float pitch = .96F + .08F * (float) Noise.unit(state.time ^ 0xDE17A4L);
        switch (call.cue()) {
            case WATER -> Air.speak(state, SoundEvents.WATER_AMBIENT, x, y, z, .32F, pitch);
            case BIRD -> Air.speak(state, "mob.kingfisher.whistle", x, y, z, .24F, pitch);
            case FROG -> {
                if (Air.speak(state, SoundEvents.FROG_AMBIENT, x, y, z, answer ? .22F : .30F,
                        pitch + (answer ? .15F : 0)) && !answer) {
                    chorus = new Chorus(new WeakReference<>(state.level), time, pos);
                }
            }
        }
    }
}
