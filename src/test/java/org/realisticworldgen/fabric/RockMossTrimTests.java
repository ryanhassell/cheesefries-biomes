package org.realisticworldgen.fabric;

import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RockMossTrimTests {
    @Test void clippingPreservesEveryOtherSheet() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var data = BiomePackTests.read(BiomePackTests.ROOT.resolve(
                "data/cheesefries_biomes/tags/block/trim_rock_moss.json"));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow();
        assertFalse(tag.replace());
        assertEquals(1, tag.entries().size());
        assertEquals("realistic_worldgen:rock_moss", data.getAsJsonArray("values").get(0).getAsString());

        // Exercise the same vanilla multiface shapes without modifying the shared test registry.
        var pos = new BlockPos(-16, 92, 15);
        var center = Vec3.atCenterOf(pos);
        int tested = 0;
        for (int mask = 1; mask < 64; mask++) {
            var state = Blocks.GLOW_LICHEN.defaultBlockState();
            var sides = MultifaceBlock.unpack((byte) mask);
            for (var side : sides) state = state.setValue(MultifaceBlock.getFaceProperty(side), true);
            for (var side : Direction.values()) {
                var hit = state.getShape(EmptyBlockGetter.INSTANCE, pos).clip(center, center.relative(side, 1), pos);
                if (!sides.contains(side)) {
                    assertNull(hit);
                    continue;
                }
                assertNotNull(hit);
                var cut = RockMossTrim.split(state, hit);
                if (sides.size() == 1) {
                    assertNull(cut);
                    continue;
                }
                assertNotNull(cut);
                assertEquals(state.setValue(MultifaceBlock.getFaceProperty(side), false), cut.remaining());
                assertEquals(1, MultifaceBlock.availableFaces(cut.removed()).size());
                assertTrue(MultifaceBlock.hasFace(cut.removed(), side));
                assertNull(RockMossTrim.split(cut.remaining(), hit));
                assertNull(RockMossTrim.split(state, hit.hitBorder()));
                assertNull(RockMossTrim.split(state, new BlockHitResult(hit.getLocation(), hit.getDirection(), pos, true)));
                var rim = new BlockHitResult(center.relative(side.getOpposite(), 0.5), hit.getDirection(), pos, false);
                assertNull(RockMossTrim.split(state, rim));
                tested++;
            }
        }
        assertEquals(186, tested);
    }
}
