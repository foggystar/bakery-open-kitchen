package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.FermentationOpenKitchen;
import com.bakeriesopenkitchen.MachineState;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The fermentation box: Bakeries' own fermenting (cookTick) never runs, ours does in its place with the same rule
 * (FermentationOpenKitchen); the rest of Bakeries' tick, the day's temperature, goes on as it was.
 */
@Mixin(value = FermentationBoxBlockEntity.class, remap = false)
public abstract class FermentationBoxBlockEntityMixin implements MachineState {
    @Unique private int openKitchen$doorTicks;
    @Unique private boolean openKitchen$flag;

    @Override public int openKitchen$doorTicks() { return openKitchen$doorTicks; }
    @Override public void openKitchen$doorTicks(int ticks) { openKitchen$doorTicks = ticks; }
    @Override public boolean openKitchen$flag() { return openKitchen$flag; }
    @Override public void openKitchen$flag(boolean flag) { openKitchen$flag = flag; }

    @Inject(method = "tick", at = @At("HEAD"))
    private static void openKitchen$tick(Level level, BlockPos pos, BlockState state, FermentationBoxBlockEntity box, CallbackInfo ci) {
        FermentationOpenKitchen.serverTick(level, pos, box);
    }

    @Inject(method = "cookTick", at = @At("HEAD"), cancellable = true)
    private static void openKitchen$noCookTick(Level level, BlockPos pos, BlockState state, FermentationBoxBlockEntity box, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "clientTick", at = @At("TAIL"))
    private static void openKitchen$clientTick(Level level, BlockPos pos, BlockState state, FermentationBoxBlockEntity box, CallbackInfo ci) {
        FermentationOpenKitchen.clientTick(level, box);
    }
}
