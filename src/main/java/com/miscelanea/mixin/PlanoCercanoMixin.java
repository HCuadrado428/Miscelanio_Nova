package com.miscelanea.mixin;

import com.miscelanea.client.pociones.TamanoCliente;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Enano (modo propio): el plano cercano de la cámara (0,05 bloques) se encoge con él. Si no, con la caja tan estrecha y
 * el campo de visión alto, las esquinas de ese plano se meten en la pared que tiene pegada y se ve a través.
 */
@Mixin(GameRenderer.class)
public abstract class PlanoCercanoMixin {

    @ModifyArg(method = "getProjectionMatrix", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;setPerspective(FFFF)Lorg/joml/Matrix4f;"), index = 2)
    private float miscelanea$planoCercano(float cerca) {
        return TamanoCliente.planoCercano(cerca);
    }
}
