package com.miscelanea.mixin;

import com.miscelanea.Miscelanea;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;

/**
 * Pociones de pantalla: si una cadena de shaders del mod falla a medio cargar (un programa que no compila, por ejemplo),
 * el juego tira el error sin cerrar las imágenes y los programas que ya había creado, y nadie tiene la cadena para
 * cerrarla. Aquí se cierra antes de dejar pasar el error. Las de los demás no se tocan. Con {@code @Redirect} porque
 * Miscelánea no lleva MixinExtras (la llamada se hace tal cual).
 */
@Mixin(PostChain.class)
public abstract class PostChainCargaMixin {

    @Shadow
    private void load(TextureManager texturas, ResourceLocation ruta) throws IOException {
    }

    @Shadow
    public abstract void close();

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;load(Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/resources/ResourceLocation;)V"))
    private void miscelanea$cerrarSiFalla(PostChain cadena, TextureManager texturas, ResourceLocation ruta) throws IOException {
        try {
            load(texturas, ruta);
        } catch (IOException | RuntimeException t) {
            if (Miscelanea.MOD_ID.equals(ruta.getNamespace())) {
                try {
                    close();
                } catch (RuntimeException otra) {
                    t.addSuppressed(otra);
                }
            }
            throw t;
        }
    }
}
