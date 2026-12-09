package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.DoughTableOpenKitchen;
import com.renyigesai.bakeries.common.blocks.dough_crafting_table.DoughCraftingTableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The dough crafting table gets a board (DoughTableOpenKitchen.Board): the dough lying on it, pieces cut for a pipe, and the
 * shape picked. Saved with the table and sent to the clients with it (the table sent nothing of its own: its cupboard is
 * only ever seen through a screen), so the client can draw the board.
 */
@Mixin(value = DoughCraftingTableBlockEntity.class, remap = false)
public abstract class DoughCraftingTableBlockEntityMixin extends BlockEntity implements DoughTableOpenKitchen.Board {
    @Unique private ItemStack openKitchen$dough = ItemStack.EMPTY;
    @Unique private ItemStack openKitchen$pieces = ItemStack.EMPTY;
    @Unique private String openKitchen$choice = "";

    private DoughCraftingTableBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public ItemStack openKitchen$dough() { return openKitchen$dough; }
    @Override public void openKitchen$dough(ItemStack dough) { openKitchen$dough = dough.isEmpty() ? ItemStack.EMPTY : dough; }
    @Override public ItemStack openKitchen$pieces() { return openKitchen$pieces; }
    @Override public void openKitchen$pieces(ItemStack pieces) { openKitchen$pieces = pieces.isEmpty() ? ItemStack.EMPTY : pieces; }
    @Override public String openKitchen$choice() { return openKitchen$choice; }
    @Override public void openKitchen$choice(String choice) { openKitchen$choice = choice == null ? "" : choice; }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void openKitchen$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        DoughTableOpenKitchen.save(this, tag, registries);
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void openKitchen$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        DoughTableOpenKitchen.load(this, tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        DoughTableOpenKitchen.save(this, tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
