package org.realisticworldgen.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;

/** A harvestable glow berry under a low limestone shelf beside the pit's hanging garden. */
public final class TiankengVines implements ModInitializer {
    private static final Identifier PIT = Identifier.parse("realistic_worldgen:tiankeng");
    private static final Identifier KARST = Identifier.parse("realistic_worldgen:karst");
    private static final Identifier LIMESTONE = Identifier.parse("realistic_worldgen:limestone");

    @Override public void onInitialize() {
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            if (DecorationOrigin.allows(chunk)
                    && level.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)
                place(generator, chunk, level.getSeed(), TepuiContent.HANGING_MOSS);
        });
    }

    static void place(PlanetChunkGenerator generator, ChunkAccess chunk, long seed, Block moss) {
        var cell = chunk.getPos();
        long key = ForestMushrooms.key(generator.config, seed ^ 0x71A4CE5L, cell.x(), cell.z());
        if (key < 0 || (key & 1) != 0 || !(generator.getBiomeSource() instanceof PlanetBiomeSource source)
                || source.named(PlanetBiomeSource.Named.TIANKENG).filter(h -> h.is(PIT)).isEmpty()
                || !chunk.getAllStarts().isEmpty()) return;
        for (var refs : chunk.getAllReferences().values()) if (!refs.isEmpty()) return;

        // The lowest two moss-bearing sections only. Skip unrelated palettes before reading any blocks.
        int budget = 2;
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length && budget > 0; i++) {
            var section = sections[i];
            if (section.hasOnlyAir() || !section.getBiomes().maybeHas(h -> h.is(PIT))
                    || !section.maybeHas(state -> state.is(moss))) continue;
            budget--;
            int bottom = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int n = 0; n < 4096; n++) {
                int index = ((int) (key >>> 1) + n * 101) & 4095;
                int x = index & 15, z = (index >>> 4) & 15, y = index >>> 8;
                if (!section.getBlockState(x, y, z).is(moss)) continue;
                var anchor = new BlockPos(cell.getMinBlockX() + x, bottom + y, cell.getMinBlockZ() + z);
                if (!inside(chunk, anchor)) continue;
                for (int j = 0; j < 4; j++) {
                    var p = anchor.relative(Direction.from2DDataValue(((int) (key >>> 13) + j) & 3));
                    if ((p.getX() >> 4) != cell.x() || (p.getZ() >> 4) != cell.z() || !inside(chunk, p)) continue;
                    if (chunk.getBlockState(p).is(Blocks.CAVE_VINES)) return;
                    if (!shelf(chunk, p)) continue;
                    // A mature tip stays short, leaving the path beneath it open.
                    var vine = Blocks.CAVE_VINES.defaultBlockState()
                            .setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE)
                            .setValue(BlockStateProperties.BERRIES, true);
                    chunk.setBlockState(p, vine, Block.UPDATE_SKIP_ON_PLACE);
                    return;
                }
            }
        }
    }

    private static boolean inside(ChunkAccess chunk, BlockPos p) {
        return chunk.getBiome(p.getX(), p.getY(), p.getZ()).is(PIT);
    }

    private static boolean shelf(ChunkAccess chunk, BlockPos p) {
        if (p.getY() >= chunk.getMaxY() || !chunk.getBlockState(p).isAir()) return false;
        var roof = p.above();
        var rock = chunk.getBlockState(roof);
        var holder = rock.getBlock().builtInRegistryHolder();
        if (!(rock.is(Blocks.CALCITE) || holder.is(KARST) || holder.is(LIMESTONE))
                || !inside(chunk, roof) || !rock.isFaceSturdy(chunk, roof, Direction.DOWN)) return false;
        for (int gap = 1; gap <= 5; gap++) {
            var q = p.below(gap);
            if (q.getY() < chunk.getMinY() || !inside(chunk, q)) return false;
            var floor = chunk.getBlockState(q);
            if (floor.isAir()) continue;
            return gap >= 3 && (floor.is(Blocks.GRASS_BLOCK) || floor.is(Blocks.MOSS_BLOCK)
                    || floor.is(Blocks.COARSE_DIRT) || floor.is(Blocks.PODZOL) || floor.is(Blocks.CALCITE));
        }
        return false;
    }
}
