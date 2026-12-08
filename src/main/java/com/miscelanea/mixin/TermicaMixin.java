package com.miscelanea.mixin;

import com.miscelanea.client.pociones.TermicaCliente;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Visión térmica: los seres vivos cercanos brillan (el contorno del juego se ve a través de las paredes). */
@Mixin(Minecraft.class)
public abstract class TermicaMixin {

    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void miscelanea$termica(Entity e, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && TermicaCliente.brilla(e)) cir.setReturnValue(true);
    }
}
