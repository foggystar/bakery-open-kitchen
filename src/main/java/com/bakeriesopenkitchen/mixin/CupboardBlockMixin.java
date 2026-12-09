package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.WorktopOpenKitchen;
import com.renyigesai.bakeries.common.blocks.cupboard.CupboardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A broken cupboard drops what lay on its top too (WorktopOpenKitchen.drop). */
@Mixin(value = CupboardBlock.class, remap = false)
public abstract class CupboardBlockMixin {
    @Inject(method = "onRemove", at = @At("HEAD"))
    private void openKitchen$drop(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved, CallbackInfo ci) {
        if (!state.is(newState.getBlock())) WorktopOpenKitchen.drop(level, pos);
    }
}
