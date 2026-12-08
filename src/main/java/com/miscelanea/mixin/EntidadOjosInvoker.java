package com.miscelanea.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Gigante y enano (modo propio): la altura de los ojos que daría una caja sin escalar ({@code pociones.PocionesEventos}). */
@Mixin(Entity.class)
public interface EntidadOjosInvoker {

    @Invoker("getEyeHeight")
    float miscelanea$ojos(Pose postura, EntityDimensions tamano);
}
