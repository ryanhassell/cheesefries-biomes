package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class PlanetPresetTests {
    private static BiomeSurvey survey;

    @BeforeAll static void loadBiomes() throws IOException {
        survey = new BiomeSurvey(ROOT);
    }

    @Test void jungleBushChecksTheSelectedDrySurfaceOnlyInItsOwnBiomes() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "medium.json")));
        generator.validate();
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var random = RandomSource.create(847L);
        var soil = new BlockPos(origin.getX() + random.nextInt(16), 143, origin.getZ() + random.nextInt(16));
        var plains = survey.biomes.get(Identifier.parse("minecraft:plains")).orElseThrow();
        int vegetation = GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
        var jungleBush = Identifier.parse("minecraft:jungle_bush");
        var targets = List.of("tower_karst", "drowned_tower_karst", "tiankeng", "tepui_talus");
        assertAll(targets.stream().map(name -> () -> {
            var biome = survey.biomes.get(Identifier.fromNamespaceAndPath("realistic_worldgen", name)).orElseThrow();
            var bushes = generator.getBiomeGenerationSettings(biome).features().get(vegetation).stream()
                    .map(Holder::value).filter(f -> f.feature().is(jungleBush)).toList();
            assertEquals(1, bushes.size(), name);
            var bush = bushes.getFirst();
            assertEquals(List.of(soil), soilChecks(generator, bush, origin, biome, 0), name);
            assertTrue(soilChecks(generator, bush, origin, biome, 1).isEmpty(), name + " underwater");
            assertTrue(soilChecks(generator, bush, origin, plains, 0).isEmpty(), name + " outside biome");
        }));
    }

    // Run the real placement chain on a stone plateau. The oak sapling survival check
    // reads the supporting block, then rejects stone without needing to generate a tree.
    private static List<BlockPos> soilChecks(PlanetChunkGenerator generator, PlacedFeature bush, BlockPos origin,
                                             Holder<Biome> biome, int waterDepth) {
        var checked = new ArrayList<BlockPos>();
        var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getMinY" -> generator.getMinY();
                    case "getHeight" -> args == null ? generator.getGenDepth()
                            : 144 + (args[0] == Heightmap.Types.WORLD_SURFACE ? waterDepth : 0);
                    case "getBiome" -> biome;
                    case "getBlockState" -> {
                        checked.add(((BlockPos) args[0]).immutable());
                        yield Blocks.STONE.defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
        new FeaturePlacer(level, generator).placeWithBiomeCheck(bush, RandomSource.create(847L), origin);
        return checked;
    }

    @Test void surveyDistinguishesRawQuartBlockAndGenerationLookups() {
        // Record the quart selected by 26.3 independently of terrain generation.
        var selected = new AtomicReference<BlockPos>();
        var plains = survey.biomes.get(Identifier.parse("minecraft:plains")).orElseThrow();
        var lookup = BiomeSurvey.Lookup.create(847L, -64, 768, (x, y, z) -> {
            selected.set(new BlockPos(x, y, z));
            return plains;
        });
        var boundary = new BlockPos(3320, 144, -2328);
        lookup.raw(boundary);
        assertEquals(new BlockPos(830, 36, -582), selected.get());
        lookup.block(boundary);
        assertEquals(new BlockPos(830, 35, -583), selected.get());
        lookup.block(boundary.above());
        assertEquals(new BlockPos(830, 36, -583), selected.get());

        assertTrue(EnvironmentAttributes.NATURAL_MOB_SPAWNS.isFullResolutionBiomes());
        assertFalse(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY.isFullResolutionBiomes());
        var gate = lookup.generationPosition(boundary);
        assertEquals(new BlockPos(3312, 703, -2336), gate);
        lookup.block(gate);
        assertEquals(new BlockPos(828, 175, -584), selected.get());
        var interior = lookup.generationPosition(new BlockPos(3336, 144, -2312));
        lookup.block(interior);
        assertEquals(new BlockPos(831, 175, -581), selected.get());
        lookup.raw(interior);
        assertEquals(new BlockPos(832, 175, -580), selected.get());
    }

    @Test void waterFogColorsReachTheMinecraftAttribute() {
        var colors = Map.of(
                "drowned_tower_karst", "#1d5478", "tower_karst", "#2f6b52",
                "tepui_summit", "#2c4e57", "tepui_wall", "#2c4e57",
                "tepui_talus", "#255c45", "salar", "#c9d3d8");
        var color = EnvironmentAttributes.WATER_FOG_COLOR;
        assertAll(colors.entrySet().stream().map(entry -> () -> {
            String name = entry.getKey();
            var biome = survey.biomes.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen", name));
            var attributes = biome.getAttributes();
            var expected = color.valueCodec().parse(JsonOps.INSTANCE, new JsonPrimitive(entry.getValue())).getOrThrow();
            assertEquals(expected, attributes.applyModifier(color, color.defaultValue()), name);
            assertFalse(attributes.contains(EnvironmentAttributes.WATER_FOG_START_DISTANCE), name);
            assertFalse(attributes.contains(EnvironmentAttributes.WATER_FOG_END_DISTANCE), name);
            assertFalse(read(ROOT.resolve(BIOMES).resolve(name + ".json"))
                    .getAsJsonObject("effects").has("water_fog_color"), name + " ignored legacy key");
        }));
    }

    @Test void underwaterVisibilityStillScalesWithBaseDistance() {
        var end = EnvironmentAttributes.WATER_FOG_END_DISTANCE;
        var multipliers = Map.of("blackwater_river", 0.4f, "glacial_flour_lakes", 0.3f,
                "meltwater_river", 0.3f, "muddy_river", 0.5f, "peat_bog", 0.55f);
        multipliers.forEach((name, factor) -> {
            var biome = survey.biomes.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen", name));
            for (float base : new float[]{48, 96}) {
                assertEquals(base * factor, biome.getAttributes().applyModifier(end, base), 0.0001f, name);
            }
        });
    }

    @Test void overridesOnlyAddTheNamedSlotsRecognizedByWorldgen() throws IOException {
        for (String size : List.of("small", "medium", "large", "very_large")) {
            String file = PRESETS + size + ".json";
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(file));
            var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            var seen = new HashSet<Identifier>();
            for (var slot : PlanetBiomeSource.Named.values()) {
                assertTrue(source.has(slot), size + " missing " + slot.field);
                var holder = source.named(slot).orElseThrow();
                var id = holder.unwrapKey().orElseThrow().identifier();
                assertTrue(source.possibleBiomes().contains(holder), id.toString());
                assertTrue(seen.add(id), size + " duplicate " + id);
                assertEquals(id.toString(), slots.remove(slot.field).getAsString(), size + " " + slot.field);
            }
            assertEquals(69, seen.size(), size);
            // The unprefixed resource belongs to the World Generator dependency.
            try (var stream = PlanetChunkGenerator.class.getResourceAsStream("/" + file)) {
                assertNotNull(stream, file);
                var original = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                assertEquals(original, preset, size + " changed World Generator settings");
            }
        }
    }
}
