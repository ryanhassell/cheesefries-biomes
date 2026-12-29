package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.AmbientSounds;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.riverform.RiverType.WaterClass;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BiomePackTests.*;

class PlanetPresetTests {
    private static BiomeSurvey survey;

    @BeforeAll static void loadBiomes() throws IOException {
        survey = new BiomeSurvey(ROOT);
    }

    @Test void surveyRecognizesShoreMaterialsAndWater() {
        assertAll(
                () -> assertTrue(Blocks.SAND.defaultBlockState().is(BlockTags.SAND)),
                () -> assertTrue(Blocks.RED_SAND.defaultBlockState().is(BlockTags.SAND)),
                () -> assertFalse(Blocks.GRAVEL.defaultBlockState().is(BlockTags.SAND)),
                () -> assertTrue(Blocks.DIRT.defaultBlockState().is(BlockTags.DIRT)),
                () -> assertTrue(Blocks.GRASS_BLOCK.defaultBlockState().is(BlockTags.GRASS_BLOCKS)),
                () -> assertTrue(Blocks.WATER.defaultBlockState().getFluidState().is(FluidTags.WATER)),
                () -> assertFalse(Blocks.LAVA.defaultBlockState().getFluidState().is(FluidTags.WATER)));
    }

    @Test void surveyMergesVanillaAndPackBiomeTags() {
        var family = TagKey.create(Registries.BIOME, Identifier.parse("realistic_worldgen:subterranean_river_family"));
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var beach = survey.biomes.get(Biomes.BEACH).orElseThrow();
        var cave = survey.biomes.get(Identifier.parse("realistic_worldgen:deep_cave_lake")).orElseThrow();
        assertAll(
                () -> assertTrue(river.is(BiomeTags.IS_RIVER)),
                () -> assertTrue(beach.is(BiomeTags.IS_BEACH)),
                () -> assertFalse(beach.is(BiomeTags.IS_RIVER)),
                () -> assertTrue(cave.is(family)),
                () -> assertFalse(cave.is(BiomeTags.IS_RIVER)),
                () -> assertEquals(3, survey.biomes.listElements().filter(h -> h.is(BiomeTags.IS_RIVER)).count()));
    }

    @Test void presetBiomesUseTheTaggedSurveyRegistry() throws IOException {
        for (String name : List.of("small", "medium", "large", "very_large")) {
            var source = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                    .resolve(PRESETS + name + ".json"))).getBiomeSource();
            var possible = source.possibleBiomes();
            assertTrue(possible.stream().anyMatch(h -> h.is(Biomes.LUSH_CAVES)), name);
            for (var biome : possible) {
                var key = biome.unwrapKey().orElseThrow();
                assertSame(survey.biomes.get(key).orElseThrow(), biome, name + " " + key.identifier());
                assertDoesNotThrow(() -> { biome.is(SubterraneanRiver.FAMILY); });
            }
        }
    }

    @Test void tropicalFishCanUseTheWaterColumnOfAnElevatedOasis() {
        var oasis = survey.biomes.get(Identifier.parse("realistic_worldgen:oasis")).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var spawns = oasis.value().getAttributes().applyModifier(attr, attr.defaultValue());
        assertTrue(spawns.getMobsToSpawn(MobCategory.WATER_AMBIENT).unwrap().stream()
                .anyMatch(row -> row.value().type() == EntityTypes.TROPICAL_FISH));
        // Small 847, pond waterline Y90. Test the oasis holder independently of
        // Worldgen's earlier generic river claim at the pond center.
        var p = new BlockPos(-5462, 89, -4205);
        assertTrue(tropicalFishAt(oasis, p, 87, 90));
        assertFalse(tropicalFishAt(oasis, p, 88, 90));
        assertFalse(tropicalFishAt(oasis, p, 87, 89));
        assertFalse(tropicalFishAt(river, p, 87, 90));
        assertTrue(tropicalFishAt(river, p.atY(62), 60, 63));
    }

    @Test void tiankengFishFollowTheCaveRiverInsteadOfSeaLevel() {
        var pit = survey.biomes.get(Identifier.parse("realistic_worldgen:tiankeng")).orElseThrow();
        var marine = survey.biomes.get(Identifier.parse("realistic_worldgen:blue_hole")).orElseThrow();
        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var spawns = pit.value().getAttributes().applyModifier(attr, attr.defaultValue());
        var fish = spawns.getMobsToSpawn(MobCategory.WATER_AMBIENT).unwrap().stream()
                .filter(row -> row.value().type() == EntityTypes.TROPICAL_FISH).toList();
        assertEquals(1, fish.size());
        assertEquals(25, fish.getFirst().weight());
        assertEquals(3, fish.getFirst().value().count().minInclusive());
        assertEquals(5, fish.getFirst().value().count().maxInclusive());

        // Collapse leaves the cave channel intact. Only the middle of three water blocks
        // has water on both sides, even when the river lies outside the ocean spawn band.
        for (int y : new int[]{89, 42}) {
            var p = new BlockPos(2, y, 2);
            assertTrue(tropicalFishAt(pit, p, y - 2, y + 1), "channel at Y" + y);
            assertFalse(tropicalFishAt(pit, p, y - 1, y + 1));
            assertFalse(tropicalFishAt(pit, p, y - 2, y));
            assertFalse(tropicalFishAt(marine, p, y - 2, y + 1));
        }
        assertTrue(tropicalFishAt(marine, new BlockPos(2, 62, 2), 60, 63));
    }

    private static boolean tropicalFishAt(Holder<Biome> biome, BlockPos pos, int bed, int waterline) {
        var world = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBiome" -> biome;
                    case "getSeaLevel" -> 63;
                    case "getBlockState", "getFluidState" -> {
                        int y = ((BlockPos) args[0]).getY();
                        var state = (y <= bed ? Blocks.MUD : y <= waterline ? Blocks.WATER : Blocks.AIR).defaultBlockState();
                        yield method.getName().equals("getBlockState") ? state : state.getFluidState();
                    }
                    default -> throw new AssertionError(method);
                });
        return SpawnPlacements.checkSpawnRules(EntityTypes.TROPICAL_FISH, world, EntitySpawnReason.NATURAL,
                pos, RandomSource.create(847L));
    }

    @Test void glowwormLakeOffersGlowSquidWhereTheCaveRuleAdmitsThem() {
        var lake = survey.biomes.get(Identifier.parse("realistic_worldgen:glowworm_lake")).orElseThrow();
        var point = new BlockPos(-5723, 73, 354); // SMALL 99, modeled lake water
        assertTrue(admitsSquid(lake, point, Blocks.WATER, 0));
        assertFalse(admitsSquid(lake, point, Blocks.WATER, 1));
        assertFalse(admitsSquid(lake, point, Blocks.STONE, 0));
        assertFalse(admitsSquid(survey.biomes.get(Biomes.RIVER).orElseThrow(), point, Blocks.WATER, 0));

        var attr = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var spawns = lake.value().getAttributes().applyModifier(attr, attr.defaultValue());
        var entries = spawns.getMobsToSpawn(MobCategory.UNDERGROUND_WATER_CREATURE).unwrap();
        assertEquals(1, entries.size());
        assertSame(EntityTypes.GLOW_SQUID, entries.getFirst().value().type());
        assertNotNull(spawns.getMobSpawnCost(EntityTypes.GLOW_SQUID));
    }

    private static boolean admitsSquid(Holder<Biome> biome, BlockPos pos, Block block, int brightness) {
        var level = (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> block.defaultBlockState();
                    case "getRawBrightness" -> brightness;
                    case "getBiome" -> biome;
                    default -> throw new AssertionError(method);
                });
        return SubterraneanRiver.admitsGlowSquid(level, pos);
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
            var dry = new Surface(Blocks.GRASS_BLOCK, 0);
            dry.place(generator, bush, origin, biome);
            assertEquals(Blocks.JUNGLE_LOG, dry.at(soil.above()).getBlock(), name);
            assertTrue(dry.placed.values().stream().anyMatch(s -> s.is(Blocks.OAK_LEAVES)), name);

            var bare = new Surface(Blocks.STONE, 0);
            bare.place(generator, bush, origin, biome);
            assertEquals(List.of(soil), bare.checked, name);
            assertTrue(bare.placed.isEmpty(), name);
            var wet = new Surface(Blocks.GRASS_BLOCK, 1);
            wet.place(generator, bush, origin, biome);
            assertTrue(wet.checked.isEmpty() && wet.placed.isEmpty(), name + " underwater");
            var outside = new Surface(Blocks.GRASS_BLOCK, 0);
            outside.place(generator, bush, origin, plains);
            assertTrue(outside.checked.isEmpty() && outside.placed.isEmpty(), name + " outside biome");
        }));
    }

    @Test void prairiePondGrassNeedsOpenWaterAndChecksEachRootBiome() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        generator.validate();
        var target = survey.biomes.get(Identifier.parse("realistic_worldgen:prairie_potholes")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var features = generator.getBiomeGenerationSettings(target).features()
                .get(GenerationStep.Decoration.VEGETAL_DECORATION.ordinal()).stream()
                .filter(f -> f.is(Identifier.parse("minecraft:seagrass_cold"))).toList();
        assertEquals(1, features.size());
        var grass = features.getFirst().value();
        var deep = new Surface(Blocks.MUD, 3);
        deep.place(generator, grass, origin, target);
        assertTrue(deep.placed.containsValue(Blocks.SEAGRASS.defaultBlockState()));
        assertTrue(deep.placed.values().stream().anyMatch(s -> s.is(Blocks.TALL_SEAGRASS)));
        assertTrue(deep.placed.values().stream().allMatch(s -> s.getFluidState().is(FluidTags.WATER)));

        var shallow = new Surface(Blocks.MUD, 1);
        shallow.place(generator, grass, origin, target);
        assertFalse(shallow.placed.isEmpty());
        assertTrue(shallow.placed.values().stream().allMatch(s -> s.is(Blocks.SEAGRASS)));
        var dry = new Surface(Blocks.MUD, 0);
        dry.place(generator, grass, origin, target);
        assertTrue(dry.placed.isEmpty());
        var unsuitable = new Surface(Blocks.MAGMA_BLOCK, 3);
        unsuitable.place(generator, grass, origin, target);
        assertTrue(unsuitable.placed.isEmpty());
        var outside = new Surface(Blocks.MUD, 3);
        outside.place(generator, grass, origin, plains);
        assertTrue(outside.placed.isEmpty());

        // Split a single patch through its middle. The offset must happen before the biome filter.
        var edge = new Surface(Blocks.MUD, 3);
        int split = origin.getX() + RandomSource.create(847L).nextInt(16);
        edge.place(generator, grass, origin, pos -> pos.getX() < split ? target : plains);
        assertFalse(edge.placed.isEmpty());
        assertTrue(edge.placed.size() < deep.placed.size());
        assertTrue(edge.placed.keySet().stream().allMatch(p -> p.getX() < split));
    }

    @Test void prairieCaneNeedsOpenMudBesideWaterAndChecksTheRootBiome() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        var prairie = survey.biomes.get(Identifier.parse("realistic_worldgen:prairie_potholes")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var features = generator.getBiomeGenerationSettings(prairie).features()
                .get(GenerationStep.Decoration.TOP_LAYER_MODIFICATION.ordinal());
        assertEquals(3, features.size());
        assertTrue(features.get(0).is(Identifier.parse("minecraft:freeze_top_layer")));
        var cane = features.get(1).value();
        assertTrue(cane.feature().is(Identifier.parse("minecraft:sugar_cane")));
        var random = RandomSource.create(847L);
        var root = new BlockPos(origin.getX() + random.nextInt(16), 144, origin.getZ() + random.nextInt(16));
        for (var side : Direction.Plane.HORIZONTAL) {
            var bank = new Surface(Blocks.MUD, 0);
            var water = root.below().relative(side);
            bank.placed.put(water, Blocks.WATER.defaultBlockState());
            bank.place(generator, cane, origin, p -> p.equals(root) ? prairie : plains);
            assertTrue(bank.at(water).is(Blocks.WATER));
            int height = bank.placed.size() - 1;
            assertTrue(height >= 2 && height <= 4);
            for (int y = 0; y < height; y++) assertTrue(bank.at(root.above(y)).is(Blocks.SUGAR_CANE));
        }
        var dry = new Surface(Blocks.MUD, 0);
        dry.place(generator, cane, origin, prairie);
        assertTrue(dry.placed.isEmpty());
        var pond = new Surface(Blocks.MUD, 1);
        pond.place(generator, cane, origin, prairie);
        assertTrue(pond.placed.isEmpty());
        // Vanilla cane also survives beside frosted ice. Require an actual water source.
        var frozen = new Surface(Blocks.MUD, 0);
        frozen.placed.put(root.below().east(), Blocks.FROSTED_ICE.defaultBlockState());
        frozen.place(generator, cane, origin, prairie);
        assertEquals(1, frozen.placed.size());
        for (var bed : List.of(Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.MUD)) {
            var bank = new Surface(bed, 0);
            bank.placed.put(root.below().east(), Blocks.WATER.defaultBlockState());
            if (bed == Blocks.MUD) bank.placed.put(root, Blocks.SHORT_GRASS.defaultBlockState());
            var before = Map.copyOf(bank.placed);
            bank.place(generator, cane, origin, p -> p.equals(root) ? prairie : plains);
            assertEquals(before, bank.placed);
        }
        var outside = new Surface(Blocks.MUD, 0);
        outside.placed.put(root.below().east(), Blocks.WATER.defaultBlockState());
        outside.place(generator, cane, origin, plains);
        assertEquals(1, outside.placed.size());
    }

    @Test void prairieFrogPadsRequireOpenTwoDeepMudPonds() throws IOException {
        var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json"));
        var generator = survey.decode(preset);
        var prairie = survey.biomes.get(Identifier.parse("realistic_worldgen:prairie_potholes")).orElseThrow();
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var feature = generator.getBiomeGenerationSettings(prairie).features()
                .get(GenerationStep.Decoration.TOP_LAYER_MODIFICATION.ordinal()).get(2);
        assertTrue(feature.is(Identifier.parse("realistic_worldgen:prairie_frog_pads")));
        var pads = feature.value();
        var pond = new Surface(Blocks.MUD, 2);
        pond.place(generator, pads, origin, prairie);
        assertFalse(pond.placed.isEmpty());
        assertTrue(pond.placed.size() <= 4);
        pond.placed.forEach((pos, state) -> {
            assertEquals(146, pos.getY());
            assertEquals(ChunkPos.pack(origin), ChunkPos.pack(pos));
            assertTrue(state.is(Blocks.LILY_PAD));
            assertTrue(state.is(BlockTags.FROG_PREFER_JUMP_TO));
            assertTrue(pond.at(pos.above()).isAir() && pond.at(pos.above(2)).isAir());
        });
        // The same pond across a prairie/plains seam. Test the target after scattering.
        var edge = new Surface(Blocks.MUD, 2);
        var random = RandomSource.create(847L);
        var first = origin.atY(146).offset(random.nextInt(16), 0, random.nextInt(16));
        edge.place(generator, pads, origin, p -> p.equals(first) ? prairie : plains);
        assertEquals(Map.of(first, Blocks.LILY_PAD.defaultBlockState()), edge.placed);
        // Seagrass can spread from the next chunk before or after the pad.
        // Keep the same landing spots and leave the submerged plants intact.
        for (boolean tall : List.of(false, true)) {
            var planted = new Surface(Blocks.MUD, 2);
            for (var p : pond.placed.keySet()) {
                planted.placed.put(p.below(2), (tall ? Blocks.TALL_SEAGRASS : Blocks.SEAGRASS).defaultBlockState());
                if (tall) planted.placed.put(p.below(), Blocks.TALL_SEAGRASS.defaultBlockState()
                        .setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
            }
            var before = Map.copyOf(planted.placed);
            planted.place(generator, pads, origin, prairie);
            before.forEach((p, state) -> assertSame(state, planted.placed.remove(p)));
            assertEquals(pond.placed, planted.placed);
        }
        var outside = new Surface(Blocks.MUD, 2);
        outside.place(generator, pads, origin, plains);
        assertTrue(outside.placed.isEmpty());
        for (var other : List.of(new Surface(Blocks.MUD, 0), new Surface(Blocks.MUD, 1),
                new Surface(Blocks.MUD, 3), new Surface(Blocks.SAND, 2), new Surface(Blocks.STONE, 2))) {
            other.place(generator, pads, origin, prairie);
            assertTrue(other.placed.isEmpty());
        }
        for (int y : List.of(144, 145, 146, 147, 148)) {
            for (var obstacle : List.of(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1),
                    Blocks.ICE.defaultBlockState(), Blocks.KELP.defaultBlockState(),
                    Blocks.FROGSPAWN.defaultBlockState(), Blocks.CHEST.defaultBlockState())) {
                var blocked = new Surface(Blocks.MUD, 2);
                for (var pos : BlockPos.betweenClosed(origin.atY(y), origin.atY(y).offset(15, 0, 15)))
                    blocked.placed.put(pos.immutable(), obstacle);
                var before = Map.copyOf(blocked.placed);
                blocked.place(generator, pads, origin, prairie);
                assertEquals(before, blocked.placed);
            }
        }
        preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                .getAsJsonObject("generator").getAsJsonObject("biome_source").remove("prairie_potholes");
        assertFalse(survey.decode(preset).getBiomeSource().possibleBiomes().contains(prairie));
    }

    @Test void oasisPadsLeaveShallowReedBedsAndNeighboringWaterClear() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        var oasis = survey.biomes.get(Identifier.parse("realistic_worldgen:oasis")).orElseThrow();
        var river = survey.biomes.get(Biomes.RIVER).orElseThrow();
        int step = GenerationStep.Decoration.RAW_GENERATION.ordinal();
        var features = generator.getBiomeGenerationSettings(oasis).features().get(step);
        assertEquals(1, features.size());
        var pads = features.get(0).value();
        assertTrue(pads.feature().is(Identifier.parse("minecraft:waterlily")));
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var pool = new Surface(Blocks.MUD, 2);
        pool.place(generator, pads, origin, oasis);
        assertEquals(2, pool.placed.size());
        pool.placed.forEach((pos, state) -> {
            assertEquals(146, pos.getY());
            assertTrue(state.is(Blocks.LILY_PAD));
            assertTrue(pool.at(pos.below()).is(Blocks.WATER));
        });
        var flowing = new Surface(Blocks.MUD, 2);
        var occupied = new Surface(Blocks.MUD, 2);
        for (var pos : pool.placed.keySet()) {
            flowing.placed.put(pos.below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
            occupied.placed.put(pos, Blocks.OAK_LOG.defaultBlockState());
        }
        flowing.place(generator, pads, origin, oasis);
        occupied.place(generator, pads, origin, oasis);
        assertTrue(flowing.placed.values().stream().noneMatch(s -> s.is(Blocks.LILY_PAD)));
        assertTrue(occupied.placed.values().stream().allMatch(s -> s.is(Blocks.OAK_LOG)));
        for (int depth : List.of(0, 1)) {
            var rim = new Surface(Blocks.MUD, depth);
            rim.place(generator, pads, origin, oasis);
            assertTrue(rim.placed.isEmpty());
        }
        var outside = new Surface(Blocks.MUD, 2);
        outside.place(generator, pads, origin, river);
        assertTrue(outside.placed.isEmpty());
        var edge = new Surface(Blocks.MUD, 2);
        var first = pool.placed.keySet().iterator().next();
        edge.place(generator, pads, origin, pos -> pos.equals(first) ? oasis : river);
        assertEquals(Map.of(first, Blocks.LILY_PAD.defaultBlockState()), edge.placed);
    }

    @Test void tundraBushesStayOnExposedFineSoilWithinPatternedGround() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        var tundra = survey.biomes.get(Identifier.parse("realistic_worldgen:patterned_ground")).orElseThrow();
        var neighbor = survey.biomes.get(Identifier.parse("realistic_worldgen:thermokarst")).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var features = generator.getBiomeGenerationSettings(tundra).features()
                .get(GenerationStep.Decoration.RAW_GENERATION.ordinal()).stream()
                .filter(f -> f.is(Identifier.parse("realistic_worldgen:patterned_ground_bush"))).toList();
        assertEquals(1, features.size());
        var bushes = features.getFirst().value();
        assertTrue(bushes.feature().is(Identifier.parse("minecraft:bush")));
        var soil = new Surface(Blocks.COARSE_DIRT, 0);
        soil.place(generator, bushes, origin, tundra);
        assertEquals(4, soil.placed.size());
        // Marmots can crop a replaceable plant in a dry cell above solid ground.
        soil.placed.forEach((pos, shrub) -> {
            assertTrue(shrub.is(Blocks.BUSH) && shrub.canBeReplaced() && shrub.getFluidState().isEmpty());
            assertTrue(soil.at(pos.below()).isSolid());
        });
        var podzol = new Surface(Blocks.PODZOL, 0);
        podzol.place(generator, bushes, origin, tundra);
        assertEquals(soil.placed, podzol.placed);
        for (var bed : List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.ICE, Blocks.GRAVEL, Blocks.SNOW_BLOCK)) {
            var bare = new Surface(bed, 0);
            bare.place(generator, bushes, origin, tundra);
            assertTrue(bare.placed.isEmpty(), bed.toString());
        }
        var wet = new Surface(Blocks.COARSE_DIRT, 1);
        wet.place(generator, bushes, origin, tundra);
        assertTrue(wet.placed.isEmpty());
        for (var cover : List.of(Blocks.SNOW, Blocks.SHORT_GRASS)) {
            var covered = new Surface(Blocks.COARSE_DIRT, 0);
            soil.placed.keySet().forEach(p -> covered.placed.put(p, cover.defaultBlockState()));
            var before = Map.copyOf(covered.placed);
            covered.place(generator, bushes, origin, tundra);
            assertEquals(before, covered.placed);
        }
        var inside = soil.placed.keySet().iterator().next();
        var edge = new Surface(Blocks.COARSE_DIRT, 0);
        edge.place(generator, bushes, origin, pos -> pos.equals(inside) ? tundra : neighbor);
        assertEquals(Map.of(inside, Blocks.BUSH.defaultBlockState()), edge.placed);
    }

    @Test void blueHoleGrassNeedsShallowReefRockAndOpenWater() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        var hole = survey.biomes.get(Identifier.parse("realistic_worldgen:blue_hole")).orElseThrow();
        var ocean = survey.biomes.get(Biomes.WARM_OCEAN).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-46, 208), generator.getMinY() >> 4).origin();
        var features = generator.getBiomeGenerationSettings(hole).features()
                .get(GenerationStep.Decoration.RAW_GENERATION.ordinal()).stream()
                .filter(f -> f.is(Identifier.parse("realistic_worldgen:blue_hole_seagrass"))).toList();
        assertEquals(1, features.size());
        var grass = features.getFirst().value();
        for (int depth : List.of(2, 12)) {
            var rim = new Surface(Blocks.CALCITE, depth);
            rim.place(generator, grass, origin, hole);
            long roots = rim.placed.keySet().stream().filter(p -> p.getY() == 144).count();
            assertTrue(roots > 0 && roots <= 16);
            rim.placed.forEach((pos, state) -> {
                assertTrue(state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS));
                assertTrue(state.getFluidState().is(FluidTags.WATER));
                assertTrue(pos.getY() == 144 || pos.getY() == 145);
            });
        }
        for (int depth : List.of(0, 1, 13)) {
            var bank = new Surface(Blocks.CALCITE, depth);
            bank.place(generator, grass, origin, hole);
            assertTrue(bank.placed.isEmpty());
        }
        for (var bed : List.of(Blocks.BRAIN_CORAL_BLOCK, Blocks.STONE, Blocks.SAND)) {
            var other = new Surface(bed, 4);
            other.place(generator, grass, origin, hole);
            assertTrue(other.placed.isEmpty());
        }
        var outside = new Surface(Blocks.CALCITE, 4);
        outside.place(generator, grass, origin, ocean);
        assertTrue(outside.placed.isEmpty());
        var edge = new Surface(Blocks.CALCITE, 4);
        int split = origin.getX() + 8;
        edge.place(generator, grass, origin, p -> p.getX() < split ? hole : ocean);
        assertFalse(edge.placed.isEmpty());
        assertTrue(edge.placed.keySet().stream().allMatch(p -> p.getX() < split));
        for (var obstacle : List.of(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1),
                Blocks.KELP.defaultBlockState())) {
            for (int y : List.of(144, 145)) {
                var blocked = new Surface(Blocks.CALCITE, 4);
                for (var p : BlockPos.betweenClosed(origin.atY(y), origin.atY(y).offset(15, 0, 15)))
                    blocked.placed.put(p.immutable(), obstacle);
                blocked.place(generator, grass, origin, hole);
                assertTrue(blocked.placed.values().stream().allMatch(s -> s == obstacle));
            }
        }
    }

    @Test void blueHolePicklesStayOnSubmergedCoralInsideTheOpening() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        var hole = survey.biomes.get(Identifier.parse("realistic_worldgen:blue_hole")).orElseThrow();
        var ocean = survey.biomes.get(Biomes.WARM_OCEAN).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-46, 208), generator.getMinY() >> 4).origin();
        var pickle = generator.getBiomeGenerationSettings(hole).features()
                .get(GenerationStep.Decoration.RAW_GENERATION.ordinal()).get(1).value();
        assertTrue(pickle.feature().is(Identifier.parse("minecraft:sea_pickle")));
        int splitQuart = (origin.getX() + 8) >> 2;
        var boundary = BiomeSurvey.Lookup.create(847L, generator.getMinY(), generator.getGenDepth(),
                (x, y, z) -> x < splitQuart ? hole : ocean).manager();
        for (var coral : List.of(Blocks.BRAIN_CORAL_BLOCK, Blocks.TUBE_CORAL_BLOCK,
                Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK)) {
            var bed = new Surface(coral, 4);
            bed.place(generator, pickle, origin, hole);
            assertFalse(bed.placed.isEmpty());
            assertTrue(bed.placed.size() <= 12);
            bed.placed.forEach((p, state) -> {
                assertTrue(state.is(Blocks.SEA_PICKLE));
                assertTrue(state.getFluidState().isSource());
                assertTrue(state.getLightEmission() > 0);
                assertEquals(144, p.getY());
                assertEquals(ChunkPos.pack(origin), ChunkPos.pack(p));
            });
            var outside = new Surface(coral, 4);
            outside.place(generator, pickle, origin, ocean);
            assertTrue(outside.placed.isEmpty());
            var edge = new Surface(coral, 4);
            edge.place(generator, pickle, origin, boundary::getBiome);
            assertFalse(edge.placed.isEmpty());
            assertTrue(edge.placed.keySet().stream().allMatch(p -> boundary.getBiome(p) == hole));
        }
        for (var other : List.of(Blocks.CALCITE, Blocks.STONE, Blocks.DEAD_BRAIN_CORAL_BLOCK, Blocks.SAND)) {
            var bed = new Surface(other, 4);
            bed.place(generator, pickle, origin, hole);
            assertTrue(bed.placed.isEmpty());
        }
        for (int depth : List.of(0, 1, 2, 12, 13)) {
            var bed = new Surface(Blocks.FIRE_CORAL_BLOCK, depth);
            bed.place(generator, pickle, origin, hole);
            assertEquals(depth == 2 || depth == 12, !bed.placed.isEmpty());
        }
        for (var obstacle : List.of(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1),
                Blocks.KELP.defaultBlockState(), Blocks.CHEST.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState())) {
            for (int y : List.of(144, 145)) {
                var bed = new Surface(Blocks.BRAIN_CORAL_BLOCK, 4);
                for (var p : BlockPos.betweenClosed(origin.atY(y), origin.atY(y).offset(15, 0, 15)))
                    bed.placed.put(p.immutable(), obstacle);
                var before = Map.copyOf(bed.placed);
                bed.place(generator, pickle, origin, hole);
                assertEquals(before, bed.placed);
            }
        }
    }

    @Test void surfaceDetailsKeepTheirOwnBiomesAndSeedIndicesAcrossPresets() throws IOException {
        // Terrain is built before decoration. A new entry in the vegetation step
        // would shift existing feature indices and therefore their random seeds.
        var desert = survey.biomes.get(Identifier.parse("realistic_worldgen:stony_desert")).orElseThrow();
        var oasis = survey.biomes.get(Identifier.parse("realistic_worldgen:oasis")).orElseThrow();
        var tundra = survey.biomes.get(Identifier.parse("realistic_worldgen:patterned_ground")).orElseThrow();
        var prairie = survey.biomes.get(Identifier.parse("realistic_worldgen:prairie_potholes")).orElseThrow();
        var hole = survey.biomes.get(Identifier.parse("realistic_worldgen:blue_hole")).orElseThrow();
        int step = GenerationStep.Decoration.RAW_GENERATION.ordinal();
        int top = GenerationStep.Decoration.TOP_LAYER_MODIFICATION.ordinal();
        for (var size : List.of("small", "medium", "large", "very_large")) {
            var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                    .resolve(PRESETS + size + ".json")));
            generator.validate();
            var possible = generator.getBiomeSource().possibleBiomes();
            assertTrue(possible.contains(desert), size);
            assertTrue(possible.contains(oasis), size);
            assertTrue(possible.contains(tundra), size);
            assertTrue(possible.contains(prairie), size);
            assertTrue(possible.contains(hole), size);
            var sorted = FeatureSorter.buildFeaturesPerStep(List.copyOf(possible),
                    biome -> generator.getBiomeGenerationSettings(biome).features(), true);
            var order = sorted.get(step);
            // Pads come last so freeze_top_layer and cane retain their existing seeds.
            var bank = generator.getBiomeGenerationSettings(prairie).features().get(top);
            assertEquals(3, sorted.get(top).features().size(), size);
            assertEquals(3, bank.size(), size);
            for (int i = 0; i < bank.size(); i++)
                assertSame(bank.get(i).value(), sorted.get(top).features().get(i), size);
            for (var biome : possible) {
                var stages = generator.getBiomeGenerationSettings(biome).features();
                var entries = stages.size() > step ? stages.get(step).size() : 0;
                int index = biome == desert ? 0 : biome == oasis ? 1 : biome == tundra ? 2
                        : biome == hole ? 3 : -1;
                assertEquals(biome == hole ? 2 : index < 0 ? 0 : 1, entries, size + " " + biome.unwrapKey());
                if (biome == hole) {
                    assertTrue(stages.get(step).get(0).is(Identifier.parse("realistic_worldgen:blue_hole_seagrass")));
                    assertTrue(stages.get(step).get(1).is(Identifier.parse("realistic_worldgen:blue_hole_pickles")));
                    assertSame(order.features().get(4), stages.get(step).get(1).value(), size);
                }
                if (index >= 0) assertSame(order.features().get(index), stages.get(step).get(0).value(), size);
            }
        }
    }

    @Test void dryGrassIsSparseOnStonyDesertSandAndAbsentElsewhere() throws IOException {
        var generator = survey.decode(read(ROOT.resolve("resourcepacks/planet_presets")
                .resolve(PRESETS + "small.json")));
        var desert = survey.biomes.get(Identifier.parse("realistic_worldgen:stony_desert")).orElseThrow();
        var neighbor = survey.biomes.get(Identifier.parse("realistic_worldgen:hyperarid_desert")).orElseThrow();
        var origin = SectionPos.of(new ChunkPos(-3, 7), generator.getMinY() >> 4).origin();
        var features = generator.getBiomeGenerationSettings(desert).features()
                .get(GenerationStep.Decoration.RAW_GENERATION.ordinal()).stream()
                .filter(f -> f.is(Identifier.parse("realistic_worldgen:stony_desert_grass"))).toList();
        assertEquals(1, features.size());
        var grass = features.getFirst().value();
        assertTrue(grass.feature().is(Identifier.parse("minecraft:dry_grass")));

        var sand = new Surface(Blocks.SAND, 0);
        sand.place(generator, grass, origin, desert);
        assertEquals(2, sand.placed.size());
        sand.placed.forEach((pos, state) -> {
            assertEquals(144, pos.getY());
            assertTrue(state.is(Blocks.SHORT_DRY_GRASS) || state.is(Blocks.TALL_DRY_GRASS));
        });
        for (var bed : List.of(Blocks.GRAVEL, Blocks.STONE, Blocks.DIRT, Blocks.TERRACOTTA)) {
            var bare = new Surface(bed, 0);
            bare.place(generator, grass, origin, desert);
            assertTrue(bare.placed.isEmpty(), bed.toString());
        }
        var wet = new Surface(Blocks.SAND, 1);
        wet.place(generator, grass, origin, desert);
        assertTrue(wet.placed.isEmpty());
        var outside = new Surface(Blocks.SAND, 0);
        outside.place(generator, grass, origin, neighbor);
        assertTrue(outside.placed.isEmpty());
        var edge = new Surface(Blocks.SAND, 0);
        var random = RandomSource.create(847L);
        var first = new BlockPos(origin.getX() + random.nextInt(16), 144, origin.getZ() + random.nextInt(16));
        edge.place(generator, grass, origin, pos -> pos.equals(first) ? desert : neighbor);
        assertEquals(Map.of(first, sand.at(first)), edge.placed);
    }

    // Flat soil with an adjustable water layer. Let the real feature read its own writes.
    private static final class Surface {
        private final Block soil;
        private final int waterDepth;
        final Map<BlockPos, BlockState> placed = new HashMap<>();
        final List<BlockPos> checked = new ArrayList<>();

        Surface(Block soil, int waterDepth) {
            this.soil = soil;
            this.waterDepth = waterDepth;
        }

        BlockState at(BlockPos pos) {
            Block base = pos.getY() < 143 ? Blocks.STONE : pos.getY() == 143 ? soil
                    : pos.getY() < 144 + waterDepth ? Blocks.WATER : Blocks.AIR;
            return placed.getOrDefault(pos, base.defaultBlockState());
        }

        void place(PlanetChunkGenerator generator, PlacedFeature feature, BlockPos origin, Holder<Biome> biome) {
            place(generator, feature, origin, pos -> biome);
        }

        @SuppressWarnings("unchecked")
        void place(PlanetChunkGenerator generator, PlacedFeature feature, BlockPos origin,
                   Function<BlockPos, Holder<Biome>> biome) {
            var random = RandomSource.create(42L);
            var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                    new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getMinY" -> generator.getMinY();
                        case "getMaxY" -> generator.getMinY() + generator.getGenDepth() - 1;
                        case "getHeight" -> args == null ? generator.getGenDepth()
                                : 144 + (args[0] == Heightmap.Types.WORLD_SURFACE
                                        || args[0] == Heightmap.Types.WORLD_SURFACE_WG ? waterDepth : 0);
                        case "getBiome" -> biome.apply((BlockPos) args[0]);
                        case "getRandom" -> random;
                        case "scheduleTick", "scheduleUniqueTick" -> null;
                        case "getBlockState" -> {
                            var pos = ((BlockPos) args[0]).immutable();
                            checked.add(pos);
                            yield at(pos);
                        }
                        case "getFluidState" -> at((BlockPos) args[0]).getFluidState();
                        case "isFluidAtPosition" -> ((Predicate<FluidState>) args[1])
                                .test(at((BlockPos) args[0]).getFluidState());
                        case "isStateAtPosition" -> ((Predicate<BlockState>) args[1]).test(at((BlockPos) args[0]));
                        case "setBlock" -> {
                            placed.put(((BlockPos) args[0]).immutable(), (BlockState) args[1]);
                            yield true;
                        }
                        default -> throw new AssertionError(method);
                    });
            new FeaturePlacer(level, generator).placeWithBiomeCheck(feature, RandomSource.create(847L), origin);
        }
    }

    @Test void surveyDistinguishesRawQuartBlockAndGenerationLookups() {
        // Record the quart selected by the game's resolver independently of terrain generation.
        var selected = new AtomicReference<BlockPos>();
        var plains = survey.biomes.get(Identifier.parse("minecraft:plains")).orElseThrow();
        var resolver = BiomeSurvey.workerResolver((x, y, z) -> {
            selected.set(new BlockPos(x, y, z));
            return plains;
        });
        var lookup = BiomeSurvey.Lookup.create(847L, -64, 768, resolver);
        var boundary = new BlockPos(3320, 144, -2328);
        lookup.raw(boundary);
        assertEquals(new BlockPos(830, 36, -582), selected.get());
        lookup.block(boundary);
        assertEquals(new BlockPos(830, 35, -583), selected.get());
        lookup.block(boundary.above());
        assertEquals(new BlockPos(830, 36, -583), selected.get());

        var gate = lookup.generationPosition(boundary);
        assertEquals(new BlockPos(3312, 703, -2336), gate);
        lookup.block(gate);
        assertEquals(new BlockPos(828, 175, -584), selected.get());
        var interior = lookup.generationPosition(new BlockPos(3336, 144, -2312));
        lookup.block(interior);
        assertEquals(new BlockPos(831, 175, -581), selected.get());
        lookup.raw(interior);
        assertEquals(new BlockPos(832, 175, -580), selected.get());

        // 26.4.1 removed isFullResolutionBiomes. Exercise the same static layers
        // as WorldGenRegion and require both attributes to sample the block biome.
        var access = new RegistryAccess.ImmutableRegistryAccess(List.of(survey.biomes));
        var level = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
                new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "registryAccess" -> access;
                    case "dimensionType" -> survey.overworld;
                    case "getBiome" -> lookup.manager().getBiome((int) args[0], (int) args[1], (int) args[2]);
                    default -> throw new AssertionError(method);
                });
        var attributes = EnvironmentAttributeSystem.builder().addStaticLayers(level).build();
        for (var attribute : List.of(EnvironmentAttributes.NATURAL_MOB_SPAWNS,
                EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY)) {
            selected.set(null);
            attributes.getValue(attribute, interior);
            assertEquals(new BlockPos(831, 175, -581), selected.get(), attribute.toString());
        }
    }

    @Test void vanillaIceCavesRemainAvailableOnlyThroughTheOverworldDelegate() throws IOException {
        // Same cold ocean column at the surface and underground, before authored claims.
        var surface = Climate.target(-.9f, 0, -.4f, .6f, 0, .65f);
        var underground = Climate.target(-.9f, 0, -.4f, .6f, .5f, .65f);
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
            assertTrue(source.baseClimateBiomes().getNoiseBiome(surface).is(Biomes.FROZEN_OCEAN), size);
            var cave = source.baseClimateBiomes().getNoiseBiome(underground);
            assertTrue(cave.is(Biomes.ICE_CAVES), size);
            assertTrue(source.possibleBiomes().contains(cave), size);
            for (var slot : PlanetBiomeSource.Named.values()) {
                assertFalse(source.named(slot).filter(holder -> holder.is(Biomes.ICE_CAVES)).isPresent(), size + " " + slot);
            }
        }
    }

    @Test void galeSteppeCarriesSparseStrawAndOccasionalDryGrassRustle() {
        var steppe = survey.biomes.getValue(Identifier.parse("realistic_worldgen:gale_steppe")).getAttributes();
        var particles = EnvironmentAttributes.AMBIENT_PARTICLES;
        var flecks = steppe.applyModifier(particles, List.of());
        assertEquals(1, flecks.size());
        var fleck = flecks.getFirst();
        var straw = assertInstanceOf(ColorParticleOption.class, fleck.particle());
        assertSame(ParticleTypes.TINTED_LEAVES, straw.getType());
        assertEquals(0xdc / 255f, straw.getRed(), 0.001f);
        assertEquals(0xbd / 255f, straw.getGreen(), 0.001f);
        assertEquals(0x70 / 255f, straw.getBlue(), 0.001f);
        // ClientLevel tries both radii 667 times per tick. Solid blocks skip the draw.
        double perSecond = 20 * 2 * 667 * (double) fleck.probability();
        assertTrue(perSecond > 1 && perSecond < 3, "all-air mean per second " + perSecond);

        var audio = EnvironmentAttributes.AMBIENT_SOUNDS;
        var sounds = steppe.applyModifier(audio, AmbientSounds.LEGACY_CAVE_SETTINGS);
        assertEquals(AmbientSounds.LEGACY_CAVE_SETTINGS.mood(), sounds.mood());
        assertTrue(sounds.loop().isEmpty());
        assertEquals(1, sounds.additions().size());
        var rustle = sounds.additions().getFirst();
        assertSame(SoundEvents.DRY_GRASS, rustle.soundEvent().value());
        double perMinute = 20 * 60 * rustle.tickChance();
        assertTrue(perMinute > 0.5 && perMinute <= 1, "mean rustles per minute " + perMinute);
    }

    @Test void subterraneanDeltaAddsSparseBubblesAndKeepsTheCaveMood() throws IOException {
        var key = EnvironmentAttributes.AMBIENT_PARTICLES;
        var delta = survey.biomes.getValue(Identifier.parse("realistic_worldgen:subterranean_delta")).getAttributes();
        var bubbles = delta.applyModifier(key, List.of());
        assertEquals(1, bubbles.size());
        var bubble = bubbles.getFirst();
        assertSame(ParticleTypes.BUBBLE, bubble.particle().getType());
        // Small seed 5 at (-5429, 93, -891) gives about 70 delta water draws per tick.
        double perMinute = 20 * 60 * 70 * (double) bubble.probability();
        assertTrue(perMinute >= 10 && perMinute <= 20, "mean bubbles per minute " + perMinute);
        assertEquals(2, delta.applyModifier(key, bubbles).size(), "append to existing particles");
        for (var neighbor : List.of("glowworm_lake", "deep_cave_lake", "subterranean_river")) {
            var attributes = survey.biomes.getValue(Identifier.parse("realistic_worldgen:" + neighbor)).getAttributes();
            assertTrue(attributes.applyModifier(key, List.of()).stream()
                    .noneMatch(p -> p.particle().getType() == ParticleTypes.BUBBLE), neighbor);
        }

        assertEquals(AmbientSounds.LEGACY_CAVE_SETTINGS,
                vanillaAmbience("subterranean_delta", "realistic_worldgen:ambient.subterranean_river.loop"));
    }

    @Test void lavaTubesKeepTheirLoopWithSparseBasaltDustAndDraught() throws IOException {
        var particles = EnvironmentAttributes.AMBIENT_PARTICLES;
        var tube = survey.biomes.getValue(Identifier.parse("realistic_worldgen:lava_tubes")).getAttributes();
        var grit = tube.applyModifier(particles, List.of());
        assertEquals(1, grit.size());
        var dust = assertInstanceOf(BlockParticleOption.class, grit.getFirst().particle());
        assertSame(ParticleTypes.FALLING_DUST, dust.getType());
        assertTrue(dust.getState().is(Blocks.BASALT));
        assertEquals(2, tube.applyModifier(particles, grit).size(), "append to existing particles");
        double perSecond = 20 * 2 * 667 * (double) grit.getFirst().probability();
        assertTrue(perSecond > 0 && perSecond <= 2.5, "all-air mean grains per second " + perSecond);

        var sounds = vanillaAmbience("lava_tubes", "realistic_worldgen:ambient.lava_tubes.loop");
        assertEquals(AmbientSounds.LEGACY_CAVE_SETTINGS.mood(), sounds.mood());
        assertEquals(1, sounds.additions().size());
        var draught = sounds.additions().getFirst();
        assertSame(SoundEvents.DRY_GRASS, draught.soundEvent().value());
        double perMinute = 20 * 60 * draught.tickChance();
        assertTrue(perMinute > 0 && perMinute <= 0.4, "mean draughts per minute " + perMinute);
    }

    @Test void hotSpringsKeepTheirLoopWithOccasionalSurfacePops() throws IOException {
        var sounds = vanillaAmbience("hot_springs", "realistic_worldgen:ambient.hot_springs.loop");
        assertEquals(1, sounds.additions().size());
        var pop = sounds.additions().getFirst();
        // The vent itself already makes the continuous upward column sound.
        assertSame(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, pop.soundEvent().value());
        double perMinute = 20 * 60 * pop.tickChance();
        assertTrue(perMinute >= 0.5 && perMinute <= 1.5, "mean pops per minute " + perMinute);
        assertEquals(AmbientSounds.LEGACY_CAVE_SETTINGS.mood(), sounds.mood());
        for (var neighbor : List.of("geyser_basins", "hydrothermal_vents", "travertine_terraces", "mud_volcanoes")) {
            var nearby = vanillaAmbience(neighbor, "realistic_worldgen:ambient." + neighbor + ".loop");
            assertTrue(nearby.additions().stream()
                    .noneMatch(a -> a.soundEvent().value() == SoundEvents.BUBBLE_COLUMN_BUBBLE_POP), neighbor);
        }
    }

    // The headless registry lacks Worldgen loops. Check the ID and decode the rest with vanilla.
    private static AmbientSounds vanillaAmbience(String name, String loop) throws IOException {
        var sounds = read(ROOT.resolve(BIOMES).resolve(name + ".json"))
                .getAsJsonObject("attributes").getAsJsonObject("minecraft:audio/ambient_sounds");
        assertEquals(loop, sounds.remove("loop").getAsString());
        var ops = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).createSerializationContext(JsonOps.INSTANCE);
        return AmbientSounds.CODEC.parse(ops, sounds).getOrThrow();
    }

    @Test void surveyPreservesVanillaParticleListsAndModifiers() {
        var key = EnvironmentAttributes.AMBIENT_PARTICLES;
        var mercury = survey.biomes.getValue(Identifier.parse("realistic_worldgen:mercury_caves")).getAttributes();
        var volcano = survey.biomes.getValue(Identifier.parse("realistic_worldgen:volcano")).getAttributes();
        var salar = survey.biomes.getValue(Identifier.parse("realistic_worldgen:salar")).getAttributes();
        var dust = mercury.applyModifier(key, List.of());
        assertEquals(1, dust.size());
        assertEquals(0.0008f, dust.getFirst().probability());
        var particle = assertInstanceOf(BlockParticleOption.class, dust.getFirst().particle());
        assertSame(ParticleTypes.FALLING_DUST, particle.getType());
        assertTrue(particle.getState().is(Blocks.IRON_BLOCK));
        var combined = volcano.applyModifier(key, dust);
        assertEquals(2, combined.size());
        assertEquals(dust.getFirst(), combined.getFirst());
        assertSame(ParticleTypes.WHITE_ASH, combined.getLast().particle().getType());
        assertTrue(salar.applyModifier(key, combined).isEmpty());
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

    @Test void allSurfaceRiverClassesUseVanillaRiverOrFrozenRiverAcrossPresets() throws IOException {
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
            for (var water : WaterClass.values()) {
                var reach = new RiverWaterClasses.Reach(water, false);
                var open = source.riverFor(reach, false, () -> false);
                assertTrue(open.is(Biomes.RIVER), size + " " + water);
                assertTrue(open.is(BiomeTags.IS_RIVER), size + " " + water);
                assertTrue(source.riverFor(reach, true, () -> false).is(Biomes.FROZEN_RIVER));
                assertEquals(open, source.riverFor(reach, true, () -> true));
                var heated = new RiverWaterClasses.Reach(water, true);
                assertEquals(open, source.riverFor(heated, true, () -> false));
            }
        }
    }

    @Test void steepBankRiverVotesAreSavedOnlyWhenEnabled() throws IOException {
        String key = "steep_bank_rivers";
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var overworld = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
            var source = overworld.getAsJsonObject("generator").getAsJsonObject("biome_source");
            assertEquals(new JsonPrimitive(true), source.get(key), size);
            for (Boolean mode : new Boolean[]{null, false, true}) {
                if (mode == null) source.remove(key);
                else source.addProperty(key, mode);
                var loaded = survey.decode(preset);
                var saved = survey.encode(loaded);
                assertEquals(Boolean.TRUE.equals(mode) ? new JsonPrimitive(true) : null,
                        saved.getAsJsonObject("biome_source").get(key), size);
                assertEquals(saved, survey.encode(loaded.withConfig(loaded.config)));
                var replay = preset.deepCopy();
                replay.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").add("generator", saved);
                assertEquals(saved, survey.encode(survey.decode(replay)));
            }
        }
    }

    @Test void aDryCornerDoesNotPutForestOverALakeOrOpenSea() throws IOException {
        var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + "small.json"));
        var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
        var config = new PlanetConfig(4096, 32, 8, .7, 1, .45, 63, PlanetConfig.Topology.BOUNDED, true);
        var planet = new PlanetModel(847, config);
        source.bind(planet);
        var lookup = BiomeSurvey.Lookup.create(847, -64, 768, source.createResolver(null));
        var ocean = new BlockPos(1698, 63, -206);
        var water = Map.of(ocean, "minecraft:lukewarm_ocean",
                new BlockPos(1058, 66, -1390), "minecraft:frozen_river",
                new BlockPos(1058, 66, -1358), "realistic_worldgen:bubble_lakes");
        water.forEach((pos, name) -> {
            var corner = planet.column(pos.getX() - 2, pos.getZ() - 2);
            var middle = planet.column(pos.getX(), pos.getZ());
            assertFalse(Double.isFinite(corner.water()));
            assertTrue(middle.water() >= middle.top(63) + 1);
            assertEquals(name, lookup.raw(pos), pos.toString());
            assertEquals(name, lookup.block(pos), pos.toString());
        });
        assertEquals("minecraft:stony_shore", lookup.block(new BlockPos(1694, 63, -210)));
        assertEquals("minecraft:beach", lookup.raw(new BlockPos(1714, 63, -1374)));
        assertEquals("minecraft:lush_caves", lookup.block(ocean.atY(22)));
    }

    @Test void waterMaterialCannotConsumeMarshBedsOrDryGround() {
        var water = Blocks.WATER.defaultBlockState();
        var ground = Blocks.STONE.defaultBlockState();
        for (var key : List.of(Biomes.SWAMP, Biomes.MANGROVE_SWAMP)) {
            var marsh = survey.biomes.get(key).orElseThrow();
            for (boolean submerged : new boolean[]{false, true})
                assertTrue(GroundCover.waterOnFloor(marsh, ground, water, submerged).is(Blocks.MUD));
        }
        var plains = survey.biomes.get(Biomes.PLAINS).orElseThrow();
        assertSame(ground, GroundCover.waterOnFloor(plains, ground, water, false));
        var ocean = survey.biomes.get(Biomes.FROZEN_OCEAN).orElseThrow();
        assertSame(water, GroundCover.waterOnFloor(ocean, ground, water, true));
    }

    @Test void underwaterVisibilityStillScalesWithBaseDistance() {
        var end = EnvironmentAttributes.WATER_FOG_END_DISTANCE;
        var multipliers = Map.of("glacial_flour_lakes", 0.3f, "peat_bog", 0.55f);
        multipliers.forEach((name, factor) -> {
            var biome = survey.biomes.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen", name));
            for (float base : new float[]{48, 96}) {
                assertEquals(base * factor, biome.getAttributes().applyModifier(end, base), 0.0001f, name);
            }
        });
    }

    @Test void alpineBedsAreSavedPerWorldAndUnaffectedBySettingsEdits() throws IOException {
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var overworld = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
            var json = overworld.getAsJsonObject("generator");
            String key = "alpine_lake_beds";
            assertEquals(new JsonPrimitive(true), json.get(key), size);
            for (Boolean flag : new Boolean[]{true, null, false}) {
                if (flag == null) json.remove(key);
                else json.addProperty(key, flag);
                var original = survey.decode(preset);
                var saved = survey.encode(original.withConfig(original.config));
                if (Boolean.TRUE.equals(flag)) assertEquals(new JsonPrimitive(true), saved.get(key), size);
                else assertFalse(saved.has(key), size);
                var replay = preset.deepCopy();
                replay.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").add("generator", saved);
                assertEquals(saved, survey.encode(survey.decode(replay)), size);
            }
        }
    }

    @Test void onlyNewPairedSmallAndMediumEnableCoastalKarst() throws IOException {
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var overworld = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
            var json = overworld.getAsJsonObject("generator");
            String key = "coastal_karst";
            boolean fresh = size.equals("small") || size.equals("medium");
            if (fresh) assertEquals(new JsonPrimitive(true), json.get(key), size);
            else assertFalse(json.has(key), size);
            for (Boolean coast : new Boolean[]{null, false, true}) {
                for (Boolean lake : new Boolean[]{null, false, true}) {
                    if (coast == null) json.remove(key);
                    else json.addProperty(key, coast);
                    if (lake == null) json.remove("alpine_lake_beds");
                    else json.addProperty("alpine_lake_beds", lake);
                    var original = survey.decode(preset);
                    var saved = survey.encode(original);
                    assertEquals(Boolean.TRUE.equals(coast) ? new JsonPrimitive(true) : null, saved.get(key), size);
                    assertEquals(Boolean.TRUE.equals(lake) ? new JsonPrimitive(true) : null, saved.get("alpine_lake_beds"), size);
                    var changed = original.withConfig(PlanetConfig.Size.SMALL.config()).withConfig(original.config);
                    assertEquals(saved, survey.encode(changed), size);
                    var replay = preset.deepCopy();
                    replay.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").add("generator", saved);
                    assertEquals(saved, survey.encode(survey.decode(replay)), size);
                }
            }
        }
    }

    @Test void sodaInletBedsRequireExplicitOptInOnSaveAndResize() throws IOException {
        String key = "soda_inlet_beds";
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var overworld = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
            var json = overworld.getAsJsonObject("generator");
            boolean fresh = size.equals("small") || size.equals("medium");
            assertEquals(fresh ? new JsonPrimitive(true) : null, json.get(key), size);
            var shore = json.get("raised_shores");
            for (int mode = 0; mode < 3; mode++) {
                if (mode == 0) json.remove(key);
                else json.addProperty(key, mode == 2);
                var loaded = survey.decode(preset);
                var resize = fresh ? PlanetConfig.Size.LARGE : PlanetConfig.Size.SMALL;
                for (var generator : List.of(loaded, loaded.withConfig(resize.config()))) {
                    var saved = survey.encode(generator);
                    assertEquals(mode == 2 ? new JsonPrimitive(true) : null, saved.get(key), size);
                    assertEquals(shore, saved.get("raised_shores"), size);
                    var replay = preset.deepCopy();
                    replay.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").add("generator", saved);
                    assertEquals(saved, survey.encode(survey.decode(replay)), size);
                }
            }
        }
    }

    @Test void boundedIceFrontsRoundTripIndependentlyOfCoastAndLake() throws IOException {
        String[] keys = {"bounded_ice_fronts", "coastal_karst", "alpine_lake_beds", "tapered_sea_stacks", "raised_shores"};
        for (String size : List.of("small", "medium", "large", "very_large")) {
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(PRESETS + size + ".json"));
            var overworld = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
            var json = overworld.getAsJsonObject("generator");
            boolean paired = size.equals("small") || size.equals("medium");
            if (paired) assertEquals(new JsonPrimitive(true), json.get(keys[0]), size);
            else assertFalse(json.has(keys[0]), size);
            assertEquals(new JsonPrimitive(true), json.get(keys[3]), size);
            if (size.equals("very_large")) assertFalse(json.has(keys[4]), size);
            else assertEquals(new JsonPrimitive(true), json.get(keys[4]), size);
            for (int mask = 0; mask < 243; mask++) {
                int digits = mask;
                for (String key : keys) {
                    int state = digits % 3;
                    if (state == 0) json.remove(key);
                    else json.addProperty(key, state == 2);
                    digits /= 3;
                }
                var original = survey.decode(preset);
                var saved = survey.encode(original);
                var replacement = size.equals("small") ? PlanetConfig.Size.MEDIUM : PlanetConfig.Size.SMALL;
                var changed = original.withConfig(replacement.config());
                var edited = survey.encode(changed);
                for (String key : keys) {
                    var expected = new JsonPrimitive(true).equals(json.get(key)) ? new JsonPrimitive(true) : null;
                    assertEquals(expected, saved.get(key), key + " " + size + " " + mask);
                    assertEquals(expected, edited.get(key), key + " " + size + " " + mask);
                }
                assertEquals(saved, survey.encode(changed.withConfig(original.config)));
                var replay = preset.deepCopy();
                replay.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").add("generator", saved);
                assertEquals(saved, survey.encode(survey.decode(replay)));
            }
        }
    }

    @Test void overridesOnlyAddNamedSlotsAndEnableSurfaceClaims() throws IOException {
        for (String size : List.of("small", "medium", "large", "very_large")) {
            String file = PRESETS + size + ".json";
            var preset = read(ROOT.resolve("resourcepacks/planet_presets").resolve(file));
            var source = (PlanetBiomeSource) survey.decode(preset).getBiomeSource();
            var slots = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            var seen = new HashSet<Identifier>();
            for (var slot : PlanetBiomeSource.Named.values()) {
                if (RiverWaterClasses.BIOMES.contains(slot)) {
                    assertFalse(source.has(slot), size + " retired " + slot.field);
                    continue;
                }
                assertTrue(source.has(slot), size + " missing " + slot.field);
                var holder = source.named(slot).orElseThrow();
                var id = holder.unwrapKey().orElseThrow().identifier();
                assertTrue(source.possibleBiomes().contains(holder), id.toString());
                assertTrue(seen.add(id), size + " duplicate " + id);
                assertEquals(id.toString(), slots.remove(slot.field).getAsString(), size + " " + slot.field);
            }
            assertEquals(63, seen.size(), size);
            // Saved presets may still contain a removed optional field.
            var legacy = read(ROOT.resolve("resourcepacks/planet_presets").resolve(file));
            var oldSlots = legacy.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").getAsJsonObject("biome_source");
            oldSlots.addProperty("fairy_chimneys", "realistic_worldgen:fairy_chimneys");
            var oldSource = (PlanetBiomeSource) survey.decode(legacy).getBiomeSource();
            assertEquals(source.possibleBiomes(), oldSource.possibleBiomes(), size);
            // New worlds opt into the independent surface rules.
            assertEquals(new com.google.gson.JsonPrimitive(true), slots.remove("moor_delta_claims"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), slots.remove("delta_shallows"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), slots.remove("malpais_claims"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), slots.remove("bubble_lake_claims"), size);
            // Only paired presets supply the Gale Steppe biome. Both kinds of new
            // planet enable old-growth snags. Leave that shared field in the full diff.
            var generator = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.remove("gale_steppe_rims"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.get("old_growth_snags"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.get("kaolin_pockets"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.get("greisen_pockets"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.get("bauxite_crusts"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.get("cave_onyx"), size);
            assertEquals(new com.google.gson.JsonPrimitive(true), generator.get("micro_geodes"), size);
            if (size.equals("small") || size.equals("medium"))
                assertEquals(new JsonPrimitive(true), generator.remove("coastal_karst"), size);
            if (size.equals("small") || size.equals("medium"))
                assertEquals(new JsonPrimitive(true), generator.remove("bounded_ice_fronts"), size);
            // The unprefixed resource belongs to the World Generator dependency.
            try (var stream = PlanetChunkGenerator.class.getResourceAsStream("/" + file)) {
                assertNotNull(stream, file);
                var original = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                assertEquals(original, preset, size + " changed World Generator settings");
            }
        }
    }
}
