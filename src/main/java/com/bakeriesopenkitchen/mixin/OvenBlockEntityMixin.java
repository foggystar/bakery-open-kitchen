package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.MachineState;
import com.bakeriesopenkitchen.OvenOpenKitchen;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The oven: a temperature to start with, its progress read back when loaded, and our part of its tick (OvenOpenKitchen). */
@Mixin(value = OvenBlockEntity.class, remap = false)
public abstract class OvenBlockEntityMixin implements MachineState {
    @Shadow public int temperature;
    @Shadow @Final public int[] cooking_times;
    @Shadow @Final public int[] max_cooking_times;

    @Unique private int openKitchen$doorTicks;
    @Unique private boolean openKitchen$flag;

    @Override public int openKitchen$doorTicks() { return openKitchen$doorTicks; }
    @Override public void openKitchen$doorTicks(int ticks) { openKitchen$doorTicks = ticks; }
    @Override public boolean openKitchen$flag() { return openKitchen$flag; }
    @Override public void openKitchen$flag(boolean flag) { openKitchen$flag = flag; }

    /** Bakeries starts an oven at 0°, where nothing bakes; a saved oven's temperature is read over this right after. */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void openKitchen$init(BlockPos pos, BlockState state, CallbackInfo ci) {
        this.temperature = OvenOpenKitchen.DEFAULT_TEMPERATURE;
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void openKitchen$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        OvenOpenKitchen.loadTimes(tag, cooking_times, max_cooking_times);
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void openKitchen$doorOpen(Level level, BlockPos pos, BlockState state, OvenBlockEntity oven, CallbackInfo ci) {
        if (OvenOpenKitchen.doorOpen(oven)) ci.cancel();
    }

    @Inject(method = "serverTick", at = @At("TAIL"))
    private static void openKitchen$tick(Level level, BlockPos pos, BlockState state, OvenBlockEntity oven, CallbackInfo ci) {
        OvenOpenKitchen.serverTick(level, pos, oven);
    }
}
