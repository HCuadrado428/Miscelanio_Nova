package com.miscelanea.mixin;

import com.miscelanea.client.pociones.TamanoCliente;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Gigante y enano (modo propio): en tercera persona la cámara se aleja o se acerca a su escala (un gigante se ve entero). */
@Mixin(Camera.class)
public abstract class CamaraTamanoMixin {

    @Shadow
    private Entity entity;

    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private double miscelanea$distancia(double distancia) {
        return distancia * TamanoCliente.escala(entity);
    }
}
