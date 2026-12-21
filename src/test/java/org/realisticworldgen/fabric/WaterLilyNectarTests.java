package org.realisticworldgen.fabric;

import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.RiverMargins;
import org.realisticworldgen.planet.Year;
import static org.junit.jupiter.api.Assertions.*;

class WaterLilyNectarTests {
    @Test void openFlowersOfEitherColourOfferNectarAndBudsDoNot() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var data = BiomePackTests.read(BiomePackTests.ROOT.resolve(
                "data/cheesefries_biomes/tags/block/nectar_water_lilies.json"));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow();
        assertFalse(tag.replace());
        assertEquals(1, tag.entries().size());
        assertEquals("realistic_worldgen:flowering_lily_pad", data.getAsJsonArray("values").get(0).getAsString());

        for (boolean pink : new boolean[]{false, true}) {
            for (boolean open : new boolean[]{false, true}) {
                assertEquals(open, WaterLilyNectar.available(lily(open, pink, true)));
                assertFalse(WaterLilyNectar.available(lily(open, pink, false)));
            }
            long summer = (long) (Year.SUMMER * Year.TICKS);
            assertTrue(WaterLilyNectar.available(lily(RiverMargins.bloomAt(summer, 45), pink, true)));
            assertFalse(WaterLilyNectar.available(lily(RiverMargins.bloomAt(summer, -45), pink, true)));
        }
        assertFalse(WaterLilyNectar.available(Blocks.LILY_PAD.defaultBlockState()));
        assertFalse(WaterLilyNectar.available(Blocks.OAK_TRAPDOOR.defaultBlockState()));
    }

    // Exercise the paired properties while leaving the shared vanilla registry untouched.
    private static BlockState lily(boolean open, boolean pink, boolean enabled) {
        var properties = new Property<?>[]{FloweringLilyPadBlock.OPEN, FloweringLilyPadBlock.PINK};
        return new BlockState(Blocks.AIR, properties, new Comparable<?>[]{open, pink}) {
            @Override public boolean is(TagKey<Block> tag) {
                return enabled && tag.location().equals(Identifier.parse("cheesefries_biomes:nectar_water_lilies"));
            }
        };
    }
}
