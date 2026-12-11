package com.miscelanea.mixin;

import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** La conexión de un jugador: para mirar si su canal va lleno antes de mandarle vídeo de una videollamada (ver Llamadas). */
@Mixin(ServerGamePacketListenerImpl.class)
public interface ConexionJuegoAccessor {

    @Accessor("connection")
    Connection miscelanea$conexion();
}
