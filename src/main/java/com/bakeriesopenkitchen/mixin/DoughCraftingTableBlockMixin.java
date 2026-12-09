package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.DoughTableOpenKitchen;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A broken dough crafting table drops what lay on its board too (DoughTableOpenKitchen.drop). */
@Mixin(value = DoughCraftingTableBlock.class, remap = false)
public abstract class DoughCraftingTableBlockMixin {
    @Inject(method = "onRemove", at = @At("HEAD"))
    private void openKitchen$drop(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved, CallbackInfo ci) {
        if (!state.is(newState.getBlock())) DoughTableOpenKitchen.drop(level, pos);
    }
}
