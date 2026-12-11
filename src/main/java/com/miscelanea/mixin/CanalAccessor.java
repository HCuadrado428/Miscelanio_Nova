package com.miscelanea.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** El canal de red de una conexión: si no se puede escribir en él, va atascado y no se le manda vídeo (ver Llamadas). */
@Mixin(Connection.class)
public interface CanalAccessor {

    @Accessor("channel")
    Channel miscelanea$canal();
}
