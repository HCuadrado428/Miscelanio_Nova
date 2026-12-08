package com.miscelanea.mixin;

import com.miscelanea.admin.Vanish;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.ListPlayersCommand;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;
import java.util.function.Function;

/** {@code /list} no cuenta ni nombra a los que están en vanish, salvo para quien puede verlos. */
@Mixin(ListPlayersCommand.class)
public abstract class ComandoListaMixin {

    /** La lista de conectados, justo al guardarla: de ahí salen la cuenta y los nombres. */
    @ModifyVariable(method = "format", at = @At("STORE"), ordinal = 0)
    private static List<ServerPlayer> miscelanea$sinVanishEnLaLista(List<ServerPlayer> jugadores, CommandSourceStack fuente,
                                                                     Function<ServerPlayer, Component> formato) {
        return Vanish.sinVanish(fuente, jugadores);
    }
}
