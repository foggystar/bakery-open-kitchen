package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.client.BlenderBowl;
import com.renyigesai.bakeries.common.client.model.BlenderModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The blender's bowl, wider ({@link BlenderBowl}): its boxes swapped as Bakeries builds the model, the texture made taller. */
@Mixin(value = BlenderModel.class, remap = false)
public abstract class BlenderModelMixin {
    @Redirect(method = "createBodyLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/builders/CubeListBuilder;addBox(FFFFFFLnet/minecraft/client/model/geom/builders/CubeDeformation;)Lnet/minecraft/client/model/geom/builders/CubeListBuilder;"))
    private static CubeListBuilder openKitchen$widerBowl(CubeListBuilder cubes, float x, float y, float z, float w, float h, float d, CubeDeformation grow) {
        return BlenderBowl.box(cubes, x, y, z, w, h, d, grow);
    }

    @ModifyArg(method = "createBodyLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/builders/LayerDefinition;create(Lnet/minecraft/client/model/geom/builders/MeshDefinition;II)Lnet/minecraft/client/model/geom/builders/LayerDefinition;"), index = 2)
    private static int openKitchen$tallerTexture(int height) {
        return BlenderBowl.TEXTURE_HEIGHT;
    }
}
