package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.client.OpenKitchenClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.renyigesai.bakeries.common.blocks.oven.OvenBlockEntity;
import com.renyigesai.bakeries.common.client.model.OvenModel;
import com.renyigesai.bakeries.common.client.render.block.OvenRender;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The oven on the client: what lies on its shelves is drawn by us (how far it is baked), and its upper knob turns. */
@Mixin(value = OvenRender.class, remap = false)
public abstract class OvenRenderMixin {
    @Shadow @Final private OvenModel<?> model;

    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void openKitchen$items(OvenBlockEntity oven, float partialTick, PoseStack pose, MultiBufferSource buffers, int overlay, CallbackInfo ci) {
        OpenKitchenClient.ovenShelves(oven, partialTick, pose, buffers, overlay);
        ci.cancel();
    }

    @Inject(method = "renderBlock", at = @At("HEAD"))
    private void openKitchen$knob(OvenBlockEntity oven, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo ci) {
        this.model.getButton1().zRot = OpenKitchenClient.knobAngle(oven.getTemperature());
    }
}
