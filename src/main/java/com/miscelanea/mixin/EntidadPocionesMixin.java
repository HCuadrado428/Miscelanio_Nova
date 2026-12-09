package com.miscelanea.mixin;

import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Tamanos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Las pociones en {@link Entity}: cuando cambia el estado sincronizado de una criatura se rehace su tamaño (caja, o la
 * escala de Pehkui) y su paso y alcance, en los dos lados; y el enganche de los jinetes, a escala (modo propio).
 */
@Mixin(Entity.class)
public abstract class EntidadPocionesMixin implements Tamanos.ConDimensiones {

    @Shadow
    private EntityDimensions dimensions;

    @Override
    public EntityDimensions miscelanea$dimensiones() {
        return dimensions;
    }

    @Override
    public void miscelanea$fijarDimensiones(EntityDimensions d) {
        dimensions = d;
    }

    @Inject(method = "onSyncedDataUpdated(Lnet/minecraft/network/syncher/EntityDataAccessor;)V", at = @At("HEAD"))
    private void miscelanea$cambiaEstado(EntityDataAccessor<?> dato, CallbackInfo ci) {
        if ((Object) this instanceof LivingEntity v && EstadoPociones.ESTADO != null && EstadoPociones.ESTADO.equals(dato))
            Tamanos.estadoCambiado(v);
    }

    /**
     * Monturas (modo propio): el enganche del jinete en la montura y el suyo propio, a escala. Unos lo sacan de la caja
     * (que ya está a escala) y otros son números fijos: para que todos queden igual se calculan con la caja sin escalar y
     * se escala el resultado. Con Pehkui lo hace Pehkui.
     */
    @ModifyArg(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity$MoveFunction;accept(Lnet/minecraft/world/entity/Entity;DDD)V"),
            index = 2)
    private double miscelanea$enganche(Entity jinete, double x, double y, double z) {
        Entity montura = (Entity) (Object) this;
        boolean escalaMontura = montura instanceof LivingEntity m && Tamanos.escalaPropia(m) != 1.0F;
        boolean escalaJinete = jinete instanceof LivingEntity j && Tamanos.escalaPropia(j) != 1.0F;
        if (!escalaMontura && !escalaJinete) return y;
        return montura.getY() + Tamanos.aEscala(montura, montura::getPassengersRidingOffset) + Tamanos.aEscala(jinete, jinete::getMyRidingOffset);
    }
}
