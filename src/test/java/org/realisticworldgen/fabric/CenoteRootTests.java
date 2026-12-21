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

class CenoteRootTests {
    @Test void onlyTheCenoteStrandGainsCaveVineMovement() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var roots = Identifier.parse("realistic_worldgen:cave_roots");
        assertNotNull(AnchialineContent.class.getResource("/assets/realistic_worldgen/blockstates/cave_roots.json"));
        var vanilla = movement(false);
        var merged = movement(true);
        for (var tag : List.of(BlockTags.CLIMBABLE, BlockTags.CAN_GLIDE_THROUGH, BlockTags.FALL_DAMAGE_RESETTING)) {
            var expected = new HashSet<>(vanilla.get(tag.location()));
            assertTrue(expected.contains(Identifier.parse("minecraft:cave_vines")));
            assertTrue(expected.add(roots));
            assertEquals(expected, Set.copyOf(merged.get(tag.location())), tag.toString());
        }
        // Sharing vine movement must not make these roots a cave-vine crop.
        assertEquals(vanilla.get(BlockTags.CAVE_VINES.location()), merged.get(BlockTags.CAVE_VINES.location()));
    }

    private static Map<Identifier, List<Identifier>> movement(boolean enabled) throws IOException {
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        var info = new PackLocationInfo("biomes", Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, enabled
                ? List.of(vanilla, new PathPackResources(info, BiomePackTests.ROOT)) : List.of(vanilla))) {
            var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/block");
            return loader.build(loader.load(resources));
        }
    }
}
