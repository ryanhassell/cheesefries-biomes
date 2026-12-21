package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class FynbosBeeTests {
    @Test void shearedProteaFeedsBeesWithoutTurningBareStemsIntoPollenTargets() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var fynbos = survey.biomes.get(Identifier.parse("realistic_worldgen:fynbos")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var creatures = fynbos.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(creatures.stream().anyMatch(row -> row.value().type() == EntityTypes.BEE && row.weight() == 2));

        // The paired Worldgen loot table drops the flower item only from the head.
        try (var in = PlanetChunkGenerator.class.getResourceAsStream("/data/realistic_worldgen/loot_table/blocks/protea.json")) {
            assertNotNull(in);
            var pool = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonArray("pools").get(0).getAsJsonObject();
            assertEquals("head", pool.getAsJsonObject("condition").getAsJsonObject("state").get("part").getAsString());
            var drop = pool.getAsJsonArray("entries").get(0).getAsJsonObject();
            assertEquals("minecraft:tool/can_shear", drop.get("condition").getAsString());
            assertEquals("realistic_worldgen:protea", drop.get("name").getAsString());
        }

        var info = new PackLocationInfo("biomes", Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(vanilla, new PathPackResources(info, ROOT)))) {
            var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/item");
            var food = loader.build(loader.load(resources)).get(ItemTags.BEE_FOOD.location());
            assertTrue(food.contains(Identifier.parse("minecraft:dandelion")));
            var protea = Identifier.parse("realistic_worldgen:protea");
            assertTrue(food.contains(protea), protea.toString());
            var blocks = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/block");
            assertFalse(blocks.build(blocks.load(resources)).get(BlockTags.BEE_ATTRACTIVE.location()).contains(protea));
        }
    }
}
