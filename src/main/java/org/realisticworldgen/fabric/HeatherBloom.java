package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.HeatherBlock.Stage;

/** Renew a single shrub without advancing a whole moor through its natural colour mosaic. */
public final class HeatherBloom {
    private static final TagKey<Block> CULTIVATED = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:cultivated_heather"));

    private HeatherBloom() {}

    public static boolean nectar(BlockState state) {
        return state.getValueOrElse(HeatherBlock.STAGE, Stage.GREEN) == Stage.FLOWERING && state.is(CULTIVATED);
    }

    // Rich earth and mobs use MOB. Only explicit bone meal can renew a brown stem or open green buds.
    public static Stage next(BlockState state, BonemealSource source) {
        if (source != BonemealSource.INTERACTION || !state.is(CULTIVATED)) return null;
        return switch (state.getValueOrElse(HeatherBlock.STAGE, Stage.FLOWERING)) {
            case OLD -> Stage.GREEN;
            case GREEN -> Stage.FLOWERING;
            case FLOWERING -> null;
        };
    }

    public static void fertilize(LevelAccessor level, BlockPos pos, BlockState state, BonemealSource source) {
        var next = next(state, source);
        if (next != null && level.getBlockState(pos) == state && state.canSurvive(level, pos))
            level.setBlockAndUpdate(pos, state.setValue(HeatherBlock.STAGE, next));
    }
}
