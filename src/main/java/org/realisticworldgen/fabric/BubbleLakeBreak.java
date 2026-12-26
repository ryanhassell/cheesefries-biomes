package org.realisticworldgen.fabric;

import java.util.List;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.planet.PlanetModel;

/** Breaking the winter lid of an existing bank seep releases a few bubbles to the breaker. */
final class BubbleLakeBreak {
    // The synchronous removal clears winter_ice before AFTER. Keep only this attempt,
    // never a level, player or chunk. A canceled or superseding break discards it.
    private record Opening(int player, BlockPos pos, BlockState ice) {}
    private Opening pending;

    void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, old, entity) -> {
            pending = null;
            if ((old.is(Blocks.ICE) || old.is(Blocks.BRITTLE_ICE) || old.getBlock() instanceof SeasonalIceBlock)
                    && level instanceof ServerLevel server && BubbleLakeSeep.siteAt(pos)
                    && server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator
                    && BubbleLakeSpawns.enabled(generator.getBiomeSource())) {
                var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk != null) remember(player.getId(), pos, old, SeasonalIceService.entries(chunk));
            }
            return true;
        });
        PlayerBlockBreakEvents.CANCELED.register((level, player, pos, old, entity) -> pending = null);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, old, entity) -> {
            if (pending == null || !(level instanceof ServerLevel server) || !(player instanceof ServerPlayer breaker)) return;
            int count = take(breaker.getId(), pos, old, breaker.clientInformation().particleStatus());
            if (count == 0 || !BubbleLakeSeep.opened(server.getChunkSource()::getChunkNow, pos)
                    || !(server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)
                    || !onLake(generator.model(), pos)) return;
            server.sendParticles(breaker, ParticleTypes.BUBBLE_POP, false, false,
                    pos.getX() + .5, pos.getY() + 1.05, pos.getZ() + .5, count, .13, .025, .13, .015);
        });
    }

    void remember(int player, BlockPos pos, BlockState old, List<WinterIce> entries) {
        pending = null;
        // Older weather ice had its own itemless block. Modern ice needs an exact position and phase.
        if (old.getBlock() instanceof SeasonalIceBlock) {
            pending = new Opening(player, pos.immutable(), old);
            return;
        }
        for (var ice : entries) {
            if (ice.at(pos) && old.is(ice.stage().solid() ? Blocks.ICE : Blocks.BRITTLE_ICE)) {
                pending = new Opening(player, pos.immutable(), old);
                return;
            }
        }
    }

    int take(int player, BlockPos pos, BlockState old, ParticleStatus particles) {
        var hit = pending;
        pending = null;
        if (hit == null || hit.player != player || !hit.pos.equals(pos) || hit.ice != old) return 0;
        return switch (particles) {
            case ALL -> 3;
            case DECREASED -> 1;
            case MINIMAL -> 0;
        };
    }

    // A lake biome can extend over the bank or a player-built pond on a different floor.
    private static boolean onLake(PlanetModel model, BlockPos pos) {
        int x = pos.getX(), z = pos.getZ();
        var column = model.column(x, z);
        int id = model.lakeAt(x, z, column.height());
        return id >= 0 && atSurface(pos.getY(), model.config.seaLevel(), column, model.lakes.lakes().get(id).level());
    }

    static boolean atSurface(int y, int sea, PlanetModel.Sample column, double spill) {
        return y > sea && y == spill && column.water() == spill && column.height() < spill
                && column.channelDistance() >= 1 && !Double.isFinite(column.fallingWater());
    }
}
