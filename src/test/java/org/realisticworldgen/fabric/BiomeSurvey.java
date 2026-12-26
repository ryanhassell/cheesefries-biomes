package org.realisticworldgen.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.realisticworldgen.planet.PlanetModel;

/** Headless generator inputs. No game, save, client registries or Fabric callbacks. */
final class BiomeSurvey {
    final MappedRegistry<Biome> biomes;
    final DimensionType overworld;
    private final RegistryOps<JsonElement> ops;

    // Bootstrap creates the built-in registries but skips the data reload. Without vanilla
    // tags, grass fails sapling survival and sand and water fail shore material checks.
    private static boolean tagsLoaded;
    private static synchronized void bootstrap() throws IOException {
        if (tagsLoaded) return;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var pack = ServerPacksSource.createVanillaPackSource().fullResources();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            var builtins = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            for (var tags : TagLoader.loadTagsForExistingRegistries(resources, builtins)) tags.apply();
        }
        tagsLoaded = true;
    }

    BiomeSurvey(Path root) throws IOException {
        bootstrap();
        biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        var registries = withPlacedFeatures(root, VanillaRegistries.createWorldLookup());
        overworld = registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD).value();
        var biomeOps = registries.createSerializationContext(JsonOps.INSTANCE);
        registries.lookupOrThrow(Registries.BIOME).listElements()
                .forEach(h -> biomes.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        try (var entries = Files.list(root.resolve(BiomePackTests.BIOMES))) {
            for (Path path : entries.filter(p -> p.toString().endsWith(".json")).toList()) {
                var id = Identifier.fromNamespaceAndPath("realistic_worldgen",
                        path.getFileName().toString().replace(".json", ""));
                var data = BiomePackTests.read(path);
                // Fabric registers biome loops and the fog and ash particles at runtime.
                // Keep vanilla particles, including append modifiers and explicit clears.
                var attributes = data.getAsJsonObject("attributes");
                var sounds = attributes.getAsJsonObject("minecraft:audio/ambient_sounds");
                if (sounds != null && sounds.has("loop")
                        && sounds.get("loop").getAsString().startsWith("realistic_worldgen:")) {
                    attributes.remove("minecraft:audio/ambient_sounds");
                }
                var particles = attributes.get("minecraft:visual/ambient_particles");
                if (particles != null) {
                    var options = particles.isJsonArray() ? particles.getAsJsonArray()
                            : particles.getAsJsonObject().getAsJsonArray("argument");
                    boolean removed = options.asList().removeIf(entry -> switch (entry.getAsJsonObject()
                            .getAsJsonObject("particle").get("type").getAsString()) {
                        case "realistic_worldgen:fog", "realistic_worldgen:ash" -> true;
                        default -> false;
                    });
                    if (removed && options.isEmpty()) attributes.remove("minecraft:visual/ambient_particles");
                }
                var biome = Biome.DIRECT_CODEC.parse(biomeOps, data)
                        .getOrThrow(error -> new IllegalArgumentException(id + " " + error));
                biomes.register(ResourceKey.create(Registries.BIOME, id), biome, RegistrationInfo.BUILT_IN);
            }
        }
        // The holders above belong to this survey. Bind their tags from the same archive,
        // including vanilla members before pack additions, on every comparison.
        var info = new PackLocationInfo("cheesefries_biomes", Component.literal("Biomes"),
                PackSource.BUILT_IN, Optional.empty());
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(vanilla, new PathPackResources(info, root)))) {
            biomes.bindTags(TagLoader.loadTagsForRegistry(resources, Registries.BIOME,
                    TagLoader.ElementLookup.fromWritableRegistry(biomes)));
        }
        biomes.freeze();
        // The vanilla climate presets capture biome holders when built. Rebuild them
        // against our tagged registry so crossing a vanilla border preserves tag lookups.
        var climateKey = Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST;
        var climate = new MappedRegistry<>(climateKey, Lifecycle.stable());
        climate.register(MultiNoiseBiomeSourceParameterLists.OVERWORLD,
                new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, biomes),
                RegistrationInfo.BUILT_IN);
        climate.register(MultiNoiseBiomeSourceParameterLists.NETHER,
                new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.NETHER, biomes),
                RegistrationInfo.BUILT_IN);
        climate.freeze();
        var others = registries.listRegistries()
                .filter(r -> !r.key().equals(Registries.BIOME) && !r.key().equals(climateKey));
        ops = HolderLookup.Provider.create(Stream.concat(others, Stream.of(biomes, climate)))
                .createSerializationContext(JsonOps.INSTANCE);
    }

    // Older control jars have no pack-local placed features. Resolve new ones before decoding biome lists.
    private static HolderLookup.Provider withPlacedFeatures(Path root, HolderLookup.Provider vanilla) throws IOException {
        var dir = root.resolve("data/realistic_worldgen/worldgen/placed_feature");
        if (!Files.isDirectory(dir)) return vanilla;
        var placed = new MappedRegistry<>(Registries.PLACED_FEATURE, Lifecycle.stable());
        vanilla.lookupOrThrow(Registries.PLACED_FEATURE).listElements()
                .forEach(h -> placed.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        var featureOps = vanilla.createSerializationContext(JsonOps.INSTANCE);
        try (var files = Files.list(dir)) {
            for (var path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var id = Identifier.fromNamespaceAndPath("realistic_worldgen",
                        path.getFileName().toString().replace(".json", ""));
                var data = BiomePackTests.read(path);
                // Vanilla bootstrap lacks Worldgen's registered shrub. Keep the real placement,
                // provider and state order, using distinguishable plants only for headless surveys.
                if (id.getPath().equals("moor_heather")
                        && !BuiltInRegistries.BLOCK.containsKey(Identifier.parse("realistic_worldgen:heather"))) {
                    for (var element : data.getAsJsonObject("feature").getAsJsonObject("to_place").getAsJsonArray("states")) {
                        var state = element.getAsJsonObject();
                        if (!state.get("id").getAsString().equals("realistic_worldgen:heather"))
                            throw new IllegalArgumentException("Unexpected heather state " + state);
                        String stage = state.remove("properties").getAsJsonObject().get("stage").getAsString();
                        state.addProperty("id", switch (stage) {
                            case "green" -> "minecraft:short_grass";
                            case "flowering" -> "minecraft:allium";
                            case "old" -> "minecraft:fern";
                            default -> throw new IllegalArgumentException("Unexpected heather stage " + stage);
                        });
                    }
                }
                var feature = PlacedFeature.DIRECT_CODEC.parse(featureOps, data).getOrThrow();
                placed.register(ResourceKey.create(Registries.PLACED_FEATURE, id), feature, RegistrationInfo.BUILT_IN);
            }
        }
        placed.freeze();
        var others = vanilla.listRegistries().filter(r -> !r.key().equals(Registries.PLACED_FEATURE));
        return HolderLookup.Provider.create(Stream.concat(others, Stream.of(placed)));
    }

    JsonObject encode(PlanetChunkGenerator generator) {
        return PlanetChunkGenerator.CODEC.codec().encodeStart(ops, generator).getOrThrow().getAsJsonObject();
    }

    PlanetChunkGenerator decode(JsonObject preset) {
        var generator = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").get("generator");
        return PlanetChunkGenerator.CODEC.codec().parse(ops, generator).getOrThrow();
    }

    // Fresh 26.4.1 chunks store the resolved biome at block resolution. Both
    // generation spawn attributes read that biome. Keep raw quarts for comparison.
    record Lookup(BiomeManager manager, int maxY) {
        static Lookup create(long seed, int minY, int height, NoiseBiomeResolver resolver) {
            int maxY = minY + height - 1;
            int low = QuartPos.fromBlock(minY), high = QuartPos.fromBlock(maxY);
            NoiseBiomeResolver bounded = (x, y, z) -> resolver.getNoiseBiome(x, Math.clamp(y, low, high), z);
            return new Lookup(new BiomeManager(bounded, BiomeManager.obfuscateSeed(seed)), maxY);
        }

        BlockPos generationPosition(BlockPos point) {
            return ChunkPos.containing(point).getWorldPosition().atY(maxY);
        }

        String raw(BlockPos pos) {
            return key(manager.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()),
                    QuartPos.fromBlock(pos.getZ())));
        }

        String block(BlockPos pos) {
            return key(manager.getBiome(pos));
        }

        private static String key(Holder<Biome> biome) {
            return biome.unwrapKey().orElseThrow().identifier().toString();
        }
    }

    private static BlockPos surface(PlanetModel model, int x, int z) {
        var column = model.column(x, z);
        int y = column.top(model.config.seaLevel());
        if (Double.isFinite(column.water())) y = Math.max(y, (int) Math.floor(column.water()));
        return new BlockPos(x, y, z);
    }

    private static void trace(PlanetModel model, Lookup lookup, int x, int z) {
        var pos = surface(model, x, z);
        var gate = lookup.generationPosition(pos);
        String key = lookup.block(pos);
        int same = 0, above = 0;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                var p = surface(model, gate.getX() + dx, gate.getZ() + dz);
                if (lookup.block(p).equals(key)) same++;
                if (lookup.block(p.above()).equals(key)) above++;
            }
        }
        System.out.printf("At %s quart=%s block=%s above=%s matchingBlockInChunk=%d/256 matchingAbove=%d/256%n",
                pos, lookup.raw(pos), key, lookup.block(pos.above()), same, above);
        System.out.printf("Generation %s spawnTableAndProbability=%s rawQuart=%s%n",
                gate, lookup.block(gate), lookup.raw(gate));
    }

    // Worldgen 0.14.0 marks worker lookups to enable bear-den checks. Newer
    // sources removed both the claim and its wrapper. Resolve this once per survey.
    static NoiseBiomeResolver workerResolver(NoiseBiomeResolver resolver) {
        try {
            var wrap = PlanetBiomeSource.class.getMethod("asWorker", NoiseBiomeResolver.class);
            return (NoiseBiomeResolver) wrap.invoke(null, resolver);
        } catch (NoSuchMethodException absent) {
            return resolver;
        } catch (ReflectiveOperationException failed) {
            throw new IllegalStateException("Cannot initialize Worldgen's biome resolver", failed);
        }
    }

    // The optional census counts biome exposure, including sea. It cannot measure births.
    public static void main(String[] args) throws IOException, URISyntaxException {
        if (args.length == 5 && args[3].equals("shore")) {
            ShoreExposureAudit.run(Path.of(args[0]), args[1], Long.parseLong(args[2]), Integer.parseInt(args[4]));
            return;
        }
        if (args.length == 5 && args[3].equals("strongholds")) {
            StrongholdAudit.compare(Path.of(args[4]), Path.of(args[0]), args[1], Long.parseLong(args[2]));
            return;
        }
        boolean points = args.length >= 6 && args.length % 2 == 0 && args[3].equals("points");
        boolean coasts = args.length == 4 && args[3].equals("coasts");
        if (!points && args.length != 4) {
            throw new IllegalArgumentException("Expected jar, preset, seed, then a grid step, coasts, points x z [x z ...]"
                    + " or shore <windows> or strongholds <no-tag control jar>");
        }
        try (var jar = FileSystems.newFileSystem(Path.of(args[0]))) {
            var survey = new BiomeSurvey(jar.getPath("/"));
            var preset = jar.getPath("/resourcepacks/planet_presets/" + BiomePackTests.PRESETS + args[1] + ".json");
            var generator = survey.decode(BiomePackTests.read(preset));
            int step = points || coasts ? 0 : Integer.parseInt(args[3]);
            int side = generator.config.side();
            if (!points && !coasts && (step <= 0 || step % 8 != 0 || side % step != 0)) {
                throw new IllegalArgumentException("Use a multiple of 8 dividing the side for centered quart sampling");
            }
            long seed = Long.parseLong(args[2]);
            var model = new PlanetModel(seed, generator.config);
            var source = (PlanetBiomeSource) generator.getBiomeSource();
            source.bind(model);
            var lookup = Lookup.create(seed, generator.getMinY(), generator.getGenDepth(),
                    workerResolver(source.createResolver(null)));
            if (coasts) {
                CoastAudit.run(model, lookup);
                return;
            }
            if (points) {
                for (int i = 4; i < args.length; i += 2) {
                    trace(model, lookup, Integer.parseInt(args[i]), Integer.parseInt(args[i + 1]));
                }
                return;
            }
            var counts = new TreeMap<String, long[]>();
            System.out.printf("Surface %s seed %s step %d offset %d%n", args[1], seed, step, step / 2);
            int first = -side / 2 + step / 2;
            for (int z = first; z < side / 2; z += step) {
                for (int x = first; x < side / 2; x += step) {
                    var pos = surface(model, x, z);
                    var gate = lookup.generationPosition(pos);
                    counts.computeIfAbsent(lookup.raw(pos), k -> new long[4])[0]++;
                    counts.computeIfAbsent(lookup.block(pos), k -> new long[4])[1]++;
                    counts.computeIfAbsent(lookup.block(gate), k -> new long[4])[2]++;
                    counts.computeIfAbsent(lookup.raw(gate), k -> new long[4])[3]++;
                }
                int row = (z - first) / step + 1;
                if (row % 128 == 0) System.out.printf("Row %d of %d%n", row, side / step);
            }
            System.out.println("Biome surfaceQuart surfaceBlock generationSpawnTableAndProbability generationRawQuart");
            counts.forEach((id, c) -> System.out.printf("%s %d %d %d %d%n", id, c[0], c[1], c[2], c[3]));
        }
    }
}
