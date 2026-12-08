package com.miscelanea.mixin;

import com.miscelanea.admin.Vanish;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lo que el juego cuenta a todos sobre alguien que está en vanish:
 * <ul>
 *   <li>quien entra en vanish no se anuncia: el «se ha unido» solo les llega a quienes pueden verlo;</li>
 *   <li>los mensajes para todos que otros mixins han marcado como suyos ({@link Vanish#callarSiguiente}: salir, morir,
 *       un logro) se quedan en quien puede verlos, y si nombran a alguien en vanish, a quien no puede verle le llega sin el
 *       nombre. Se mira al principio del propio envío: a todos, al equipo o a los demás equipos.</li>
 * </ul>
 * Todos con {@code require = 0}: si otro mod los cambia, el juego arranca y {@code ComprobarMixins} lo avisa en el registro.
 */
@Mixin(PlayerList.class)
public abstract class ListaJugadoresMixin {

    @Inject(method = "placeNewPlayer", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$entradaEnVanish(Connection conexion, ServerPlayer jugador, CallbackInfo ci) {
        if (Vanish.entraCallado(jugador)) Vanish.callarSiguiente(jugador, true);
    }

    @Inject(method = "placeNewPlayer", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void miscelanea$entradaEnVanishHecha(Connection conexion, ServerPlayer jugador, CallbackInfo ci) {
        Vanish.dejarDeCallar();
    }

    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", require = 0, at = @At("HEAD"), cancellable = true)
    private void miscelanea$tapar(Component mensaje, boolean barra, CallbackInfo ci) {
        if (Vanish.alContarATodos(mensaje)) ci.cancel();
    }

    /** Las muertes que se anuncian solo al equipo del muerto (según la regla del equipo). */
    @Inject(method = "broadcastSystemToTeam", require = 0, at = @At("HEAD"), cancellable = true)
    private void miscelanea$taparEquipo(Player de, Component mensaje, CallbackInfo ci) {
        if (Vanish.alContarAEquipo(de, mensaje, true)) ci.cancel();
    }

    /** Las muertes que se anuncian a todos menos al equipo del muerto. */
    @Inject(method = "broadcastSystemToAllExceptTeam", require = 0, at = @At("HEAD"), cancellable = true)
    private void miscelanea$taparOtrosEquipos(Player de, Component mensaje, CallbackInfo ci) {
        if (Vanish.alContarAEquipo(de, mensaje, false)) ci.cancel();
    }
}
