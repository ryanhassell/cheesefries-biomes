package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.ArrayList;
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

class SteppeGrazingTests {
    @Test void dryGrassAndFernRemainEdibleAndOnlyCombedGrassJoinsThem() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var expected = new HashSet<>(forage(0));
        assertTrue(expected.contains(Identifier.parse("minecraft:short_dry_grass")));
        assertTrue(expected.contains(Identifier.parse("minecraft:tall_dry_grass")));
        assertTrue(expected.contains(Identifier.parse("minecraft:fern")));
        assertTrue(expected.add(Identifier.parse("realistic_worldgen:wind_combed_grass")));
        for (int copies : List.of(1, 2)) {
            var loaded = forage(copies);
            assertEquals(expected, new HashSet<>(loaded));
            assertEquals(expected.size(), loaded.size());
        }
    }

    // Resolve the data in isolation. Other tests share vanilla's process-wide block registry.
    private static List<Identifier> forage(int copies) throws IOException {
        var key = BlockTags.EDIBLE_FOR_SHEEP.location();
        var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/block");
        var packs = new ArrayList<PackResources>();
        packs.add(ServerPacksSource.createVanillaPackSource().fullResources());
        for (int i = 0; i < copies; i++) {
            var info = new PackLocationInfo("biomes" + i, Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
            packs.add(new PathPackResources(info, BiomePackTests.ROOT));
        }
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs)) {
            var entries = loader.load(resources).get(key);
            assertNotNull(entries);
            return loader.build(Map.of(key, entries)).get(key);
        }
    }
}
