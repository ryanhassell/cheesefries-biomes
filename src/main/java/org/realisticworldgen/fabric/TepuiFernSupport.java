package org.realisticworldgen.fabric;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class TepuiFernSupport {
    private static final TagKey<Block> LEDGE = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:tepui_fern_support"));

    private TepuiFernSupport() {}

    // TepuiBlocks lays ferns directly on ledges. Bone meal checks the larger plant's support first.
    public static boolean accepts(Block plant, BlockState floor) {
        return (plant == Blocks.FERN || plant == Blocks.LARGE_FERN) && floor.is(LEDGE);
    }
}
