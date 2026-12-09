package com.bakeriesopenkitchen.mixin;

import com.renyigesai.bakeries.common.blocks.toaster.ToasterBlock;
import com.renyigesai.bakeries.common.blocks.toaster.ToasterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bakeries' toaster (2026-12-04, author): with both its places full, a right click with something it toasts still took
 * one from the hand, and its addItem found no place for it, so the thing was gone. Now a full toaster answers as Bakeries
 * answers what it does not take (FAIL), and nothing leaves the hand. An empty hand (start it, take out) goes on as before.
 */
@Mixin(value = ToasterBlock.class, remap = false)
public abstract class ToasterBlockMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void openKitchen$full(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
                              CallbackInfoReturnable<ItemInteractionResult> cir) {
        if (player.getItemInHand(hand).isEmpty() || !(level.getBlockEntity(pos) instanceof ToasterBlockEntity toaster)) return;
        ItemStackHandler items = toaster.getItems();
        for (int i = 0; i < items.getSlots(); i++) if (items.getStackInSlot(i).isEmpty()) return;
        cir.setReturnValue(ItemInteractionResult.FAIL);
    }
}
