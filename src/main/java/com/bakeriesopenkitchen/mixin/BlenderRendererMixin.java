package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.client.BlenderBowl;
import com.bakeriesopenkitchen.client.OpenKitchenClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.renyigesai.bakeries.common.blocks.blander.BlenderBlockEntity;
import com.renyigesai.bakeries.common.client.render.block.BlenderRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The blender on the client: Bakeries draws only the machine, with our texture (its bowl is wider, {@link BlenderBowl});
 * what is in the bowl and the containers beside it are ours.
 */
@Mixin(value = BlenderRenderer.class, remap = false)
public abstract class BlenderRendererMixin {
    // Spelled out in full: the class also has the bridge method startRender(BlockEntity, …), which this must not match.
    @Inject(method = "startRender(Lcom/renyigesai/bakeries/common/blocks/blander/BlenderBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V", at = @At("TAIL"))
    private void openKitchen$bowl(BlenderBlockEntity blender, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo ci) {
        OpenKitchenClient.blenderBowl(blender, partialTick, pose, buffers, light, overlay);
    }

    @ModifyArg(method = "startRender(Lcom/renyigesai/bakeries/common/blocks/blander/BlenderBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;entityCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
    private ResourceLocation openKitchen$texture(ResourceLocation texture) {
        return BlenderBowl.TEXTURE;
    }
}
