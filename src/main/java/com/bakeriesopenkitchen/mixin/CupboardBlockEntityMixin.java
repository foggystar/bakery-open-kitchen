package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.WorktopOpenKitchen;
import com.renyigesai.bakeries.common.blocks.cupboard.CupboardBlockEntity;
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

import java.util.ArrayList;
import java.util.List;

/**
 * The cupboard gets a worktop (WorktopOpenKitchen.Top): what lies on its top, saved with it and sent to the clients (the
 * cupboard sent nothing of its own: its 27 slots are only ever seen through a screen; they are still not sent).
 */
@Mixin(value = CupboardBlockEntity.class, remap = false)
public abstract class CupboardBlockEntityMixin extends BlockEntity implements WorktopOpenKitchen.Top {
    @Unique private final List<ItemStack> openKitchen$top = new ArrayList<>();

    private CupboardBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public List<ItemStack> openKitchen$top() { return openKitchen$top; }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void openKitchen$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        WorktopOpenKitchen.save(this, tag, registries);
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void openKitchen$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        WorktopOpenKitchen.load(this, tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        WorktopOpenKitchen.save(this, tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
