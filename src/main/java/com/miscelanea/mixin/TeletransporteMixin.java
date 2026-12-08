package com.miscelanea.mixin;

import com.miscelanea.admin.eventos.carrera.Competicion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * Avisa a la búsqueda y la carrera cuando un jugador se teletransporta de verdad: todas las formas de
 * {@code teleportTo} de 1.20.1 (comandos, perlas, fruta coral, mods) y {@code teleportRelative}. El cambio de dimensión
 * por un portal lo avisa el evento de Forge ({@code Competiciones.AlJuego#dimension}). Así no hace falta adivinarlo por la distancia (que falla con lag o con élitros). Solo avisa:
 * no cambia nada del teletransporte.
 */
@Mixin(ServerPlayer.class)
public abstract class TeletransporteMixin {

    private void miscelanea$avisar() {
        Competicion.teletransportado((ServerPlayer) (Object) this, "teletransporte");
    }

    @Inject(method = "teleportTo(DDD)V", at = @At("HEAD"))
    private void miscelanea$teletransporte(double x, double y, double z, CallbackInfo ci) {
        miscelanea$avisar();
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", at = @At("HEAD"))
    private void miscelanea$teletransporteRelativo(ServerLevel l, double x, double y, double z, Set<RelativeMovement> rel, float giro, float inclinacion,
                                              CallbackInfoReturnable<Boolean> cir) {
        miscelanea$avisar();
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", at = @At("HEAD"))
    private void miscelanea$teletransporteAMundo(ServerLevel l, double x, double y, double z, float giro, float inclinacion, CallbackInfo ci) {
        miscelanea$avisar();
    }

    @Inject(method = "teleportRelative(DDD)V", at = @At("HEAD"))
    private void miscelanea$teletransporteDesplazado(double x, double y, double z, CallbackInfo ci) {
        miscelanea$avisar();
    }
}
