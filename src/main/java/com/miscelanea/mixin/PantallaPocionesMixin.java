package com.miscelanea.mixin;

import com.miscelanea.client.pociones.PantallaCliente;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pociones de pantalla: los shaders se aplican cuando ya están dibujados el mundo, la mano y los contornos, antes del HUD. */
@Mixin(GameRenderer.class)
public abstract class PantallaPocionesMixin {

    @Inject(method = "render(FJZ)V", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V"))
    private void miscelanea$pantalla(float parcial, long nanos, boolean mundo, CallbackInfo ci) {
        PantallaCliente.trasMundo(parcial);
    }
}
