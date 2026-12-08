package com.miscelanea.mixin;

import com.miscelanea.admin.Vanish;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lo que el juego cuenta a todos sobre alguien que está en vanish:
 * <ul>
 *   <li>quien entra en vanish no se anuncia: el «se ha unido» solo les llega a quienes pueden verlo;</li>
 *   <li>los mensajes para todos que otros mixins han marcado como suyos ({@link Vanish#callarSiguiente}: salir, morir,
 *       un logro) se quedan en quien puede verlos. Se mira al principio del propio envío a todos.</li>
 * </ul>
 */
@Mixin(PlayerList.class)
public abstract class ListaJugadoresMixin {

    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$entradaEnVanish(Connection conexion, ServerPlayer jugador, CallbackInfo ci) {
        if (Vanish.entraCallado(jugador)) Vanish.callarSiguiente(jugador, true);
    }

    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$entradaEnVanishHecha(Connection conexion, ServerPlayer jugador, CallbackInfo ci) {
        Vanish.dejarDeCallar();
    }

    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
    private void miscelanea$tapar(Component mensaje, boolean barra, CallbackInfo ci) {
        if (Vanish.alContarATodos(mensaje)) ci.cancel();
    }
}
