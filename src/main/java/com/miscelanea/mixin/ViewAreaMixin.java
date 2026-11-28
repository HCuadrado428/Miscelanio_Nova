package com.miscelanea.mixin;

import com.miscelanea.client.camaras.MundoCamaras;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cámaras de vigilancia: cuando cambia algo en el mundo, también hay que volver a preparar las secciones de las cámaras. */
@Mixin(ViewArea.class)
public class ViewAreaMixin {
    @Inject(method = "setDirty", at = @At("HEAD"))
    private void miscelanea$seccionDeCamaraSucia(int x, int y, int z, boolean porElJugador, CallbackInfo ci) {
        if (MundoCamaras.haySecciones()) MundoCamaras.sucia(x, y, z, porElJugador);
    }
}
