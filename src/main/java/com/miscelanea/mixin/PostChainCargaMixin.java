package com.miscelanea.mixin;

import com.miscelanea.Miscelanea;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pociones de pantalla: si una cadena de shaders del mod falla a medio cargar (un programa que no compila, por ejemplo),
 * el juego tira el error sin cerrar las imágenes y los programas que ya había creado, y nadie tiene la cadena para
 * cerrarla. {@code PostChain.load} ya tiene su {@code catch}, que envuelve el error en un {@code ChainedJsonException}: justo
 * ahí (al empezar a envolverlo) se cierra la cadena, y el error sigue su camino como siempre. Las de los demás no se tocan.
 * Con {@code @Inject} (sin cambiar ninguna llamada) y {@code require = 0}: si otra versión cambia el método, solo se pierde
 * el cierre.
 */
@Mixin(PostChain.class)
public abstract class PostChainCargaMixin {

    @Shadow
    public abstract void close();

    @Inject(method = "load", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/ChainedJsonException;forException(Ljava/lang/Exception;)Lnet/minecraft/server/ChainedJsonException;"))
    private void miscelanea$cerrarSiFalla(TextureManager texturas, ResourceLocation ruta, CallbackInfo ci) {
        if (!Miscelanea.MOD_ID.equals(ruta.getNamespace())) return;
        try {
            close();
        } catch (RuntimeException otra) {
            Miscelanea.LOGGER.warn("[miscelanea] No se ha podido cerrar la cadena de shaders {} que ha fallado", ruta, otra);
        }
    }
}
