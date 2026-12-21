package org.realisticworldgen.fabric;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** River Life §3.13. The existing lily tick opens each flower in its local season. */
public final class WaterLilyNectar {
    private static final TagKey<Block> LILIES = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:nectar_water_lilies"));

    private WaterLilyNectar() {}

    // Follow the visible petals, even while a pond is opening or closing one pad at a time.
    public static boolean available(BlockState state) {
        return state.getValueOrElse(FloweringLilyPadBlock.OPEN, false) && state.is(LILIES);
    }
}
