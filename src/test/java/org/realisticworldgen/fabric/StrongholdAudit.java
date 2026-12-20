package org.realisticworldgen.fabric;

import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;
import org.realisticworldgen.planet.PlanetModel;

/** Offline 26.4.1 ring and start audit. Run one bounded preset per JVM with the Biomes test classpath. */
final class StrongholdAudit {
    private static final Set<String> ADDITIONS = Set.of(
            "realistic_worldgen:caldera", "realistic_worldgen:crater_lake", "realistic_worldgen:fynbos",
            "realistic_worldgen:paramo", "realistic_worldgen:tepui_summit", "realistic_worldgen:tepui_talus",
            "realistic_worldgen:tepui_wall", "realistic_worldgen:volcano");

    public static void main(String[] args) throws IOException, URISyntaxException {
        if (args.length != 4 || !Set.of("small", "medium").contains(args[2])) {
            throw new IllegalArgumentException("Expected <control.jar> <candidate.jar> <small|medium> <seed>");
        }
        compare(Path.of(args[0]), Path.of(args[1]), args[2], Long.parseLong(args[3]));
    }

    // Both sides share a generator. Reject any extra jar change that could invalidate that comparison.
    private static void checkInputs(Path before, Path after) throws IOException {
        for (Path root : List.of(before, after)) {
            try (var files = Files.walk(root)) {
                for (var file : files.filter(Files::isRegularFile).toList()) {
                    var name = root.relativize(file).toString();
                    if (name.equals("data/minecraft/tags/worldgen/biome/is_overworld.json")) continue;
                    if (Files.mismatch(before.resolve(name), after.resolve(name)) != -1) {
                        throw new AssertionError("Unexpected jar difference in " + name);
                    }
                }
            }
        }
    }

    private static Set<String> tag(Path vanilla, Path pack, String name) throws IOException {
        String resource = "data/minecraft/tags/worldgen/biome/" + name + ".json";
        var result = new TreeSet<String>();
        var base = BiomePackTests.read(vanilla.resolve(resource));
        base.getAsJsonArray("values").forEach(element -> result.add(element.getAsString()));
        if (Files.exists(pack.resolve(resource))) {
            var addition = BiomePackTests.read(pack.resolve(resource));
            if (addition.has("replace") && addition.get("replace").getAsBoolean()) {
                throw new AssertionError("Unexpected replacement of " + resource);
            }
            for (var element : addition.getAsJsonArray("values")) {
                if (!result.add(element.getAsString())) throw new AssertionError("Duplicate tag entry " + element);
            }
        }
        return result;
    }

    private static HolderSet<Biome> holders(PlanetBiomeSource source, Set<String> names) {
        var list = source.possibleBiomes().stream()
                .filter(h -> names.contains(h.unwrapKey().orElseThrow().identifier().toString())).toList();
        if (list.size() != names.size()) throw new AssertionError("Unresolved tag");
        return HolderSet.direct(list);
    }

    private static StrongholdStructure stronghold(Structure original, HolderSet<Biome> allowed) {
        return new StrongholdStructure(new Structure.StructureSettings(allowed,
                original.spawnOverrides(), original.step(), original.terrainAdaptation()));
    }

    private static List<ChunkPos> rings(PlanetChunkGenerator gen, long seed, RandomState random, StrongholdStructure structure,
                                        ConcentricRingsStructurePlacement placement) {
        var sets = new MappedRegistry<StructureSet>(Registries.STRUCTURE_SET, Lifecycle.stable());
        sets.register(BuiltinStructureSets.STRONGHOLDS, new StructureSet(Holder.direct(structure), placement),
                RegistrationInfo.BUILT_IN);
        sets.freeze();
        var state = ChunkGeneratorStructureState.createForNormal(random, seed, gen.getOrigin(random),
                gen.getBiomeSource(), sets);
        return state.getRingPositionsFor(placement);
    }

    private record Piece(Class<?> type, BoundingBox box) {}
    private record Start(List<Piece> pieces, BoundingBox box, BoundingBox portal) {
        boolean portalInside(int half) {
            return portal.minX() >= -half && portal.maxX() < half && portal.minZ() >= -half && portal.maxZ() < half;
        }

        @Override public String toString() { return pieces.size() + "/" + box + "/" + portal; }
    }

    private static Start generate(PlanetChunkGenerator gen, long seed, RandomState random, Climate.Sampler sampler,
                                  ChunkPos chunk, StrongholdStructure structure, Holder<Biome> biome) {
        var start = structure.generate(Holder.direct(structure), Level.OVERWORLD, RegistryAccess.EMPTY, gen,
                gen.getBiomeSource(), sampler, random, null, seed, chunk,
                LevelHeightAccessor.create(gen.getMinY(), gen.getGenDepth()), structure.biomes()::contains);
        if ((start != null) != structure.biomes().contains(biome)) {
            throw new AssertionError("Start disagrees with biome gate at " + chunk + " " + biome.unwrapKey());
        }
        if (start == null) return null;
        var portal = start.getPieces().stream().filter(StrongholdPieces.PortalRoom.class::isInstance)
                .findFirst().orElseThrow().getBoundingBox();
        var pieces = start.getPieces().stream().map(p -> new Piece(p.getClass(), p.getBoundingBox())).toList();
        return new Start(pieces, start.getBoundingBox(), portal);
    }

    // Synthetic positive control for the tag gate only. The actual rings below use real terrain.
    private static boolean accepts(PlanetChunkGenerator gen, long seed, RandomState random, Climate.Sampler sampler,
                                   StrongholdStructure structure, Holder<Biome> forced) {
        var ctx = new Structure.GenerationContext(RegistryAccess.EMPTY, gen, gen.getBiomeSource(), sampler,
                (x, y, z) -> {
                    if (x != 4 || y != 0 || z != -4) throw new AssertionError("Unexpected validity position");
                    return forced;
                }, random, null, null, seed, new ChunkPos(1, -1),
                LevelHeightAccessor.create(gen.getMinY(), gen.getGenDepth()), structure.biomes()::contains);
        return structure.findValidGenerationPoint(ctx).isPresent();
    }

    static void compare(Path control, Path candidate, String size, long seed) throws IOException, URISyntaxException {
        // A classpath resource lookup can resolve our additive tag before Minecraft's base file.
        var minecraft = Path.of(Biome.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var game = FileSystems.newFileSystem(minecraft);
             var baseline = FileSystems.newFileSystem(control);
             var proposed = FileSystems.newFileSystem(candidate)) {
            var mc = game.getPath("/");
            var before = baseline.getPath("/");
            var after = proposed.getPath("/");
            checkInputs(before, after);
            String path = "resourcepacks/planet_presets/" + BiomePackTests.PRESETS + size + ".json";
            var survey = new BiomeSurvey(before);
            var gen = survey.decode(BiomePackTests.read(before.resolve(path)));
            var source = (PlanetBiomeSource) gen.getBiomeSource();
            var vanilla = VanillaRegistries.createWorldLookup();
            // PlanetBiomeSource uses the bound model for its columns. The audit needs no terrain material pass.
            var random = RandomState.createForTesting(vanilla.lookupOrThrow(Registries.NOISE), seed,
                    vanilla.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).value());
            var sampler = random.createClimateSampler(SamplerContext.builder().enableCaches().build());
            var original = vanilla.lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.STRONGHOLD).value();
            var defaults = (ConcentricRingsStructurePlacement) vanilla.lookupOrThrow(Registries.STRUCTURE_SET)
                    .getOrThrow(BuiltinStructureSets.STRONGHOLDS).value().placement();
            for (Path root : List.of(before, after)) {
                if (!tag(mc, root, "has_structure/stronghold").equals(Set.of("#minecraft:is_overworld"))) {
                    throw new AssertionError("Unexpected stronghold tag");
                }
            }
            var preferred = tag(mc, before, "stronghold_biased_to");
            if (!preferred.equals(tag(mc, after, "stronghold_biased_to"))) throw new AssertionError("Preference changed");
            var placement = new ConcentricRingsStructurePlacement(defaults.distance(), defaults.spread(),
                    defaults.count(), holders(source, preferred));
            var oldKeys = tag(mc, before, "is_overworld");
            var newKeys = tag(mc, after, "is_overworld");
            var added = new TreeSet<>(newKeys);
            added.removeAll(oldKeys);
            // Pin the custom delta by name and keep the vanilla-only cave in both sets.
            var expected = new TreeSet<String>();
            source.possibleBiomes().forEach(h -> expected.add(h.unwrapKey().orElseThrow().identifier().toString()));
            if (!added.equals(ADDITIONS) || !newKeys.containsAll(oldKeys) || !newKeys.equals(expected)
                    || !oldKeys.contains("minecraft:ice_caves") || !preferred.contains("minecraft:ice_caves")
                    || !preferred.contains("realistic_worldgen:mercury_caves") || !oldKeys.containsAll(preferred)) {
                throw new AssertionError("Expected 26.4.1 control plus the eight held keys, got " + added);
            }
            var a = stronghold(original, holders(source, oldKeys));
            var b = stronghold(original, holders(source, newKeys));
            System.out.printf("B2 %s seed %d side %d preferred %d allowed %d vs %d added %s%n",
                    size, seed, gen.config.side(), preferred.size(), oldKeys.size(), newKeys.size(), added);
            for (var biome : holders(source, added)) {
                if (accepts(gen, seed, random, sampler, a, biome) || !accepts(gen, seed, random, sampler, b, biome)) {
                    throw new AssertionError("Tag gate did not change for " + biome);
                }
            }
            System.out.println("B2 synthetic rejections to acceptances " + added.size());
            source.bind(new PlanetModel(seed, gen.config));
            System.out.println("B2 computing rings");
            var pos = rings(gen, seed, random, a, placement);
            System.out.println("B2 ring count " + pos.size());
            var pos2 = rings(gen, seed, random, b, placement);
            System.out.println("B2 identical positions " + pos.equals(pos2));
            if (!pos.equals(pos2) || pos.size() != defaults.count()) throw new AssertionError("Ring change");
            int validA = 0, validB = 0, changed = 0, inBounds = 0, portalsA = 0, portalsB = 0;
            int half = gen.config.side() / 2;
            var resolver = source.createResolver(sampler);
            var ids = new TreeMap<String, Integer>();
            for (ChunkPos chunk : pos) {
                // StrongholdStructure validates at ChunkPos.getWorldPosition() through the noise resolver.
                var biome = resolver.getNoiseBiome(chunk.x() * 4, 0, chunk.z() * 4);
                var key = biome.unwrapKey().orElseThrow().identifier().toString();
                ids.merge(key, 1, Integer::sum);
                var first = generate(gen, seed, random, sampler, chunk, a, biome);
                var second = generate(gen, seed, random, sampler, chunk, b, biome);
                if (first != null) {
                    validA++;
                    if (first.portalInside(half)) portalsA++;
                }
                if (second != null) {
                    validB++;
                    if (second.portalInside(half)) portalsB++;
                }
                if (!Objects.equals(first, second)) changed++;
                if (Math.abs(chunk.getMinBlockX() + 8) < half && Math.abs(chunk.getMinBlockZ() + 8) < half) inBounds++;
                System.out.printf("RING %d %d %s %s %s%n", chunk.x(), chunk.z(), key, first, second);
            }
            System.out.printf("B2 starts %d %d changed %d centersInside %d portalsInside %d %d IDs %s%n",
                    validA, validB, changed, inBounds, portalsA, portalsB, ids);
            if (changed != 0) throw new AssertionError("Changed stronghold starts or piece geometry " + changed);
        }
    }
}
