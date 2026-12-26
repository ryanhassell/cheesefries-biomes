package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.WindCombedGrassBlock.Heading;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class SteppeBearingTests {
    @Test void onlyAnOrdinaryCompassWithFreeOffhand() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // Standalone bootstrap precedes data-pack item component binding.
        for (var item : List.of(Items.COMPASS, Items.MAP, Items.RECOVERY_COMPASS)) {
            var holder = item.builtInRegistryHolder();
            if (!holder.areComponentsBound()) holder.bindComponents(DataComponents.COMMON_ITEM_COMPONENTS);
        }
        var compass = new ItemStack(Items.COMPASS);
        assertTrue(SteppeBearing.accepts(compass, ItemStack.EMPTY));
        assertFalse(SteppeBearing.accepts(compass, new ItemStack(Items.MAP)));
        assertFalse(SteppeBearing.accepts(new ItemStack(Items.RECOVERY_COMPASS), ItemStack.EMPTY));
        assertFalse(SteppeBearing.accepts(ItemStack.EMPTY, compass));
        compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), true));
        assertFalse(SteppeBearing.accepts(compass, ItemStack.EMPTY));
    }

    @Test void signedCornerNeedsExposedRootsAndTheActualSteppe() throws IOException {
        var survey = new BiomeSurvey(ROOT);
        var steppe = survey.biomes.get(Identifier.parse("realistic_worldgen:gale_steppe")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json"));
        var source = survey.decode(preset).getBiomeSource();
        var chunk = new ProtoChunk(new ChunkPos(-1, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(128, 32),
                PalettedContainerFactory.create(survey.biomes), null);
        chunk.fillBiomes((x, y, z) -> steppe);
        chunk.setPersistedStatus(ChunkStatus.FEATURES);
        var pos = new BlockPos(-1, 145, 0);
        chunk.setBlockState(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 0);
        chunk.setBlockState(pos, Blocks.SHORT_DRY_GRASS.defaultBlockState(), 0);
        assertNull(SteppeBearing.read(source, null, pos));
        assertNull(SteppeBearing.read(source, chunk, pos));
        // Stock registry fixture: supply the eight lean states after the custom block check.
        for (var lean : Heading.values()) {
            var line = SteppeBearing.bearing(source, chunk, pos, lean);
            var text = assertInstanceOf(TranslatableContents.class, line.getContents());
            assertEquals("message.realistic_worldgen.steppe_bearing", text.getKey());
            var arg = assertInstanceOf(Component.class, text.getArgs()[0]);
            assertEquals("block.realistic_worldgen.anemometer." + lean.getSerializedName(),
                    assertInstanceOf(TranslatableContents.class, arg.getContents()).getKey());
        }
        chunk.setBlockState(pos.above(3), Blocks.GLASS.defaultBlockState(), 0);
        assertNull(SteppeBearing.bearing(source, chunk, pos, Heading.E));
        chunk.setBlockState(pos.above(3), Blocks.AIR.defaultBlockState(), 0);
        chunk.setBlockState(pos.below(), Blocks.OAK_PLANKS.defaultBlockState(), 0);
        assertNull(SteppeBearing.bearing(source, chunk, pos, Heading.E));
        chunk.setBlockState(pos.below(), Blocks.COARSE_DIRT.defaultBlockState(), 0);
        assertNotNull(SteppeBearing.bearing(source, chunk, pos, Heading.E));
        chunk.fillBiomes((x, y, z) -> plains);
        assertNull(SteppeBearing.bearing(source, chunk, pos, Heading.E));
    }
}
