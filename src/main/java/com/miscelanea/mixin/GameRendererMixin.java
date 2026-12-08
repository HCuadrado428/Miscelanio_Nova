package com.miscelanea.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Con shaders (Oculus/Iris) el mundo no está en la pantalla hasta que el pack lo compone, al final de dibujar el nivel:
 * ahí, con shaders, se dibuja la ecolocalización (ver EcoCliente.trasNivel).
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void miscelanea$camaraConShaders(float pt, long nanos, boolean nivel, CallbackInfo ci) {
        com.miscelanea.client.pociones.EcoCliente.trasNivel();
    }
}
