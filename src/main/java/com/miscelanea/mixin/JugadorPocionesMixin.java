package com.miscelanea.mixin;

import com.miscelanea.pociones.Tamanos;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gigante y enano (modo propio): la caja del jugador a escala (el jugador no usa la de {@code LivingEntity}). */
@Mixin(Player.class)
public abstract class JugadorPocionesMixin {

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void miscelanea$tamano(Pose postura, CallbackInfoReturnable<EntityDimensions> cir) {
        Tamanos.tocarCaja();
        float s = Tamanos.escalaPropia((Player) (Object) this);
        if (s != 1.0F) cir.setReturnValue(cir.getReturnValue().scale(s));
    }
}
