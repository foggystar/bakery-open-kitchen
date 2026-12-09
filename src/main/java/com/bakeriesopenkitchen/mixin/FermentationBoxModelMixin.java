package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.client.OpenKitchenClient;
import com.renyigesai.bakeries.common.client.model.FermentationBoxModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The fermentation box without the two knobs Bakeries builds into its body: a lamp and a knob that turns are drawn in
 * their places ({@link OpenKitchenClient#fermentationControls}).
 */
@Mixin(value = FermentationBoxModel.class, remap = false)
public abstract class FermentationBoxModelMixin {
    @Redirect(method = "createBodyLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/builders/CubeListBuilder;addBox(FFFFFFLnet/minecraft/client/model/geom/builders/CubeDeformation;)Lnet/minecraft/client/model/geom/builders/CubeListBuilder;"))
    private static CubeListBuilder openKitchen$noKnobs(CubeListBuilder cubes, float x, float y, float z, float w, float h, float d, CubeDeformation grow) {
        return OpenKitchenClient.ownKnob(x, y, z, w, h, d) ? cubes : cubes.addBox(x, y, z, w, h, d, grow);
    }
}
