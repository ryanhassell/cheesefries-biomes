package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.CubeAtlas;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetConfig;

/** SV-F2. Harvestable berries in sunlit woodland clearings, after all tree spill has settled. */
final class ForestBerryGaps {
    private static final Identifier THAW = Identifier.parse("realistic_worldgen:thermokarst");
    private static final Identifier PEAT = Identifier.parse("realistic_worldgen:frozen_peat");
    private static final TagKey<Biome> GAPS = TagKey.create(Registries.BIOME,
            Identifier.parse("cheesefries_biomes:berry_clearings"));

    private ForestBerryGaps() {}

    static void place(PlanetChunkGenerator generator, ChunkAccess chunk, long seed) {
        place(generator.config, chunk, seed, (x, z) -> {
            var planet = generator.model();
            var column = planet.column(x, z);
            return new Stand(column.height(), planet.ecoregions().at(x, z, column));
        });
    }

    record Stand(double ground, Ecoregions.Region region) {}
    interface Sample { Stand at(int x, int z); }

    static double weight(Ecoregions.Region r) {
        if (r.band() < 1 || r.band() > 3) return 0;
        return switch (r.zone()) {
            case COOL_WOODLAND, COOL_FOREST, COOL_OLD_GROWTH, MONTANE_WOODLAND -> 1;
            case RIPARIAN -> r.band() <= 2 ? 1 : 0;
            case WARM_FOREST -> .4;
            default -> 0;
        };
    }

    // Rank a 16-block cell in canonical coordinates. Stay one cell inside cube faces
    // so a clump cannot approach another across a rotated join.
    private static long rank(PlanetConfig config, long seed, int x, int z) {
        int n = config.side() / 16, half = n / 2, face = 0;
        switch (config.topology()) {
            case BOUNDED -> {
                if (x < -half || z < -half || x >= half || z >= half) return -1;
            }
            case WRAPPED -> {
                x = Math.floorMod(x + half, n) - half;
                z = Math.floorMod(z + half, n) - half;
            }
            case CUBE -> {
                face = CubeAtlas.faceAt(config.side(), x * 16 + 8, z * 16 + 8);
                if (face < 0) return -1;
                x -= (int) CubeAtlas.originX(config.side(), face) / 16;
                z -= (int) CubeAtlas.originZ(config.side(), face) / 16;
                if (x < 1 || z < 1 || x >= n - 1 || z >= n - 1) return -1;
            }
        }
        return Noise.mix(seed ^ 0x4b52494553L ^ face * 0xd1342543de82ef95L
                ^ x * 0x9e3779b97f4a7c15L ^ z * 0x632be59bd9b4e019L) >>> 1;
    }

    // Adjacent cells cannot both win. Centres at local 4..11 are at least 25 blocks apart.
    static long candidate(PlanetConfig config, long seed, int cx, int cz) {
        long key = rank(config, seed, cx, cz);
        // Start at vanilla taiga's one opportunity per 32 chunks, before the spacing and site checks.
        if (key < 0 || key >= (1L << 58)) return -1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            long other = rank(config, seed, cx + dx, cz + dz);
            if (other >= 0 && other <= key) return -1;
        }
        return key;
    }

    static boolean eligible(Holder<Biome> biome) {
        if (!biome.is(GAPS)) return false;
        // Also respect a data pack that adds vanilla berries to a tagged wood.
        for (var step : biome.value().getGenerationSettings().features())
            for (var feature : step)
                if (feature.unwrapKey().filter(k -> k.identifier().getPath().startsWith("patch_berry_")).isPresent())
                    return false;
        return true;
    }

    static void place(PlanetConfig config, ChunkAccess chunk, long seed, Sample sample) {
        var cell = chunk.getPos();
        long key = candidate(config, seed, cell.x(), cell.z());
        if (key < 0 || !chunk.getAllStarts().isEmpty()) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;

        List<BlockPos> lowland = null, montane = null, boreal = null;
        for (int attempt = 0; attempt < 4; attempt++) {
            long shape = Noise.mix(key + attempt);
            int x = cell.getMinBlockX() + 4 + (int) (shape & 7);
            int z = cell.getMinBlockZ() + 4 + (int) ((shape >>> 3) & 7);
            int y = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
            if (y <= chunk.getMinY() || y >= chunk.getMaxY()) continue;
            var biome = chunk.getBiome(x, y, z);
            if (!eligible(biome)) continue;
            var center = new BlockPos(x, y, z);
            if (!open(chunk, center, biome)) continue;
            boolean upland = biome.is(Biomes.WINDSWEPT_FOREST);
            boolean thaw = biome.is(THAW);
            if (thaw) {
                if (boreal == null) boreal = trunks(chunk, biome);
            } else if (upland) {
                if (montane == null) montane = trunks(chunk, biome);
            } else if (lowland == null) lowland = trunks(chunk, null);
            var trunks = thaw ? boreal : upland ? montane : lowland;
            if (trunks.isEmpty()) continue;
            if (!gap(center, trunks)) continue;
            var sites = new ArrayList<BlockPos>(12);
            sites.add(center);
            int across = 0, along = 0;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                int d = dx * dx + dz * dz;
                if (d == 0 || d > 4 || sites.size() == 12) continue;
                if (Noise.unit(shape ^ ((dx + 2) * 5 + dz + 2)) >= (d == 1 ? .78 : d == 2 ? .56 : .33)) continue;
                int h = Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x + dx, z + dz);
                if (Math.abs(h - y) > 1) continue;
                var p = new BlockPos(x + dx, h, z + dz);
                if (!open(chunk, p, biome) || !gap(p, trunks)) continue;
                sites.add(p);
                if (dz == 0) across++;
                if (dx == 0) along++;
            }
            if (across == 0 || along == 0) continue;
            // Only a viable clump needs a model read. Keep every bush within two blocks of grade.
            var stand = sample.at(x, z);
            if (upland && (stand.region().zone() != Ecoregions.Zone.MONTANE_WOODLAND
                    || stand.region().band() < 2)) continue;
            if (thaw && !woodedThaw(stand.region())) continue;
            if (!thaw && Noise.unit(key ^ 0x71eL) >= weight(stand.region())) return;
            if (Math.abs(y - stand.ground()) > 1) return;
            for (var p : sites) if (Math.abs(p.getY() - stand.ground()) > 1) return;
            // Within radius two only the four axial tips can lose their link to the centre.
            // Check the finished footprint so a diagonal link chosen later also counts.
            for (int i = sites.size() - 1; i > 0; i--) {
                var p = sites.get(i);
                if (p.distSqr(center) < 4 || touches(sites, p)) continue;
                sites.remove(i);
                if (p.getX() == x) along--;
                else across--;
            }
            if (across == 0 || along == 0) return; // No row, singleton or reroll at another centre.
            for (var p : sites) {
                double roll = Noise.unit(shape ^ 0x59416765L ^ ((p.getX() - x) * 5 + p.getZ() - z));
                int age = roll < .15 ? 0 : roll < .40 ? 1 : roll < .65 ? 2 : 3;
                var bush = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, age);
                chunk.setBlockState(p.above(), bush, Block.UPDATE_SKIP_ON_PLACE);
            }
            return;
        }
    }

    private static boolean touches(List<BlockPos> sites, BlockPos p) {
        // Squared distance <= 3 permits one step on each axis, including up a slope.
        for (var other : sites) if (other != p && other.distSqr(p) <= 3) return true;
        return false;
    }

    private static boolean open(ChunkAccess chunk, BlockPos p, Holder<Biome> biome) {
        return p.getY() > chunk.getMinY() && p.getY() < chunk.getMaxY()
                && chunk.getBiome(p.getX(), p.getY(), p.getZ()) == biome
                && chunk.getBiome(p.getX(), p.getY() + 1, p.getZ()) == biome
                && soil(chunk, p, biome) && chunk.getBlockState(p).is(BlockTags.SUPPORTS_VEGETATION)
                && chunk.getBlockState(p.above()).is(Blocks.AIR);
    }

    private static boolean woodedThaw(Ecoregions.Region region) {
        return region.band() == 1 && switch (region.zone()) {
            case BOREAL_TAIGA, BOREAL_CLOSED, BOREAL_OLD_GROWTH -> true;
            default -> false;
        };
    }

    private static boolean soil(ChunkAccess chunk, BlockPos p, Holder<Biome> biome) {
        var floor = chunk.getBlockState(p);
        var under = chunk.getBlockState(p.below());
        if (biome.is(THAW)) return thawSoil(floor, under.getBlock().builtInRegistryHolder());
        return floor.is(Blocks.GRASS_BLOCK) && under.is(Blocks.DIRT);
    }

    static boolean thawSoil(BlockState floor, Holder<Block> under) {
        return floor.is(Blocks.PODZOL) && (under.is(PEAT) || under.is(Blocks.DIRT.builtInRegistryHolder()));
    }

    private static List<BlockPos> trunks(ChunkAccess chunk, Holder<Biome> required) {
        if (required != null && (chunk.getInhabitedTime() != 0 || !chunk.getBlockEntitiesPos().isEmpty())) return List.of();
        var logs = new ArrayList<BlockPos>();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int y = Heights.top(chunk, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y <= chunk.getMinY()) continue;
            var top = new BlockPos(x, y, z);
            var log = chunk.getBlockState(top);
            if (required != null) {
                // A cabin, deck or fenced yard is not a forest gap. Check during the existing trunk scan.
                if (log.is(BlockTags.PLANKS) || log.is(BlockTags.FENCES) || log.is(BlockTags.SLABS)
                        || log.is(BlockTags.STAIRS) || log.hasBlockEntity()) return List.of();
                if ((!log.is(Blocks.SPRUCE_LOG) && !log.is(Blocks.OAK_LOG)) || y >= chunk.getMaxY()
                        || chunk.getBiome(x, y, z) != required) continue;
                if (required.is(THAW)) {
                    if (log.is(Blocks.SPRUCE_LOG) && log.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y
                            && chunk.getBlockState(top.below()).is(Blocks.SPRUCE_LOG)
                            && chunk.getBiome(x, y - 1, z) == required && spruceCrown(chunk, top, required)) logs.add(top);
                    continue;
                }
                var leaves = chunk.getBlockState(top.above());
                if (!leaves.is(log.is(Blocks.SPRUCE_LOG) ? Blocks.SPRUCE_LEAVES : Blocks.OAK_LEAVES)
                        || leaves.getValue(BlockStateProperties.PERSISTENT)) continue;
            }
            if ((required != null || log.is(Blocks.OAK_LOG) || log.is(Blocks.BIRCH_LOG))
                    && log.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y
                    && chunk.getBlockState(top.below()).is(log.getBlock())) logs.add(top);
        }
        return logs;
    }

    // ThermokarstBlocks hangs foliage around the leaning axis, often below a bare tip.
    private static boolean spruceCrown(ChunkAccess chunk, BlockPos top, Holder<Biome> biome) {
        for (int h = 0; h <= 2; h++) for (var side : Direction.Plane.HORIZONTAL) {
            var p = top.below(h).relative(side);
            if ((p.getX() >> 4) != chunk.getPos().x() || (p.getZ() >> 4) != chunk.getPos().z()
                    || p.getY() < chunk.getMinY()) continue;
            var leaf = chunk.getBlockState(p);
            if (leaf.is(Blocks.SPRUCE_LEAVES) && !leaf.getValue(BlockStateProperties.PERSISTENT)
                    && chunk.getBiome(p.getX(), p.getY(), p.getZ()) == biome) return true;
        }
        return false;
    }

    private static boolean gap(BlockPos p, List<BlockPos> trunks) {
        int nearest = Integer.MAX_VALUE;
        for (var tree : trunks) {
            int dx = p.getX() - tree.getX(), dz = p.getZ() - tree.getZ();
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        return nearest >= 16 && nearest <= 100;
    }
}
