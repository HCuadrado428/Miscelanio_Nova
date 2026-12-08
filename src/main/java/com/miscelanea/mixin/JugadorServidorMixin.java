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
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * El nombre del jugador en el tabulador (con su etiqueta), el mensaje de su muerte (si está en vanish o nombra a alguien
 * que lo está), y el daño que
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

    // ---- la muerte: quien está en vanish no se anuncia, y quien ha muerto a manos de un admin en vanish no lo nombra.
    // Se marca justo antes de cada forma que tiene el juego de anunciarla (a todos, a su equipo o a los demás equipos)
    // y se deja de marcar justo después. require = 0: si otro mod cambia esto, no se cae el juego (sale un aviso en el
    // registro, ComprobarMixins).

    @ModifyArg(method = "die", require = 0, index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private Component miscelanea$muerteATodos(Component mensaje) {
        return Vanish.alMorir((ServerPlayer) (Object) this, mensaje);
    }

    @ModifyArg(method = "die", require = 0, index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemToTeam(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;)V"))
    private Component miscelanea$muerteASuEquipo(Component mensaje) {
        return Vanish.alMorir((ServerPlayer) (Object) this, mensaje);
    }

    @ModifyArg(method = "die", require = 0, index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemToAllExceptTeam(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;)V"))
    private Component miscelanea$muerteAOtrosEquipos(Component mensaje) {
        return Vanish.alMorir((ServerPlayer) (Object) this, mensaje);
    }

    @Inject(method = "die", require = 0, at = {
            @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"),
            @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemToTeam(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;)V"),
            @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemToAllExceptTeam(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;)V")})
    private void miscelanea$muerteAnunciada(DamageSource fuente, CallbackInfo ci) {
        Vanish.dejarDeCallar();
    }

    /** Lo que ve el propio muerto en su pantalla de muerte: sin el nombre de un admin en vanish al que no puede ver. */
    @ModifyArg(method = "die", require = 0, index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundPlayerCombatKillPacket;<init>(ILnet/minecraft/network/chat/Component;)V"))
    private Component miscelanea$pantallaDeMuerte(Component mensaje) {
        return Vanish.paraElMuerto((ServerPlayer) (Object) this, mensaje);
    }
}
