package com.miscelanea.mixin;

import com.miscelanea.client.pociones.VistaPociones;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Justo antes de dibujar el modelo (después de TODAS las animaciones, también las propias de cada mob): pose de brazos
 * atados de los mobs humanoides con grilletes y su forcejeo en la ejecución de la trampa de oso. require = 0: si otra versión cambia el método, solo se pierde la pose.
 * <p>
 * Fantasma: cuando se le ve, con el tinte azulado pálido de Miscelánea.
 * <p>
 * Fantasma y camaleón (ver {@link VistaPociones}): si a una criatura se la ve menos de lo normal, se dibuja translúcida
 * (tipo de dibujo translúcido, con la opacidad que toque) y, por debajo de {@link VistaPociones#CON_CAPAS}, sin capas
 * (armadura, objetos, flechas clavadas...). Si no se la ve nada, ni se dibuja (lo corta VistaPociones). También con
 * require = 0: si falla, se ve opaco y con todo puesto.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Shadow
    protected abstract RenderType getRenderType(LivingEntity entity, boolean bodyVisible, boolean translucent, boolean glowing);

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"),
            require = 0)
    private void miscelanea$grilletes(LivingEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz, CallbackInfo ci) {
        com.miscelanea.client.tortura.PoseGrilletes.posar(((LivingEntityRenderer<?, ?>) (Object) this).getModel(), e);
        com.miscelanea.client.tortura.EjecucionCliente.posar(((LivingEntityRenderer<?, ?>) (Object) this).getModel(), e, pt);
        com.miscelanea.client.tortura.muertes.MuertesCliente.posar(((LivingEntityRenderer<?, ?>) (Object) this).getModel(), e, pt);
        com.miscelanea.client.tortura.castigo.PoseCastigo.posar(((LivingEntityRenderer<?, ?>) (Object) this).getModel(), e, pt);
    }

    /** Al empezar a dibujar cada entidad: se guarda cuál es, para los @ModifyArg de la opacidad. */
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), require = 0)
    private void miscelanea$empieza(LivingEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz, CallbackInfo ci) {
        miscelanea$actual = e;
        miscelanea$pt = pt;
    }

    /** Fantasma y camaleón: tipo de dibujo translúcido (si el normal era nulo, sigue sin dibujarse: invisibilidad de vanilla). */
    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;"),
            require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private RenderType miscelanea$fantasmaTipo(LivingEntityRenderer r, LivingEntity e, boolean cuerpoVisible, boolean translucido, boolean brilla) {
        RenderType normal = getRenderType(e, cuerpoVisible, translucido, brilla);
        if (normal == null || VistaPociones.alfa(e, miscelanea$pt) >= 1.0F) return normal;
        return RenderType.entityTranslucent(r.getTextureLocation(e));
    }

    /** Entidad que se está dibujando (la guarda la inyección de justo antes de renderToBuffer; hilo de render). */
    private static LivingEntity miscelanea$actual;
    private static float miscelanea$pt;

    /* Fantasma y camaleón: la opacidad (argumento 7 = a de renderToBuffer).
     * Con @ModifyArg y no @ModifyArgs: en Forge @ModifyArgs genera una clase sintética que el cargador no encuentra. */
    /* Fantasma: el tinte azulado de Miscelánea (argumentos 4..6 = r, g, b de renderToBuffer), cuando se le ve. */
    @ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"), index = 4, require = 0)
    private float miscelanea$fantasmaRojo(float v) {
        return miscelanea$actual != null && VistaPociones.tinteFantasma(miscelanea$actual) ? v * VistaPociones.TINTE_FANTASMA[0] : v;
    }

    @ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"), index = 5, require = 0)
    private float miscelanea$fantasmaVerde(float v) {
        return miscelanea$actual != null && VistaPociones.tinteFantasma(miscelanea$actual) ? v * VistaPociones.TINTE_FANTASMA[1] : v;
    }

    @ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"), index = 6, require = 0)
    private float miscelanea$fantasmaAzul(float v) {
        return miscelanea$actual != null && VistaPociones.tinteFantasma(miscelanea$actual) ? v * VistaPociones.TINTE_FANTASMA[2] : v;
    }

    @ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"), index = 7, require = 0)
    private float miscelanea$fantasmaAlfa(float v) {
        if (miscelanea$actual == null) return v;
        float a = VistaPociones.alfa(miscelanea$actual, miscelanea$pt);
        return a < 1.0F ? Math.min(a, v) : v;
    }

    /** Fantasma y camaleón poco visibles: sin capas (armadura, objetos en la mano, flechas, capa, élitros, collar...). */
    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"),
            require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void miscelanea$fantasmaCapas(RenderLayer capa, PoseStack ps, MultiBufferSource buf, int luz, Entity e, float limb, float limbAmount,
                                          float pt, float edad, float cabezaYaw, float cabezaPitch) {
        if (VistaPociones.alfa(e, pt) < VistaPociones.CON_CAPAS) return;
        capa.render(ps, buf, luz, e, limb, limbAmount, pt, edad, cabezaYaw, cabezaPitch);
    }
}
