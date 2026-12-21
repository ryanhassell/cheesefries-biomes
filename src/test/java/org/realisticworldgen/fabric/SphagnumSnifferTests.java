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

class SphagnumSnifferTests {
    @Test void onlyLivingBogMossExtendsTheTwoSnifferTags() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var vanilla = tags(false);
        var enabled = tags(true);
        var moss = Set.of(Identifier.parse("realistic_worldgen:sphagnum_moss"),
                Identifier.parse("realistic_worldgen:red_sphagnum"));
        for (var block : moss)
            assertNotNull(PlanetChunkGenerator.class.getResource("/assets/realistic_worldgen/blockstates/"
                    + block.getPath() + ".json"));
        for (var tag : List.of(BlockTags.SNIFFER_EGG_HATCH_BOOST, BlockTags.SNIFFER_DIGGABLE_BLOCK)) {
            var old = vanilla.get(tag.location());
            var current = enabled.get(tag.location());
            assertTrue(old.contains(Identifier.parse("minecraft:moss_block")));
            assertTrue(current.containsAll(old));
            var added = new HashSet<>(current);
            added.removeAll(old);
            assertEquals(moss, added, tag.toString());
        }
        assertEquals(vanilla.get(BlockTags.MOSS_BLOCKS.location()), enabled.get(BlockTags.MOSS_BLOCKS.location()));
    }

    @Test void dripleafRootsOnTheLowLawnWhileSniffersKeepBothMosses() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var vanilla = tags(false);
        var enabled = tags(true);
        var lawn = Identifier.parse("realistic_worldgen:sphagnum_moss");
        var hummock = Identifier.parse("realistic_worldgen:red_sphagnum");
        // Vanilla includes supports_small_dripleaf in supports_big_dripleaf.
        // A planted pair must still have a valid base once bone meal turns it into a stem.
        for (var tag : List.of(BlockTags.SUPPORTS_SMALL_DRIPLEAF, BlockTags.SUPPORTS_BIG_DRIPLEAF)) {
            var expected = new HashSet<>(vanilla.get(tag.location()));
            assertTrue(expected.add(lawn));
            assertEquals(expected, new HashSet<>(enabled.get(tag.location())), tag.toString());
            assertFalse(enabled.get(tag.location()).contains(hummock));
        }
        assertTrue(enabled.get(BlockTags.SNIFFER_DIGGABLE_BLOCK.location()).containsAll(List.of(lawn, hummock)));
        assertTrue(enabled.get(BlockTags.FROG_PREFER_JUMP_TO.location()).contains(Identifier.parse("minecraft:big_dripleaf")));
        for (var tag : List.of(BlockTags.FROG_PREFER_JUMP_TO, BlockTags.FROGS_SPAWNABLE_ON,
                BlockTags.SUPPORTS_VEGETATION, BlockTags.LUSH_GROUND_REPLACEABLE))
            assertEquals(vanilla.get(tag.location()), enabled.get(tag.location()), tag.toString());
    }

    // Resolve nested vanilla tags by ID without registering Worldgen blocks in the shared test registry.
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
