package org.realisticworldgen.fabric;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** River Life §3.13. Both saved OPEN values now represent blooming water lilies. */
public final class WaterLilyNectar {
    private static final TagKey<Block> LILIES = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:nectar_water_lilies"));

    private WaterLilyNectar() {}

    // The bee hook already checks the block type. Packs can still opt out via the tag.
    public static boolean available(BlockState state) {
        return state.is(LILIES);
    }
}
