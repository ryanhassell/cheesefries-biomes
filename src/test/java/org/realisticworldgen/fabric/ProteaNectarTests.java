package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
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

class ProteaNectarTests {
    @Test void onlyTaggedFlowerHeadsOfferNectar() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var path = BiomePackTests.ROOT.resolve("data/cheesefries_biomes/tags/block/nectar_proteas.json");
        var json = JsonParser.parseString(Files.readString(path));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertFalse(tag.replace());
        assertEquals(1, tag.entries().size());
        assertEquals("realistic_worldgen:protea", json.getAsJsonObject().getAsJsonArray("values").get(0).getAsString());

        for (var part : ProteaBlock.Part.values()) {
            assertEquals(part == ProteaBlock.Part.HEAD, ProteaNectar.available(plant(part, true)), part.toString());
            assertFalse(ProteaNectar.available(plant(part, false)), part.toString());
        }
        assertFalse(ProteaNectar.available(Blocks.AIR.defaultBlockState()));
    }

    // Use the paired plant's real property without registering blocks in the shared vanilla test registry.
    private static BlockState plant(ProteaBlock.Part part, boolean enabled) {
        return new BlockState(Blocks.AIR, new Property<?>[]{ProteaBlock.PART}, new Comparable<?>[]{part}) {
            @Override public boolean is(TagKey<Block> tag) {
                return enabled && tag.location().equals(Identifier.parse("cheesefries_biomes:nectar_proteas"));
            }
        };
    }
}
