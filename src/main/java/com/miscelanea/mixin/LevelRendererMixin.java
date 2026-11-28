package com.miscelanea.mixin;

import com.miscelanea.client.baile.videoclip.VideoclipCliente;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Videoclip de la gramola: mientras se baila, el mundo de verdad no se dibuja (chunks, lluvia y nieve, nubes y borde
 * del mundo); en su lugar se ve el decorado de la canción (ver VideoclipCliente). require = 0: si otro mod cambia
 * estos métodos, el decorado sale encima del mundo y ya está. Y con ecolocalización, el cielo no se ve.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderChunkLayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$videoclipChunks(CallbackInfo ci) {
        if (VideoclipCliente.activo()) ci.cancel();
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$videoclipLluvia(CallbackInfo ci) {
        if (VideoclipCliente.activo()) ci.cancel();
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$videoclipNubes(CallbackInfo ci) {
        if (VideoclipCliente.activo()) ci.cancel();
    }

    /** Ecolocalización: como con ceguera, no se dibuja el cielo (el sol, la luna y las estrellas no llevan niebla). */
    @Inject(method = "doesMobEffectBlockSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$ecoCielo(net.minecraft.client.Camera c, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (com.miscelanea.client.pociones.EcoCliente.tapaCielo()) cir.setReturnValue(true);
    }

    /*
     * Cámaras de vigilancia (como los marcos de SecurityCraft): al dibujar desde una cámara, la lista de secciones que se ven
     * la pone CamarasCliente, así que el juego no tiene que calcular la suya (la calcularía alrededor del jugador). Con
     * Embeddium sí se le deja: lo hace él y sabe hacerlo desde cualquier sitio.
     */
    @Inject(method = "setupRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$camaraSinCalcular(CallbackInfo ci) {
        if (com.miscelanea.client.camaras.CamarasCliente.dibujando && !com.miscelanea.client.camaras.CamarasCliente.EMBEDDIUM) ci.cancel();
    }

    /** Y las entidades de la zona de la cámara solo se dibujan si su sección está preparada: las de las cámaras van aparte. */
    @Inject(method = "isChunkCompiled", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$seccionDeCamara(net.minecraft.core.BlockPos p, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (com.miscelanea.client.camaras.CamarasCliente.dibujando && !com.miscelanea.client.camaras.CamarasCliente.EMBEDDIUM
                && com.miscelanea.client.camaras.MundoCamaras.compilada(p)) cir.setReturnValue(true);
    }

    @Inject(method = "renderWorldBorder", at = @At("HEAD"), cancellable = true, require = 0)
    private void miscelanea$videoclipBorde(CallbackInfo ci) {
        if (VideoclipCliente.activo()) ci.cancel();
    }
}
