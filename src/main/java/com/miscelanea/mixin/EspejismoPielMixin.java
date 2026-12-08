package com.miscelanea.mixin;

import com.miscelanea.client.pociones.EspejismoCliente;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Espejismo: quien imita a otro se dibuja con la piel, el modelo (fino o ancho) y la capa del imitado. El modelo decide
 * también qué dibujante usa el juego, así que con esto basta para que salga entero como el otro.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class EspejismoPielMixin {

    @Inject(method = "getSkinTextureLocation", at = @At("RETURN"), cancellable = true)
    private void miscelanea$piel(CallbackInfoReturnable<ResourceLocation> cir) {
        PlayerInfo otro = EspejismoCliente.imitado((AbstractClientPlayer) (Object) this);
        if (otro != null) cir.setReturnValue(otro.getSkinLocation());
    }

    @Inject(method = "getModelName", at = @At("RETURN"), cancellable = true)
    private void miscelanea$modelo(CallbackInfoReturnable<String> cir) {
        PlayerInfo otro = EspejismoCliente.imitado((AbstractClientPlayer) (Object) this);
        if (otro != null) cir.setReturnValue(otro.getModelName());
    }

    @Inject(method = "getCloakTextureLocation", at = @At("RETURN"), cancellable = true)
    private void miscelanea$capa(CallbackInfoReturnable<ResourceLocation> cir) {
        PlayerInfo otro = EspejismoCliente.imitado((AbstractClientPlayer) (Object) this);
        if (otro != null) cir.setReturnValue(otro.getCapeLocation());
    }
}
