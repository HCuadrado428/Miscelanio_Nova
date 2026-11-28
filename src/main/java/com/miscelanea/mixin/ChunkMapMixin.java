package com.miscelanea.mixin;

import com.miscelanea.camaras.CamarasServidor;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Cámaras de vigilancia, como los marcos de SecurityCraft: quien mira una cámara recibe los trozos de mundo de su zona (y
 * sus cambios de bloques) aunque esté lejos, y no se le quitan mientras la mire. Todo sale de CamarasServidor; si no hay
 * ninguna cámara mirándose, estos ganchos no hacen nada.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow
    @Final
    ServerLevel level;
    @Shadow
    int viewDistance;

    @Unique
    private SectionPos miscelanea$antes;

    /** Los que ven ese trozo por una cámara también cuentan: así les llega al cargarse y les llegan sus cambios de bloques. */
    @Inject(method = "getPlayers", at = @At("RETURN"), cancellable = true)
    private void miscelanea$mirones(ChunkPos pos, boolean soloBorde, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        if (soloBorde || !CamarasServidor.hay()) return;
        List<ServerPlayer> ya = cir.getReturnValue();
        List<ServerPlayer>[] mas = new List[1];
        CamarasServidor.mirones(level, pos, p -> {
            if (ya.contains(p)) return;
            if (mas[0] == null) mas[0] = new ArrayList<>(ya);
            mas[0].add(p);
        });
        if (mas[0] != null) cir.setReturnValue(mas[0]);
    }

    /** Al alejarse el jugador no se le quita un trozo que sigue viendo por una cámara. */
    @Inject(method = "updateChunkTracking", at = @At("HEAD"), cancellable = true)
    private void miscelanea$noSoltar(ServerPlayer p, ChunkPos pos, MutableObject<ClientboundLevelChunkWithLightPacket> paquete, boolean estaba, boolean cargar, CallbackInfo ci) {
        if (estaba && !cargar && CamarasServidor.hay() && CamarasServidor.cubre(p, level.dimension(), pos.x, pos.z)) ci.cancel();
    }

    @Inject(method = "move", at = @At("HEAD"))
    private void miscelanea$antesDeMoverse(ServerPlayer p, CallbackInfo ci) {
        miscelanea$antes = CamarasServidor.hay() ? p.getLastSectionPos() : null;
    }

    /** Los trozos de cámara que el jugador tenía a la vista y ya no, se le mandan otra vez (su juego los acaba de soltar). */
    @Inject(method = "move", at = @At("TAIL"))
    private void miscelanea$despuesDeMoverse(ServerPlayer p, CallbackInfo ci) {
        SectionPos antes = miscelanea$antes;
        miscelanea$antes = null;
        if (antes == null || !CamarasServidor.hay()) return;
        SectionPos ahora = p.getLastSectionPos();
        CamarasServidor.alMoverse(level, p, antes.x(), antes.z(), ahora.x(), ahora.z(), viewDistance);
    }
}
