package org.realisticworldgen.fabric;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class ProteaNectar {
    private static final TagKey<Block> NECTAR = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:nectar_proteas"));

    private ProteaNectar() {}

    // A seedling, bare stem and open flower share a block ID. A block tag alone would admit all three.
    public static boolean available(BlockState state) {
        return state.getValueOrElse(ProteaBlock.PART, ProteaBlock.Part.BASE) == ProteaBlock.Part.HEAD
                && state.is(NECTAR);
    }
}
