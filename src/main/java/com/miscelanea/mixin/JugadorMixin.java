package com.miscelanea.mixin;

import com.miscelanea.admin.Etiquetas;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El nombre para mostrar de un jugador lleva delante la etiqueta de su rango (chat y nombre encima de la cabeza). */
@Mixin(Player.class)
public abstract class JugadorMixin {

    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void miscelanea$etiqueta(CallbackInfoReturnable<Component> cir) {
        Component nuevo = Etiquetas.decorar((Player) (Object) this, cir.getReturnValue());
        if (nuevo != null) cir.setReturnValue(nuevo);
    }
}
