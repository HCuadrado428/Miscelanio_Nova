package com.miscelanea.mixin;

import com.miscelanea.client.pociones.EspejismoCliente;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Espejismo (solo en el cliente): la puntuación de debajo del nombre (el marcador {@code belowName}) es la del imitado,
 * no la suya: si no, al ver «12 muertes» debajo de un nombre ajeno se sabría quién es. Al empezar a dibujar el nombre se
 * apunta de quién es (hilo de dibujo) y se cambia el nombre con el que se busca su puntuación.
 */
@Mixin(PlayerRenderer.class)
public abstract class EspejismoPuntuacionMixin {

    @Unique
    private static AbstractClientPlayer miscelanea$quien;

    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void miscelanea$apuntar(AbstractClientPlayer j, Component nombre, PoseStack pila, MultiBufferSource bufer, int luz, CallbackInfo ci) {
        miscelanea$quien = j;
    }

    @ModifyArg(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/scores/Scoreboard;getOrCreatePlayerScore(Ljava/lang/String;Lnet/minecraft/world/scores/Objective;)Lnet/minecraft/world/scores/Score;"),
            index = 0)
    private String miscelanea$puntuacion(String nombre) {
        AbstractClientPlayer j = miscelanea$quien;
        return j == null ? nombre : EspejismoCliente.nombrePuntuacion(j, nombre);
    }
}
