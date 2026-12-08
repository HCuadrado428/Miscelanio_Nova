package com.miscelanea.mixin;

import com.miscelanea.client.combate.CamaraCombate;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cámara de combate: en tercera persona, con un arma con estilo, se coloca como en su juego (ver CamaraCombate). */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$camaraCombate(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (!detached || reverse) return;
        double[] r = CamaraCombate.colocar(level, entity, partial);
        if (r == null) return;
        setRotation((float) r[3], (float) r[4]);
        setPosition(r[0], r[1], r[2]);
    }

    /** Ejecución de la trampa de oso: tercera persona de frente, más cerca y más baja (ver EjecucionCliente). */
    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$camaraEjecucion(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (!detached || !reverse) return;
        double[] r = com.miscelanea.client.tortura.EjecucionCliente.colocarCamara(level, entity, partial);
        // cinemáticas de muerte de los aparatos (ver MuertesCliente)
        if (r == null) r = com.miscelanea.client.tortura.muertes.MuertesCliente.colocarCamara(level, entity, partial);
        // transformación en estática (ver EstaticaCine)
        if (r == null) r = com.miscelanea.client.estatica.EstaticaCine.colocarCamara(level, entity, partial);
        if (r == null) return;
        setRotation((float) r[3], (float) r[4]);
        setPosition(r[0], r[1], r[2]);
    }

    /** Dentro de las pantallas (estática): la cámara mira desde la pantalla de salida elegida (ver PantallaCliente). */
    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$camaraPantalla(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        double[] r = com.miscelanea.client.estatica.PantallaCliente.colocarCamara(entity, partial);
        if (r == null) return;
        setRotation((float) r[3], (float) r[4]);
        setPosition(r[0], r[1], r[2]);
    }

    /** Colgado boca abajo del gancho: en primera persona, los ojos van abajo, en la cabeza (ver InterrogaCliente). */
    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$camaraColgado(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (detached) return;
        double[] r = com.miscelanea.client.tortura.aparatos.InterrogaCliente.ojoColgado(entity, partial);
        if (r != null) setPosition(r[0], r[1], r[2]);
    }

    /** Toxina del miedo: el dolly del vértigo (la cámara avanza mientras se abre el campo de visión; ver MiedoCamara). */
    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$camaraVertigo(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (detached) return;
        net.minecraft.world.phys.Vec3 v = com.miscelanea.client.tortura.efectos.MiedoCamara.dolly(level, (net.minecraft.client.Camera) (Object) this);
        if (v != null) setPosition(v.x, v.y, v.z);
    }

    /** Pista de baile: cámara de cine que mira al que baila y cambia de plano con la música (ver CamaraBaile). */
    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$camaraBaile(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (!detached) return;
        double[] r = com.miscelanea.client.baile.CamaraBaile.colocar(level, entity, partial);
        if (r == null) return;
        setRotation((float) r[3], (float) r[4]);
        setPosition(r[0], r[1], r[2]);
    }

    /**
     * El selfie de la cámara del móvil: en vez de la vista frontal de vanilla (a cuatro bloques), la cámara se pone en el
     * móvil que el jugador sostiene delante de la cara, mirándole, sin meterse en los bloques (ver EncuadreSelfie).
     */
    @Inject(method = "setup", at = @At("TAIL"))
    private void miscelanea$selfieDesdeLaMano(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (!detached || !com.miscelanea.client.movil.fotos.CamaraCliente.selfieActivo() || !(entity instanceof net.minecraft.world.entity.player.Player j)
                || entity != net.minecraft.client.Minecraft.getInstance().player) return;
        com.miscelanea.client.movil.fotos.EncuadreSelfie.Encuadre e = com.miscelanea.client.movil.fotos.EncuadreSelfie.calcular(level, j, partial,
                com.miscelanea.client.movil.fotos.CamaraCliente.distancia,
                com.miscelanea.client.movil.fotos.SelfiesCliente.brazo(j) == net.minecraft.world.entity.HumanoidArm.RIGHT);
        setRotation(e.yaw(), e.pitch());
        setPosition(e.posicion().x, e.posicion().y, e.posicion().z);
    }
}
