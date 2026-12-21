package org.realisticworldgen.fabric;

import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WoodratTrinketTests {
    @Test void onlyTheAnimalPackExtendsWoodratTradesWithSmallNuggets() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var root = BiomePackTests.ROOT;
        String path = "data/realistic_worldgen/tags/item/woodrat_trinkets.json";
        assertFalse(Files.exists(root.resolve(path)));
        assertFalse(Files.exists(root.resolve("resourcepacks/planet_presets").resolve(path)));
        var json = BiomePackTests.read(root.resolve("resourcepacks/animal_spawns").resolve(path));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertFalse(tag.replace());

        // Keep the optional Mobs jar out of the test classpath. Resolve the IDs through vanilla
        // or the paired Worldgen item assets without registering items in the shared registry.
        var loader = new TagLoader<Identifier>((id, required) -> {
            if (BuiltInRegistries.ITEM.containsKey(id)) return Optional.of(id);
            String asset = "/assets/" + id.getNamespace() + "/items/" + id.getPath() + ".json";
            return Optional.of(id).filter(key -> PlanetChunkGenerator.class.getResource(asset) != null);
        }, "tags/item");
        var entries = new ArrayList<TagLoader.EntryWithSource>();
        tag.entries().forEach(e -> entries.add(new TagLoader.EntryWithSource(e, "animal_spawns")));
        var id = Identifier.parse("realistic_worldgen:woodrat_trinkets");
        var expected = List.of(Identifier.parse("minecraft:copper_nugget"),
                Identifier.parse("realistic_worldgen:tin_nugget"), Identifier.parse("realistic_worldgen:silver_nugget"));
        assertEquals(expected.size(), entries.size());
        assertEquals(expected, loader.build(Map.of(id, entries)).get(id));
    }
}
