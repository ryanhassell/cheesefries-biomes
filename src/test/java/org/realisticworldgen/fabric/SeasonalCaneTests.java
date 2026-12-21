package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeasonalCaneTests {
    @Test void frozenBankSupportsCaneFromTheSideOnly() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var ice = Identifier.parse("realistic_worldgen:seasonal_ice");
        var frosted = Identifier.parse("minecraft:frosted_ice");
        assertNotNull(SeasonalIceBlock.class.getResource("/assets/realistic_worldgen/blockstates/seasonal_ice.json"));
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        var info = new PackLocationInfo("biomes", Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(vanilla, new PathPackResources(info, BiomePackTests.ROOT)))) {
            // Resolve the paired block by ID without changing the shared vanilla registry.
            var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/block");
            var tags = loader.build(loader.load(resources));
            var bank = tags.get(BlockTags.SUPPORTS_SUGAR_CANE_ADJACENTLY.location());
            assertEquals(Set.of(frosted, ice), Set.copyOf(bank));
            var soil = tags.get(BlockTags.SUPPORTS_SUGAR_CANE.location());
            assertTrue(soil.contains(Identifier.parse("minecraft:mud")));
            assertFalse(soil.contains(ice));
        }
    }
}
