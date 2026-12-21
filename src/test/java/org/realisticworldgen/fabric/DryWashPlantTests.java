package org.realisticworldgen.fabric;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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

class DryWashPlantTests {
    @Test void onlyDryPlantsTakeOnCrackedSilt() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var mud = Identifier.parse("realistic_worldgen:dried_mud");
        assertNotNull(PlanetChunkGenerator.class.getResource("/assets/realistic_worldgen/blockstates/dried_mud.json"));
        var vanilla = substrates(false);
        var merged = substrates(true);
        var dry = BlockTags.SUPPORTS_DRY_VEGETATION.location();
        var expected = new HashSet<>(vanilla.get(dry));
        assertTrue(expected.contains(Identifier.parse("minecraft:sand")));
        assertTrue(expected.add(mud));
        assertEquals(expected, Set.copyOf(merged.get(dry)));
        // Keep farm, dune and general vegetation support unchanged.
        for (var tag : List.of(BlockTags.SUPPORTS_VEGETATION, BlockTags.SUPPORTS_CROPS, BlockTags.GROWS_CROPS,
                BlockTags.SUPPORTS_CACTUS, BlockTags.DIRT, BlockTags.SAND)) {
            assertFalse(merged.get(tag.location()).contains(mud), tag.toString());
        }
    }

    private static Map<Identifier, List<Identifier>> substrates(boolean enabled) throws IOException {
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        var info = new PackLocationInfo("biomes", Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, enabled
                ? List.of(vanilla, new PathPackResources(info, BiomePackTests.ROOT)) : List.of(vanilla))) {
            var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/block");
            return loader.build(loader.load(resources));
        }
    }
}
