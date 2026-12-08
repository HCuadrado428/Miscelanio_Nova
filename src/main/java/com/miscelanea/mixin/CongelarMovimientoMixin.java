package com.miscelanea.mixin;

import com.miscelanea.admin.moderar.Moderacion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A un jugador congelado ({@link Moderacion#congelado}) no le mueve nada del servidor: ni la pista de baile, ni las
 * trampas del laberinto, ni una perla que ya volaba, ni nada de otro mod que use {@code teleportTo}. Solo le mueven la
 * propia moderación ({@link Moderacion#moverComoAdmin}: ir, traer, dejarle en el suelo al congelarle) y un {@code /tp}
 * de un admin (que usa la otra forma de {@code teleportTo}, con movimientos relativos, y no pasa por aquí).
 */
@Mixin(ServerPlayer.class)
public abstract class CongelarMovimientoMixin {

    private boolean miscelanea$quieto() {
        ServerPlayer j = (ServerPlayer) (Object) this;
        return j.server != null && j.server.isSameThread() && !Moderacion.moviendoPorAdmin() && Moderacion.congelado(j);
    }

    @Inject(method = "teleportTo(DDD)V", at = @At("HEAD"), cancellable = true)
    private void miscelanea$quietoTeletransporte(double x, double y, double z, CallbackInfo ci) {
        if (miscelanea$quieto()) ci.cancel();
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", at = @At("HEAD"), cancellable = true)
    private void miscelanea$quietoAMundo(ServerLevel l, double x, double y, double z, float giro, float inclinacion, CallbackInfo ci) {
        if (miscelanea$quieto()) ci.cancel();
    }

    @Inject(method = "teleportRelative(DDD)V", at = @At("HEAD"), cancellable = true)
    private void miscelanea$quietoDesplazado(double x, double y, double z, CallbackInfo ci) {
        if (miscelanea$quieto()) ci.cancel();
    }
}
