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

/** Open a single green shrub without changing the surrounding moor. */
public final class HeatherBloom {
    private static final TagKey<Block> CULTIVATED = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:cultivated_heather"));

    private HeatherBloom() {}

    public static boolean nectar(BlockState state) {
        // Saved and newly generated OLD shrubs use the same open flowers as FLOWERING.
        return state.getValueOrElse(HeatherBlock.STAGE, Stage.GREEN) != Stage.GREEN && state.is(CULTIVATED);
    }

    // Never spend bone meal to turn a visible bloom back into a green shrub.
    public static Stage next(BlockState state, BonemealSource source) {
        return source == BonemealSource.INTERACTION
                && state.getValueOrElse(HeatherBlock.STAGE, Stage.FLOWERING) == Stage.GREEN
                && state.is(CULTIVATED) ? Stage.FLOWERING : null;
    }

    public static void fertilize(LevelAccessor level, BlockPos pos, BlockState state, BonemealSource source) {
        var next = next(state, source);
        if (next != null && level.getBlockState(pos) == state && state.canSurvive(level, pos))
            level.setBlockAndUpdate(pos, state.setValue(HeatherBlock.STAGE, next));
    }
}
