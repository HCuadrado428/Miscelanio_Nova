package com.miscelanea.mixin;

import com.miscelanea.client.pociones.TermicaCliente;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Visión térmica (solo en el cliente): el contorno de quien se ve por el calor, en colores de calor (no el de su
 * equipo). El juego solo usa este color para dibujar el contorno.
 */
@Mixin(Entity.class)
public abstract class TermicaColorMixin {

    @Inject(method = "getTeamColor", at = @At("RETURN"), cancellable = true)
    private void miscelanea$colorTermica(CallbackInfoReturnable<Integer> cir) {
        Entity e = (Entity) (Object) this;
        if (e.level().isClientSide && TermicaCliente.brilla(e)) cir.setReturnValue(TermicaCliente.color(e));
    }
}
