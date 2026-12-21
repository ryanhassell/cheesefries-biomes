package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** RL-37. Snip one sheet in a corner. The final face is harvested by normal mining. */
public record RockMossTrim(BlockState remaining, BlockState removed) {
    private static final TagKey<Block> TRIMMABLE = TagKey.create(Registries.BLOCK,
            Identifier.parse("cheesefries_biomes:trim_rock_moss"));

    public static RockMossTrim plan(BlockState state, ItemStack stack, BlockHitResult hit) {
        if (!stack.is(Items.SHEARS) || !state.is(TRIMMABLE)) return null;
        return split(state, hit);
    }

    static RockMossTrim split(BlockState state, BlockHitResult hit) {
        if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || hit.isWorldBorderHit()) return null;
        var face = hit.getDirection().getOpposite();
        if (!MultifaceBlock.hasFace(state, face)) return null;
        // The exposed surface of a one-pixel sheet lies seven pixels from the cell centre.
        // A hit on the thin rim of another sheet can have the same normal.
        var offset = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        if (Math.abs(offset.dot(face.getUnitVec3()) - 7.0 / 16.0) > 1.0e-5) return null;
        var property = MultifaceBlock.getFaceProperty(face);
        var rest = state.setValue(property, false);
        if (MultifaceBlock.availableFaces(rest).isEmpty()) return null;
        return new RockMossTrim(rest, state.getBlock().defaultBlockState().setValue(property, true));
    }

    public boolean apply(LevelAccessor level, BlockPos pos, BlockState original) {
        return level.getBlockState(pos) == original && level.setBlockAndUpdate(pos, remaining);
    }
}
