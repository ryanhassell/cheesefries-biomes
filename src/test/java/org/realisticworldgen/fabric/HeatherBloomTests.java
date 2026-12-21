package org.realisticworldgen.fabric;

import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.HeatherBlock.Stage;
import static org.junit.jupiter.api.Assertions.*;

class HeatherBloomTests {
    @Test void onlyGreenHeatherNeedsBoneMealAndBothBloomingStagesOfferNectar() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var data = BiomePackTests.read(BiomePackTests.ROOT.resolve(
                "data/cheesefries_biomes/tags/block/cultivated_heather.json"));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow();
        assertFalse(tag.replace());
        assertEquals(1, tag.entries().size());
        assertEquals("realistic_worldgen:heather", data.getAsJsonArray("values").get(0).getAsString());

        for (var stage : Stage.values()) {
            var stem = plant(stage, true);
            // Both OLD and FLOWERING display heather_flowering, including on saved moors.
            assertEquals(stage == Stage.OLD || stage == Stage.FLOWERING, HeatherBloom.nectar(stem), stage.name());
            assertNull(HeatherBloom.next(stem, BonemealSource.MOB));
            var disabled = plant(stage, false);
            assertFalse(HeatherBloom.nectar(disabled));
            assertNull(HeatherBloom.next(disabled, BonemealSource.INTERACTION));
            var next = HeatherBloom.next(stem, BonemealSource.INTERACTION);
            switch (stage) {
                case GREEN -> assertEquals(Stage.FLOWERING, next);
                case OLD, FLOWERING -> assertNull(next, stage.name());
            }
        }
        assertFalse(HeatherBloom.nectar(Blocks.FERN.defaultBlockState()));
        assertNull(HeatherBloom.next(Blocks.FERN.defaultBlockState(), BonemealSource.INTERACTION));
    }

    // Exercise the paired block's exact state property without registering anything in the vanilla test registry.
    private static BlockState plant(Stage stage, boolean enabled) {
        return new BlockState(Blocks.AIR, new Property<?>[]{HeatherBlock.STAGE}, new Comparable<?>[]{stage}) {
            @Override public boolean is(TagKey<Block> tag) {
                return enabled && tag.location().equals(Identifier.parse("cheesefries_biomes:cultivated_heather"));
            }
        };
    }
}
