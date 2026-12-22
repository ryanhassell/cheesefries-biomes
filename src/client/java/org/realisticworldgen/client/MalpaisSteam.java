package org.realisticworldgen.client;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.MalpaisRain;
import org.realisticworldgen.fabric.VolcanoContent;
import org.realisticworldgen.fabric.WorldgenContent;

/** A brief wisp where rain actually lands. Shares the existing steam toggle and Air budget. */
public final class MalpaisSteam implements ClientModInitializer, AirEffect {
    private BlockPos strike;

    @Override public void onInitializeClient() { Air.install(this); }
    @Override public String name() { return "rain on fresh malpais"; }
    @Override public double cap() { return 1; }

    @Override public double want(Air.State s) {
        strike = null;
        if (s.time % 8 != 0 || !s.skyOpen || s.underwater || s.underground || s.biome == null
                || !s.biome.is(MalpaisRain.MALPAIS) || s.player.isSpectator()) return 0;
        var probe = MalpaisRain.probe(s.player.blockPosition(), s.time, s.particles, s.rain, s.snow);
        if (probe == null || !ParticleSettings.enabled(WorldgenContent.SPRING_STEAM)) return 0;
        var chunk = s.level.getChunkSource().getChunkNow(probe.getX() >> 4, probe.getZ() >> 4);
        var pos = MalpaisRain.impact(chunk, probe, VolcanoContent.PAHOEHOE_BASALT);
        if (pos == null) return 0;
        // Air.draw can force far particles for valley-scale effects. Keep steam local to the active camera.
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        double x = pos.getX() + .5, y = pos.getY() + .05, z = pos.getZ() + .5;
        if (!camera.isInitialized() || !(camera.position().distanceToSqr(x, y, z) <= Air.CULL * Air.CULL)
                || !Air.inSight(s, x, y, z)
                || !AtmosphereSky.rainImpact(s, pos, false)) return 0;
        strike = pos;
        return 1;
    }

    @Override public void emit(Air.State s, double share) {
        if (strike == null || Air.count(s, share) == 0) return;
        var drift = PlumeWind.velocity(s.windX, s.windZ, .4);
        Air.draw(s, WorldgenContent.SPRING_STEAM, strike.getX() + .5, strike.getY() + .05,
                strike.getZ() + .5, drift.x(), .04, drift.z());
    }
}
