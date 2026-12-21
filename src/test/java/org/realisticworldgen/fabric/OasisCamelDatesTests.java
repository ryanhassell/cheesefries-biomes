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
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class OasisCamelDatesTests {
    @Test void harvestedDateClustersFeedLivingCamelsAlongsideCactus() throws Exception {
        var survey = new BiomeSurvey(ROOT);
        var oasis = survey.biomes.get(Identifier.parse("realistic_worldgen:oasis")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var creatures = oasis.value().getAttributes().applyModifier(attr, attr.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE).unwrap();
        assertTrue(creatures.stream().anyMatch(row -> row.value().type() == EntityTypes.CAMEL && row.weight() == 10));

        // Check the actual harvest from the paired Worldgen pack, not the palm log.
        var dates = Identifier.parse("realistic_worldgen:dates");
        try (var in = PlanetChunkGenerator.class.getResourceAsStream("/data/realistic_worldgen/loot_table/blocks/dates.json")) {
            assertNotNull(in);
            var pool = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonArray("pools").get(0).getAsJsonObject();
            assertEquals(dates.toString(), pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString());
        }

        var info = new PackLocationInfo("biomes", Component.literal("Biomes"), PackSource.BUILT_IN, Optional.empty());
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(vanilla, new PathPackResources(info, ROOT)))) {
            var loader = new TagLoader<Identifier>((id, required) -> Optional.of(id), "tags/item");
            var tags = loader.build(loader.load(resources));
            var food = tags.get(ItemTags.CAMEL_FOOD.location());
            assertTrue(food.contains(Identifier.parse("minecraft:cactus")));
            assertTrue(food.contains(dates), dates.toString());
            assertFalse(food.contains(Identifier.parse("realistic_worldgen:date_palm_log")));
            assertFalse(tags.get(ItemTags.CAMEL_HUSK_FOOD.location()).contains(dates));
        }
    }
}
