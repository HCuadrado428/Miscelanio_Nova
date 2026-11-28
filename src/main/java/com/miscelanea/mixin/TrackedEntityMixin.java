package com.miscelanea.mixin;

import com.miscelanea.camaras.CamarasServidor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Cámaras de vigilancia: las entidades que están en la zona de una cámara se le mandan a quien la mira, aunque esté lejos
 * (si no, por la cámara se vería el mundo vacío). La clase es interna del juego, por eso va por su nombre.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedEntityMixin implements CamarasServidor.SeguimientoCamara {
    @Shadow
    @Final
    Entity entity;

    @Shadow
    public abstract void updatePlayer(ServerPlayer p);

    /** El "¿la ve este jugador?" del juego (el único booleano del método): también vale si la ve por una cámara. */
    @ModifyVariable(method = "updatePlayer", at = @At("STORE"), ordinal = 0)
    private boolean miscelanea$laVePorCamara(boolean laVe, ServerPlayer p) {
        return laVe || (CamarasServidor.hay() && CamarasServidor.veEntidad(p, entity) && entity.broadcastToPlayer(p));
    }

    @Override
    public void miscelanea$revisar(ServerPlayer p) {
        updatePlayer(p);
    }
}
