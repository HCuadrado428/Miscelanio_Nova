package com.miscelanea.mixin;

import com.miscelanea.admin.eventos.carrera.Competicion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Una perla de Ender que cae lleva a quien la tiró: para la búsqueda y la carrera, es un teletransporte (aunque la
 * perla sea corta). Se avisa al caer, antes de mover a nadie, y solo si el juego de verdad lo va a llevar: el dueño
 * está en la misma dimensión que la perla (si no, el juego no lo mueve).
 */
@Mixin(ThrownEnderpearl.class)
public abstract class PerlaMixin {

    @Inject(method = "onHit", at = @At("HEAD"))
    private void miscelanea$cae(HitResult golpe, CallbackInfo ci) {
        ThrownEnderpearl perla = (ThrownEnderpearl) (Object) this;
        if (!perla.level().isClientSide && !perla.isRemoved() && perla.getOwner() instanceof ServerPlayer j && j.level() == perla.level())
            Competicion.teletransportado(j, "teletransporte");
    }
}
