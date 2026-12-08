package com.miscelanea.mixin;

import com.miscelanea.admin.eventos.carrera.Competicion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * La fruta coral (y lo que use lo mismo) teletransporta a un sitio al azar: para la búsqueda y la carrera, cuenta, pero
 * solo si de verdad se ha movido. Por dentro, el juego lo mueve para probar el sitio y lo devuelve si no cabe: esos
 * pasos no cuentan ({@link Competicion#empezarAlAzar}); cuenta el resultado, al acabar y si ha devuelto que sí.
 */
@Mixin(LivingEntity.class)
public abstract class TeletransporteAzarMixin {

    @Inject(method = "randomTeleport(DDDZ)Z", at = @At("HEAD"))
    private void miscelanea$empiezaAlAzar(double x, double y, double z, boolean particulas, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer j) Competicion.empezarAlAzar(j);
    }

    @Inject(method = "randomTeleport(DDDZ)Z", at = @At("RETURN"))
    private void miscelanea$alAzar(double x, double y, double z, boolean particulas, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer j) Competicion.terminarAlAzar(j, cir.getReturnValueZ());
    }
}
