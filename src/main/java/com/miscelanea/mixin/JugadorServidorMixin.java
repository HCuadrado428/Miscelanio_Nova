package com.miscelanea.mixin;

import com.miscelanea.admin.Etiquetas;
import com.miscelanea.admin.Vanish;
import com.miscelanea.admin.eventos.Pinata;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * El nombre del jugador en el tabulador (con su etiqueta), el mensaje de su muerte si está en vanish, y el daño que
 * recibe mientras hay una piñata (se mira lo primero de todo: antes que el PvP, los equipos o el creativo).
 */
@Mixin(ServerPlayer.class)
public abstract class JugadorServidorMixin {

    @Inject(method = "getTabListDisplayName", at = @At("HEAD"), cancellable = true)
    private void miscelanea$nombreEnElTabulador(CallbackInfoReturnable<Component> cir) {
        Component nombre = Etiquetas.nombreTab((ServerPlayer) (Object) this);
        if (nombre != null) cir.setReturnValue(nombre);
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void miscelanea$pinata(DamageSource fuente, float cantidad, CallbackInfoReturnable<Boolean> cir) {
        if (!Pinata.EVENTO.permitirDano((ServerPlayer) (Object) this, fuente)) cir.setReturnValue(false);
    }

    @Inject(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$muerteEnVanish(DamageSource fuente, CallbackInfo ci) {
        ServerPlayer yo = (ServerPlayer) (Object) this;
        if (Vanish.esta(yo)) Vanish.callarSiguiente(yo, false);
    }

    @Inject(method = "die", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$muerteEnVanishHecha(DamageSource fuente, CallbackInfo ci) {
        Vanish.dejarDeCallar();
    }
}
