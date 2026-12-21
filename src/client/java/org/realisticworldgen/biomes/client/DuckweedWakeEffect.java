package org.realisticworldgen.biomes.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirEffect;
import org.realisticworldgen.fabric.DuckweedWake;
import org.realisticworldgen.fabric.WorldgenContent;

/** RL-40. Share one wake budget between the rider and observers on the bank. */
final class DuckweedWakeEffect implements AirEffect {
    private DuckweedWake wake;
    private int cursor;
    private int side = 1;

    @Override public String name() { return "duckweed wake"; }

    @Override public double want(Air.State state) {
        wake = null;
        if (state.particles == ParticleStatus.MINIMAL || state.underwater || state.player.isSpectator()) return 0;
        var mount = state.player.getVehicle();
        int remaining = 2;
        if (mount instanceof AbstractBoat boat && crossing(state, boat)) {
            wake = sample(state, boat);
            remaining--;
        }
        // Air already gathers at most 40 nearby entities. Rotate the starting point so a boat on
        // bare water can't permanently mask another. Keep only the index across ticks and levels.
        if (wake == null && (state.time & 1) == 0) {
            int size = state.entities.size();
            for (int i = 0; i < size && remaining > 0; i++) {
                if (cursor >= size) cursor = 0;
                var entity = state.entities.get(cursor++);
                if (entity == mount || !(entity instanceof AbstractBoat boat)
                        || state.distanceSqr(boat.getX(), boat.getY(), boat.getZ()) > 16 * 16
                        || !crossing(state, boat)) continue;
                remaining--;
                wake = sample(state, boat);
                if (wake != null) break;
            }
        }
        return wake == null ? 0 : state.particles == ParticleStatus.DECREASED ? 1 : 2;
    }

    private static boolean crossing(Air.State state, AbstractBoat boat) {
        return !boat.isRemoved() && boat.level() == state.level
                && DuckweedWake.moving(boat.getX() - boat.xo, boat.getZ() - boat.zo)
                && boat.isInWater() && !boat.isUnderWater() && !boat.isInvisibleTo(state.player);
    }

    private static DuckweedWake sample(Air.State state, AbstractBoat boat) {
        return DuckweedWake.sample(state.level.getChunkSource()::getChunkNow, WorldgenContent.DUCKWEED,
                boat.getX(), boat.getY(), boat.getZ(), boat.getX() - boat.xo, boat.getZ() - boat.zo);
    }

    @Override public void emit(Air.State state, double share) {
        int n = Air.count(state, share);
        for (int i = 0; i < n; i++) {
            Minecraft.getInstance().particleEngine.add(new Fleck(state.level, wake, side));
            side = -side;
        }
    }

    private static final class Fleck extends TerrainParticle {
        private final DuckweedWake wake;
        private final int side;
        private final float u, v;

        Fleck(ClientLevel level, DuckweedWake wake, int side) {
            super(level, wake.x() + side * wake.sideX() * DuckweedWake.offset(0), wake.pos().getY() + .055,
                    wake.z() + side * wake.sideZ() * DuckweedWake.offset(0), 0, 0, 0, wake.film(), wake.pos());
            this.wake = wake;
            this.side = side;
            lifetime = wake.ticks();
            // Some vanilla 4x4 crops of this sparse sprite are completely transparent.
            // Each of these four 6x6 regions has leaves in every animation frame.
            u = side > 0 ? .125F : .5F;
            v = random.nextBoolean() ? .125F : .5F;
            quadSize = .13F;
        }

        @Override protected float getU0() { return sprite.getU(u + .375F); }
        @Override protected float getU1() { return sprite.getU(u); }
        @Override protected float getV0() { return sprite.getV(v); }
        @Override protected float getV1() { return sprite.getV(v + .375F); }

        @Override public void tick() {
            if (++age > lifetime) {
                remove();
                return;
            }
            xo = x;
            yo = y;
            zo = z;
            double t = (double) age / lifetime;
            double offset = side * DuckweedWake.offset(t);
            setPos(wake.x() + wake.sideX() * offset, wake.pos().getY() + .055 + .32 * t * (1 - t),
                    wake.z() + wake.sideZ() * offset);
        }
    }
}
