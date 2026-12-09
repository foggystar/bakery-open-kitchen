package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.BlenderOpenKitchen;
import com.bakeriesopenkitchen.MachineState;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * The blender: its mixing is done by BlenderOpenKitchen in place of Bakeries' own (not while the arm is up; containers the
 * ingredients leave behind are used and kept), and the empty containers kept on its left are saved, sent to the clients
 * and dropped with it.
 */
@Mixin(value = BlenderBlockEntity.class, remap = false)
public abstract class BlenderBlockEntityMixin implements MachineState, BlenderOpenKitchen.Spare {
    @Unique private int openKitchen$doorTicks;
    @Unique private boolean openKitchen$flag;
    @Unique private final List<ItemStack> openKitchen$spare = new ArrayList<>();

    @Override public int openKitchen$doorTicks() { return openKitchen$doorTicks; }
    @Override public void openKitchen$doorTicks(int ticks) { openKitchen$doorTicks = ticks; }
    @Override public boolean openKitchen$flag() { return openKitchen$flag; }
    @Override public void openKitchen$flag(boolean flag) { openKitchen$flag = flag; }
    @Override public List<ItemStack> openKitchen$spare() { return openKitchen$spare; }

    @Inject(method = "craftTick", at = @At("HEAD"), cancellable = true)
    private static void openKitchen$craftTick(Level level, BlockPos pos, BlockState state, BlenderBlockEntity blender, CallbackInfo ci) {
        BlenderOpenKitchen.craftTick(level, pos, blender);
        ci.cancel();
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void openKitchen$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        BlenderOpenKitchen.saveSpare((BlenderBlockEntity) (Object) this, tag, registries);
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void openKitchen$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        BlenderOpenKitchen.loadSpare((BlenderBlockEntity) (Object) this, tag, registries);
    }

    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void openKitchen$updateTag(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> cir) {
        BlenderOpenKitchen.saveSpare((BlenderBlockEntity) (Object) this, cir.getReturnValue(), registries);
    }

    @Inject(method = "drops", at = @At("HEAD"))
    private void openKitchen$spill(BlenderBlockEntity blender, CallbackInfo ci) {
        BlenderOpenKitchen.spill(blender);
    }

    @Inject(method = "drops", at = @At("TAIL"))
    private void openKitchen$drops(BlenderBlockEntity blender, CallbackInfo ci) {
        BlenderOpenKitchen.dropSpare(blender);
    }
}
