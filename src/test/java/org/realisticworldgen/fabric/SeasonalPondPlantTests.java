package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeasonalPondPlantTests {
    @Test void seasonalFreezeSupportsPadsWithoutChangingIceOrFrogRules() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var vanilla = tags(false);
        var enabled = tags(true);
        var ice = Identifier.parse("realistic_worldgen:seasonal_ice");
        assertNotNull(SeasonalIceBlock.class.getResource("/assets/realistic_worldgen/blockstates/seasonal_ice.json"));

        // Vanilla and flowering pads, and Worldgen duckweed, all consult the same block tag.
        var support = BlockTags.SUPPORTS_LILY_PAD.location();
        var expected = new HashSet<>(vanilla.get(support));
        assertTrue(expected.contains(Identifier.parse("minecraft:ice")));
        assertTrue(expected.add(ice));
        assertEquals(expected, new HashSet<>(enabled.get(support)));
        for (var tag : List.of(BlockTags.ICE, BlockTags.TRIGGERS_AMBIENT_ICE_BLOCK_SOUNDS,
                BlockTags.SUPPORTS_FROGSPAWN, BlockTags.FROG_PREFER_JUMP_TO))
            assertEquals(vanilla.get(tag.location()), enabled.get(tag.location()), tag.toString());
    }

    // Resolve by ID because headless vanilla bootstrap does not register Worldgen blocks.
    private static Map<Identifier, List<Identifier>> tags(boolean enabled) throws IOException {
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        var info = new PackLocationInfo("biomes", Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
        List<PackResources> packs = enabled
                ? List.of(vanilla, new PathPackResources(info, BiomePackTests.ROOT)) : List.of(vanilla);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs)) {
            var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/block");
            return loader.build(loader.load(resources));
        }
    }
}
