package com.miscelanea.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Para las cámaras de vigilancia (ver CamarasServidor): mandar o quitar un trozo de mundo a un jugador concreto. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    /** Empieza (cargar = true) o deja (estaba = true, cargar = false) de mandarle ese trozo al jugador. */
    @Invoker("updateChunkTracking")
    void miscelanea$seguir(ServerPlayer p, ChunkPos pos, MutableObject<ClientboundLevelChunkWithLightPacket> paquete, boolean estaba, boolean cargar);

    @Accessor("viewDistance")
    int miscelanea$vista();

    /** El seguimiento de cada entidad (cada valor implementa CamarasServidor.SeguimientoCamara por TrackedEntityMixin). */
    @Accessor("entityMap")
    Int2ObjectMap<?> miscelanea$entidades();
}
