package org.realisticworldgen.fabric;

import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Read the lean of one tuft against a compass. This is a landscape clue, not a live wind reading. */
final class SteppeBearing {
    void register() {
        // Holding use should not refresh the overlay every few ticks or give the compass an item cooldown.
        var next = new WeakHashMap<ServerPlayer, Long>();
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer reader && level instanceof ServerLevel server
                    && !reader.isSpectator() && hand == InteractionHand.MAIN_HAND
                    && accepts(reader.getMainHandItem(), reader.getOffhandItem())
                    && server.getGameTime() >= next.getOrDefault(reader, 0L)
                    && server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator) {
                var pos = hit.getBlockPos();
                var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                var hint = read(generator.getBiomeSource(), chunk, pos);
                if (hint != null) {
                    reader.sendOverlayMessage(hint);
                    next.put(reader, server.getGameTime() + 60);
                }
            }
            return InteractionResult.PASS;
        });
    }

    static boolean accepts(ItemStack main, ItemStack off) {
        return main.is(Items.COMPASS) && !main.has(DataComponents.LODESTONE_TRACKER) && off.isEmpty();
    }

    static Component read(BiomeSource source, ChunkAccess chunk, BlockPos pos) {
        if (chunk == null) return null;
        var state = chunk.getBlockState(pos);
        if (!(state.getBlock() instanceof WindCombedGrassBlock)) return null;
        return bearing(source, chunk, pos, state.getValue(WindCombedGrassBlock.HEADING));
    }

    static Component bearing(BiomeSource source, ChunkAccess chunk, BlockPos pos, WindCombedGrassBlock.Heading lean) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x, z) != y
                || !WindCombedGrassBlock.rootsNamed(chunk.getBlockState(pos.below()))
                || !SteppeOwls.namedSteppe(source, chunk.getBiome(x, y, z))) return null;
        return Component.translatable("message.realistic_worldgen.steppe_bearing",
                Component.translatable("block.realistic_worldgen.anemometer." + lean.getSerializedName()));
    }
}
