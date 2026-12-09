package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.client.OpenKitchenClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.renyigesai.bakeries.common.blocks.fermentation_box.FermentationBoxBlockEntity;
import com.renyigesai.bakeries.common.client.render.block.FermentationBoxRender;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The fermentation box on the client: what lies on its shelves is drawn by us (rising, just right, over). */
@Mixin(value = FermentationBoxRender.class, remap = false)
public abstract class FermentationBoxRenderMixin {
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void openKitchen$items(FermentationBoxBlockEntity box, float partialTick, PoseStack pose, MultiBufferSource buffers, int overlay, CallbackInfo ci) {
        OpenKitchenClient.fermentationShelves(box, partialTick, pose, buffers, overlay);
        ci.cancel();
    }
}
