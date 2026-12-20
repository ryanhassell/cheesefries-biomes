package org.realisticworldgen.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import org.realisticworldgen.planet.PlanetModel;

/** Headless generator inputs. No game, save, client registries or Fabric callbacks. */
final class BiomeSurvey {
    final MappedRegistry<Biome> biomes;
    private final RegistryOps<JsonElement> ops;

    BiomeSurvey(Path root) throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        var vanilla = VanillaRegistries.createWorldLookup();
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

    // The optional census counts biome exposure, including sea. It cannot measure births.
    public static void main(String[] args) throws IOException {
        if (args.length != 4) throw new IllegalArgumentException("Expected jar, preset, seed and grid step");
        try (var jar = FileSystems.newFileSystem(Path.of(args[0]))) {
            var survey = new BiomeSurvey(jar.getPath("/"));
            var preset = jar.getPath("/resourcepacks/planet_presets/" + BiomePackTests.PRESETS + args[1] + ".json");
            var generator = survey.decode(BiomePackTests.read(preset));
            int step = Integer.parseInt(args[3]);
            int side = generator.config.side();
            if (step <= 0 || step % 8 != 0 || side % step != 0) {
                throw new IllegalArgumentException("Use a multiple of 8 dividing the side for centered quart sampling");
            }
            var model = new PlanetModel(Long.parseLong(args[2]), generator.config);
            var source = (PlanetBiomeSource) generator.getBiomeSource();
            source.bind(model);
            var counts = new TreeMap<String, Long>();
            int first = -side / 2 + step / 2;
            for (int z = first; z < side / 2; z += step) {
                for (int x = first; x < side / 2; x += step) {
                    var column = model.column(x, z);
                    int y = column.top(generator.config.seaLevel());
                    if (Double.isFinite(column.water())) y = Math.max(y, (int) Math.floor(column.water()));
                    var biome = source.getNoiseBiome(x >> 2, y >> 2, z >> 2, null);
                    String key = biome.unwrapKey().orElseThrow().identifier().toString();
                    counts.merge(key, 1L, Long::sum);
                }
            }
            System.out.printf("Surface %s seed %s step %d offset %d%n", args[1], args[2], step, step / 2);
            counts.forEach((id, count) -> System.out.println(id + " " + count));
        }
    }
}
