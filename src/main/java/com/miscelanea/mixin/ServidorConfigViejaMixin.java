package com.miscelanea.mixin;

import com.miscelanea.movil.ConfigViejaMovil;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Para la configuración de antes del móvil ({@link ConfigViejaMovil}): al empezar el hilo del servidor, antes de que
 * Forge lea {@code serverconfig/miscelanea-server.toml} y quite las claves que ya no existen, se copian las viejas.
 * Vale para el servidor dedicado, el de un jugador y el de las pruebas (los tres pasan por aquí).
 */
@Mixin(MinecraftServer.class)
public abstract class ServidorConfigViejaMixin {
    @Inject(method = "runServer", at = @At("HEAD"))
    private void miscelanea$antesDeLaConfig(CallbackInfo ci) {
        ConfigViejaMovil.antesDeCargar((MinecraftServer) (Object) this);
    }
}
