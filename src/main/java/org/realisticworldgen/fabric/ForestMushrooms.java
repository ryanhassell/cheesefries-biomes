package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.Set;
import java.util.function.ToIntFunction;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.Wood;
import org.realisticworldgen.planet.CubeAtlas;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.TreeHollows;

/** SV-F2. A little humus and fruiting fungi beside dead wood or under a damp canopy. */
public final class ForestMushrooms implements ModInitializer {
    private static final TagKey<Biome> WOODS = TagKey.create(Registries.BIOME,
            Identifier.parse("cheesefries_biomes:mushroom_woods"));
    private static final Set<String> HEAVY = Set.of("dark_forest_vegetation", "brown_mushroom_dappled_forest",
            "brown_mushroom_taiga", "red_mushroom_taiga", "brown_mushroom_old_growth", "red_mushroom_old_growth",
            "brown_mushroom_swamp", "red_mushroom_swamp");

    @Override public void onInitialize() {
        // GENERATE follows LOAD, so finished trees and berries win. Retrogen can fire both events.
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            if (DecorationOrigin.allows(chunk)
                    && level.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator) {
                place(generator.config, chunk, level.getSeed(), (x, z) -> {
                    var model = generator.model();
                    var column = model.column(x, z);
                    return new Stand(column.height(), column.moisture(), TreeHollows.rate(model, x, z));
                }, p -> level.getRawBrightness(p, 0));
                StoneForestLitter.place(generator, chunk, level.getSeed());
            }
        });
    }

    record Stand(double height, double moisture, double rot) {}
    interface Sample { Stand at(int x, int z); }

    static boolean heavyFloor(Holder<Biome> biome) {
        for (var step : biome.value().getGenerationSettings().features())
            for (var feature : step)
                if (feature.unwrapKey().filter(k -> HEAVY.contains(k.identifier().getPath())).isPresent()) return true;
        return false;
    }

    static long key(PlanetConfig config, long seed, int x, int z) {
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
            }
        }
        return Noise.mix(seed ^ 0x46554e47494cL ^ face * 0xd1342543de82ef95L
                ^ x * 0x9e3779b97f4a7c15L ^ z * 0x632be59bd9b4e019L) >>> 1;
    }

    static void place(PlanetConfig config, ChunkAccess chunk, long seed, Sample sample, ToIntFunction<BlockPos> light) {
        var cell = chunk.getPos();
        long key = key(config, seed, cell.x(), cell.z());
        double roll = Noise.unit(key);
        if (key < 0 || roll >= .60 || !chunk.getAllStarts().isEmpty()) return;
        int x0 = cell.getMinBlockX(), z0 = cell.getMinBlockZ();
        int y = Heights.top(chunk, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + 8, z0 + 8);
        var wood = chunk.getBiome(x0 + 8, y, z0 + 8);
        if (!wood.is(WOODS) || !Blocks.PODZOL.defaultBlockState().is(BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT))
            return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;

        // One bounded heightmap pass. A rotated start and odd stride visit each column once.
        // Prefer a snag or fallen-tree stump. Keep one shaded floor candidate as a fallback.
        BlockPos floor = null;
        var top = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            int offset = ((int) key + 101 * i) & 255;
            int x = x0 + (offset & 15), z = z0 + (offset >>> 4);
            int h = Heights.top(chunk, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (h <= chunk.getMinY() || h >= chunk.getMaxY()) continue;
            top.set(x, h, z);
            var state = chunk.getBlockState(top);
            if (vertical(state)) {
                var base = deadWood(chunk, top, state);
                if (base != null && chunk.getBiome(x, base.getY(), z) == wood) {
                    cluster(chunk, wood, base, true, sample.at(x, z), key, roll, light);
                    return;
                }
            } else if (floor == null && roll < .20 && soil(state)
                    && Heights.top(chunk, Heightmap.Types.WORLD_SURFACE, x, z) >= h + 4
                    && chunk.getBiome(x, h, z) == wood && air(chunk, top) && shade(chunk, top) == 3) {
                floor = top.immutable();
            }
        }
        if (floor != null && !heavyFloor(wood))
            cluster(chunk, wood, floor, false, sample.at(floor.getX(), floor.getZ()), key, roll, light);
    }

    private static boolean vertical(BlockState state) {
        return state.hasProperty(BlockStateProperties.AXIS) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y
                && state.is(BlockTags.LOGS);
    }

    // Returns the soil below a stump or snag. A horizontal log itself is always left alone.
    static BlockPos deadWood(ChunkAccess chunk, BlockPos top, BlockState log) {
        var wood = Wood.of(log);
        if (wood == null || !vertical(log)) return null;
        var foot = top.below();
        if (soil(chunk.getBlockState(foot)) || chunk.getBlockState(foot).is(BlockTags.DIRT)) {
            if (!air(chunk, top)) return null;
            for (var side : Direction.Plane.HORIZONTAL) for (int d = 1; d <= 2; d++) {
                var p = top.relative(side, d);
                if (!inside(chunk, p)) break;
                for (int dy = -1; dy <= 1; dy++) {
                    var fallen = chunk.getBlockState(p.above(dy));
                    if (fallen.is(log.getBlock()) && fallen.getValue(BlockStateProperties.AXIS) == side.getAxis())
                        return foot;
                }
            }
        } else if (log.is(wood.stripped())) {
            // TreeHollowDecoration builds trunks 4–9 high with a stripped tip, hollows and sometimes a bee nest.
            for (int height = 1; height <= 9 && foot.getY() > chunk.getMinY(); height++, foot = foot.below()) {
                var part = chunk.getBlockState(foot);
                if (soil(part) || part.is(BlockTags.DIRT)) return height >= 4 ? foot : null;
                if (part.getBlock() instanceof TreeHollowBlock && part.getValue(TreeHollowBlock.WOOD) == wood) continue;
                if (part.is(Blocks.BEE_NEST)) continue;
                if (!vertical(part) || Wood.of(part) != wood) return null;
            }
        }
        return null;
    }

    private static void cluster(ChunkAccess chunk, Holder<Biome> wood, BlockPos base, boolean dead,
                                Stand stand, long key, double roll, ToIntFunction<BlockPos> light) {
        if (Math.abs(stand.height() - base.getY()) > 1 || (!dead && stand.moisture() < .55)) return;
        int cover = dead ? shade(chunk, base) : 3;
        double fungal = stand.rot() * (cover / 3.0);
        if (roll >= (dead ? .20 + .40 * fungal : .03 + .17 * fungal)) return;

        // An off-centre clump against one side of the wood. Commit only when a pair can survive.
        int dx = dead ? (int) (key >>> 11 & 1) : 0;
        int dz = dead ? 1 - dx : 0;
        int sign = (key & 1024) == 0 ? 1 : -1;
        var center = base.offset(sign * dx, 0, sign * dz);
        var sites = new ArrayList<BlockPos>(7);
        int conversions = 0;
        int size = 2 + (int) (Noise.unit(key ^ 0x53495a45L) * 6);
        int stride = 1 + (int) (key % 24);
        if (stride % 5 == 0) stride++;
        for (int i = 0; i < 25 && sites.size() < size; i++) {
            int slot = (12 + i * stride) % 25;
            int x = slot % 5 - 2, z = slot / 5 - 2;
            if (x * x + z * z > 4) continue;
            var p = center.offset(x, 0, z);
            if (!inside(chunk, p) || p.getY() <= chunk.getMinY()
                    || chunk.getBiome(p.getX(), p.getY(), p.getZ()) != wood
                    || chunk.getBiome(p.getX(), p.getY() + 1, p.getZ()) != wood) continue;
            if (!sites.isEmpty() && !touches(sites, p)) continue;
            var ground = chunk.getBlockState(p);
            if (!soil(ground) || !air(chunk, p) || (!dead && shade(chunk, p) < 3)) continue;
            if (ground.is(Blocks.GRASS_BLOCK)) {
                if (conversions == 3 || !chunk.getBlockState(p.below()).is(Blocks.DIRT)) continue;
                conversions++;
            }
            sites.add(p);
        }
        if (sites.size() < 2) return;
        // Move the last cap, keeping the connected floor cluster, its palette and the total count.
        boolean crown = dead && cover == 3 && base.getY() <= stand.height()
                && sites.getFirst().distManhattan(base) == 1 && shadedStump(chunk, wood, base.above(), light);
        for (var p : sites) {
            boolean onStump = crown && p.equals(sites.getLast());
            if (!onStump && chunk.getBlockState(p).is(Blocks.GRASS_BLOCK))
                chunk.setBlockState(p, Blocks.PODZOL.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
            int local = (p.getX() - base.getX()) * 7 + p.getZ() - base.getZ();
            var cap = Noise.unit(key ^ (0x524544L + local)) < (dead ? .5 : .25)
                    ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM;
            chunk.setBlockState(onStump ? base.above(2) : p.above(), cap.defaultBlockState(), Block.UPDATE_SKIP_ON_PLACE);
        }
    }

    // Only deadWood's one-block stump has air here. Use vanilla mushroom spread's raw light
    // and upward centre support checks without requesting a level chunk during generation.
    private static boolean shadedStump(ChunkAccess chunk, Holder<Biome> wood, BlockPos stump,
                                       ToIntFunction<BlockPos> light) {
        var cap = stump.above();
        if (cap.getY() > chunk.getMaxY() || !chunk.isLightCorrect() || !air(chunk, stump)
                || chunk.getBiome(stump.getX(), stump.getY(), stump.getZ()) != wood
                || chunk.getBiome(cap.getX(), cap.getY(), cap.getZ()) != wood) return false;
        var log = chunk.getBlockState(stump);
        return vertical(log) && log.isFaceSturdy(chunk, stump, Direction.UP, SupportType.CENTER)
                && light.applyAsInt(cap) < 13;
    }

    private static boolean touches(java.util.List<BlockPos> sites, BlockPos p) {
        for (var other : sites)
            if (Math.abs(other.getX() - p.getX()) <= 1 && Math.abs(other.getZ() - p.getZ()) <= 1) return true;
        return false;
    }

    private static boolean inside(ChunkAccess chunk, BlockPos p) {
        return (p.getX() >> 4) == chunk.getPos().x() && (p.getZ() >> 4) == chunk.getPos().z();
    }

    private static boolean soil(BlockState s) { return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL); }
    private static boolean air(ChunkAccess chunk, BlockPos p) { return chunk.getBlockState(p.above()).is(Blocks.AIR); }

    private static int shade(ChunkAccess chunk, BlockPos p) {
        int leaves = 0;
        for (int dy = 2; dy <= 12 && p.getY() + dy <= chunk.getMaxY(); dy++) {
            var state = chunk.getBlockState(p.above(dy));
            if (state.is(BlockTags.LEAVES) && !state.getValueOrElse(BlockStateProperties.PERSISTENT, false)
                    && ++leaves == 3) break;
        }
        return leaves;
    }
}
