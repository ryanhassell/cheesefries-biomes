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
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import org.realisticworldgen.planet.PlanetModel;

/** Headless generator inputs. No game, save, client registries or Fabric callbacks. */
final class BiomeSurvey {
    final MappedRegistry<Biome> biomes;
    final DimensionType overworld;
    private final RegistryOps<JsonElement> ops;

    BiomeSurvey(Path root) throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        var vanilla = VanillaRegistries.createWorldLookup();
        overworld = vanilla.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD).value();
        var vanillaOps = vanilla.createSerializationContext(JsonOps.INSTANCE);
        vanilla.lookupOrThrow(Registries.BIOME).listElements()
                .forEach(h -> biomes.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        try (var entries = Files.list(root.resolve(BiomePackTests.BIOMES))) {
            for (Path path : entries.filter(p -> p.toString().endsWith(".json")).toList()) {
                var id = Identifier.fromNamespaceAndPath("realistic_worldgen",
                        path.getFileName().toString().replace(".json", ""));
                var data = BiomePackTests.read(path);
                // These two unrelated attributes reference mod-only sounds and particles.
                var attributes = data.getAsJsonObject("attributes");
                attributes.remove("minecraft:audio/ambient_sounds");
                attributes.remove("minecraft:visual/ambient_particles");
                var biome = Biome.DIRECT_CODEC.parse(vanillaOps, data)
                        .getOrThrow(error -> new IllegalArgumentException(id + " " + error));
                biomes.register(ResourceKey.create(Registries.BIOME, id), biome, RegistrationInfo.BUILT_IN);
            }
        }
        biomes.freeze();
        var others = vanilla.listRegistries().filter(r -> !r.key().equals(Registries.BIOME));
        ops = HolderLookup.Provider.create(Stream.concat(others, Stream.of(biomes)))
                .createSerializationContext(JsonOps.INSTANCE);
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

    // The optional census counts biome exposure, including sea. It cannot measure births.
    public static void main(String[] args) throws IOException, URISyntaxException {
        if (args.length == 5 && args[3].equals("strongholds")) {
            StrongholdAudit.compare(Path.of(args[4]), Path.of(args[0]), args[1], Long.parseLong(args[2]));
            return;
        }
        boolean points = args.length >= 6 && args.length % 2 == 0 && args[3].equals("points");
        boolean coasts = args.length == 4 && args[3].equals("coasts");
        if (!points && args.length != 4) {
            throw new IllegalArgumentException("Expected jar, preset, seed, then a grid step, coasts, points x z [x z ...]"
                    + " or strongholds <no-tag control jar>");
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
                    source.createResolver(null));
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
