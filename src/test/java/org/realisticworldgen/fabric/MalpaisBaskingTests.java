package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Volcanoes;

import static org.junit.jupiter.api.Assertions.*;

class MalpaisBaskingTests {
    @Test void onlyTheAnimalPackAddsCooledSmoothBasalt() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        String path = "data/realistic_worldgen/tags/block/basking_rock.json";
        var root = BiomePackTests.ROOT;
        assertFalse(Files.exists(root.resolve(path)));
        assertFalse(Files.exists(root.resolve("resourcepacks/planet_presets").resolve(path)));
        var entries = new ArrayList<TagLoader.EntryWithSource>();
        try (var in = PlanetChunkGenerator.class.getResourceAsStream("/" + path)) {
            assertNotNull(in);
            var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            var base = TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            base.entries().forEach(e -> entries.add(new TagLoader.EntryWithSource(e, "worldgen")));
        }
        var id = Identifier.parse("realistic_worldgen:basking_rock");
        var loader = new TagLoader<Block>((key, required) -> BuiltInRegistries.BLOCK.getOptional(key), "tags/block");
        var before = loader.build(Map.of(id, entries)).get(id);
        var addition = BiomePackTests.read(root.resolve("resourcepacks/animal_spawns").resolve(path));
        var tag = TagFile.CODEC.parse(JsonOps.INSTANCE, addition).getOrThrow();
        assertFalse(tag.replace());
        assertEquals(1, tag.entries().size());
        tag.entries().forEach(e -> entries.add(new TagLoader.EntryWithSource(e, "animal_spawns")));
        var after = loader.build(Map.of(id, entries)).get(id);
        assertTrue(after.containsAll(before));
        assertEquals(List.of(Blocks.SMOOTH_BASALT), after.stream().filter(b -> !before.contains(b)).toList());
        for (var block : List.of(Blocks.MAGMA_BLOCK, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.POLISHED_BASALT))
            assertFalse(after.contains(block));

        // A real cooled rift flow on a 32 x 32 model. The lizard's existing climate
        // checks must still pass and no spawn list or additional stock row is needed.
        var m = new PlanetModel(8L, new PlanetConfig(16384, 32, 8, .5, 1, .45, 63, PlanetConfig.Topology.BOUNDED, true));
        int x = -274, z = 754;
        var sample = m.column(x, z);
        assertTrue(MobSpawns.sunRockColumn(m, x, z));
        assertFalse(m.kipuka(x, z));
        var g = m.volcanoes.ground(x, z).withDry(sample.moisture() < VolcanoColumn.DRY_MOISTURE);
        assertEquals(Volcanoes.Cover.PAHOEHOE, g.top());
        assertTrue(g.age() >= Volcanoes.FRESH_FLOW && g.age() < Volcanoes.SOIL_AGE);
        var surface = VolcanoColumn.beneathCover(m.volcanoes.snowCoverAt(m, g, x, z, sample));
        var floor = VolcanoColumn.lay(surface, 0, m.seed, x, sample.top(63), z, Blocks.STONE.defaultBlockState());
        assertTrue(floor.is(Blocks.SMOOTH_BASALT));
        assertFalse(before.contains(floor.getBlock()));
        assertTrue(after.contains(floor.getBlock()));
        assertFalse(MobSpawns.sunRock(sample, 63, .04, .25));
        assertFalse(MobSpawns.sunRock(sample, 63, .81, .31));
    }
}
