package com.bakeriesopenkitchen.mixin;

import com.bakeriesopenkitchen.OpenKitchenMod;
import com.renyigesai.bakeries.common.event.BakeriesEvents;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * What pipes see of the machines is ours to say (OpenKitchenMod.capabilities). A block entity's first provider wins and
 * Bakeries registers before any addon of it can, so its registration is replaced where it stands.
 */
@Mixin(value = BakeriesEvents.class, remap = false)
public abstract class BakeriesEventsMixin {
    @Inject(method = "registerCapabilities", at = @At("HEAD"), cancellable = true)
    private static void openKitchen$capabilities(RegisterCapabilitiesEvent event, CallbackInfo ci) {
        OpenKitchenMod.capabilities(event);
        ci.cancel();
    }
}
