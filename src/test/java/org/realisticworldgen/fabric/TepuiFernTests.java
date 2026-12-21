package org.realisticworldgen.fabric;

import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.List;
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

import static org.junit.jupiter.api.Assertions.*;

class TepuiFernTests {
    @Test void ledgeSupportIsLimitedToFernsAndBothKindsOfQuartzite() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var json = BiomePackTests.read(BiomePackTests.ROOT.resolve(
                "data/cheesefries_biomes/tags/block/tepui_fern_support.json"));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertFalse(tag.replace());
        var members = json.getAsJsonArray("values").asList().stream().map(e -> e.getAsString()).sorted().toList();
        assertEquals(List.of("realistic_worldgen:crusted_quartzite", "realistic_worldgen:quartzite"), members);

        // Supply tag membership without registering mod blocks in the shared vanilla test process.
        var ledge = new BlockState(Blocks.STONE, new Property<?>[0], new Comparable<?>[0]) {
            @Override public boolean is(TagKey<Block> key) {
                return key.location().equals(Identifier.parse("cheesefries_biomes:tepui_fern_support"));
            }
        };
        for (var fern : List.of(Blocks.FERN, Blocks.LARGE_FERN)) {
            assertTrue(TepuiFernSupport.accepts(fern, ledge));
            assertFalse(TepuiFernSupport.accepts(fern, Blocks.QUARTZ_BLOCK.defaultBlockState()));
        }
        for (var other : List.of(Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.BUSH,
                Blocks.DANDELION, Blocks.OAK_SAPLING, Blocks.SWEET_BERRY_BUSH, Blocks.WHEAT)) {
            assertFalse(TepuiFernSupport.accepts(other, ledge));
        }
    }
}
