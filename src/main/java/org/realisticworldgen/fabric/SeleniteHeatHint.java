package org.realisticworldgen.fabric;

import java.util.WeakHashMap;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Explain the existing food cost when someone actually mines a crystal in the hot chamber. */
public final class SeleniteHeatHint implements ModInitializer {
    private static final Identifier CAVE = Identifier.parse("realistic_worldgen:crystal_caves");
    private static final int QUIET_TICKS = 2 * 60 * 20;

    @Override public void onInitialize() {
        var next = new WeakHashMap<ServerPlayer, Long>();
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, old, entity) -> {
            if (!(old.getBlock() instanceof SeleniteBlock || old.getBlock() instanceof SeleniteClusterBlock)
                    || !(player instanceof ServerPlayer miner) || !(level instanceof ServerLevel server)
                    || !miner.isAlive() || miner.isCreative() || miner.isSpectator()
                    || server.getDifficulty() == Difficulty.PEACEFUL) return;
            long now = server.getGameTime();
            if (now < next.getOrDefault(miner, 0L)) return;

            // A player reaching in from the cooler side is outside CrystalCaveHeat's footprint.
            if (!inChamber(miner.blockPosition(), pos, server.getChunkSource()::getChunkNow)) return;

            miner.sendOverlayMessage(Component.translatable("message.cheesefries_biomes.selenite_heat",
                    Component.translatable("biome.realistic_worldgen.crystal_caves").withStyle(ChatFormatting.YELLOW)));
            next.put(miner, now + QUIET_TICKS);
        });
    }

    interface Loaded { ChunkAccess at(int x, int z); }

    static boolean inChamber(BlockPos feet, BlockPos mined, Loaded loaded) {
        var here = loaded.at(feet.getX() >> 4, feet.getZ() >> 4);
        if (!inside(here, feet)) return false;
        var there = ChunkPos.pack(feet) == ChunkPos.pack(mined) ? here
                : loaded.at(mined.getX() >> 4, mined.getZ() >> 4);
        return inside(there, mined);
    }

    private static boolean inside(ChunkAccess chunk, BlockPos pos) {
        return chunk != null && chunk.getPos().pack() == ChunkPos.pack(pos)
                && chunk.getBiome(pos.getX(), pos.getY(), pos.getZ()).is(CAVE);
    }
}
