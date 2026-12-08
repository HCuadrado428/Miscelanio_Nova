package com.miscelanea.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Para el cajero del banco (ver {@code banco.Cajero}): guardar en disco a un jugador justo después de mover efectivo. */
@Mixin(PlayerList.class)
public interface ListaJugadoresInvoker {
    @Invoker("save")
    void miscelanea$guardar(ServerPlayer jugador);
}
