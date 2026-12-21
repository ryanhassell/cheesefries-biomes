package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.gamerules.GameRules;
import org.realisticworldgen.planet.Noise;

/** SV-F2. A small fruiting beside freshly exposed roots on an existing bed of forest humus. */
public final class BeaverStumpFungi {
    private static final Identifier STUMP = Identifier.parse("realistic_worldgen:gnawed_stump");
    private static final TagKey<Biome> WOODS = TagKey.create(Registries.BIOME,
            Identifier.parse("cheesefries_biomes:mushroom_woods"));

    private BeaverStumpFungi() {}

    public static void afterFelling(LevelAccessor level, BlockPos stump, Direction fall) {
        if (!(level instanceof ServerLevel server) || !(server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator)
                || !server.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        var chunk = server.getChunkSource().getChunkNow(stump.getX() >> 4, stump.getZ() >> 4);
        if (chunk == null) return;
        var state = chunk.getBlockState(stump);
        if (!STUMP.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()))
                || !(state.getBlock().getStateDefinition().getProperty("gnaw") instanceof IntegerProperty gnaw)
                || state.getValue(gnaw) != 4) return;
        var pair = plan(chunk, stump, fall, server.getSeed());
        if (pair != null) pair.plant(server);
    }

    record Pair(BlockPos first, BlockPos second, BlockState cap) {
        void plant(LevelAccessor level) {
            if (!free(level, first) || !free(level, second)) return;
            if (level.setBlock(first, cap, Block.UPDATE_ALL) && free(level, second))
                level.setBlock(second, cap, Block.UPDATE_ALL);
        }

        private boolean free(LevelAccessor level, BlockPos pos) {
            return level.getWorldBorder().isWithinBounds(pos) && level.getBlockState(pos).is(Blocks.AIR)
                    && level.getBlockState(pos.below()).is(Blocks.PODZOL) && cap.canSurvive(level, pos);
        }
    }

    static Pair plan(ChunkAccess chunk, BlockPos stump, Direction fall, long seed) {
        // Keep the felling's RNG, sapling cell, chips and lying trunk completely independent.
        long key = Noise.mix(seed ^ stump.asLong() ^ 0x425646554e4749L);
        if (Noise.unit(key) >= .20 || fall.getAxis().isVertical()
                || !chunk.getAllStarts().isEmpty() || !chunk.getBlockEntitiesPos().isEmpty()) return null;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return null;
        int x = stump.getX(), y = stump.getY(), z = stump.getZ();
        if (y <= chunk.getMinY() || y >= chunk.getMaxY() || (x & 15) < 3 || (x & 15) > 12
                || (z & 15) < 3 || (z & 15) > 12) return null;
        var wood = chunk.getBiome(x, y, z);
        if (!wood.is(WOODS)) return null;
        var back = fall.getOpposite();
        var side = (key & 1) == 0 ? fall.getClockWise() : fall.getCounterClockWise();
        var first = stump.relative(back).relative(side);
        var second = first.relative(back);
        if (!bed(chunk, wood, first) || !bed(chunk, wood, second)) return null;
        return new Pair(first, second, ((key & 2) == 0 ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState());
    }

    private static boolean bed(ChunkAccess chunk, Holder<Biome> wood, BlockPos pos) {
        var soil = chunk.getBlockState(pos.below());
        return soil.is(Blocks.PODZOL) && soil.is(BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT)
                && chunk.getBlockState(pos).is(Blocks.AIR) && chunk.getBlockState(pos.above()).is(Blocks.AIR)
                && chunk.getBiome(pos.getX(), pos.getY(), pos.getZ()) == wood
                && chunk.getBiome(pos.getX(), pos.getY() - 1, pos.getZ()) == wood;
    }
}
