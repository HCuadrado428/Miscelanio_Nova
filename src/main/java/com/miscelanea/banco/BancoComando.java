package com.miscelanea.banco;

import com.miscelanea.Miscelanea;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;

/**
 * El comando de los operadores del banco de antes, ahora sobre el banco nuevo: {@code /miscelanea banco <jugador> ver},
 * {@code dar <cantidad>} y {@code quitar <cantidad>}. Dar y quitar son ajustes ({@link Banco#mover}): quedan en el
 * historial de la cuenta y en el registro con quién los hizo. Quitar más de lo que hay deja la cuenta a cero.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class BancoComando {

    private BancoComando() {}

    @SubscribeEvent
    public static void comando(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("miscelanea")
                .then(Commands.literal("banco").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("jugador", GameProfileArgument.gameProfile())
                                .then(Commands.literal("ver").executes(BancoComando::ver))
                                .then(Commands.literal("dar").then(Commands.argument("cantidad", IntegerArgumentType.integer(1))
                                        .executes(c -> cambiar(c, IntegerArgumentType.getInteger(c, "cantidad")))))
                                .then(Commands.literal("quitar").then(Commands.argument("cantidad", IntegerArgumentType.integer(1))
                                        .executes(c -> cambiar(c, -IntegerArgumentType.getInteger(c, "cantidad"))))))));
    }

    private static int ver(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Collection<GameProfile> l = GameProfileArgument.getGameProfiles(c, "jugador");
        for (GameProfile g : l) {
            long s = Banco.saldo(c.getSource().getServer(), g.getId());
            c.getSource().sendSuccess(() -> Component.translatable("banco.miscelanea.cmd.ver", g.getName(), s).withStyle(ChatFormatting.GREEN), false);
        }
        return l.size();
    }

    private static int cambiar(CommandContext<CommandSourceStack> c, int cambio) throws CommandSyntaxException {
        Collection<GameProfile> l = GameProfileArgument.getGameProfiles(c, "jugador");
        String quien = c.getSource().getTextName();
        int hechos = 0;
        for (GameProfile g : l) {
            long antes = Banco.saldo(c.getSource().getServer(), g.getId());
            long real = cambio < 0 ? -Math.min(antes, -(long) cambio) : cambio;
            if (real == 0 || !Banco.mover(c.getSource().getServer(), g.getId(), real, "/miscelanea banco", quien)) {
                c.getSource().sendFailure(Component.translatable("banco.miscelanea.cmd.no", g.getName()));
                continue;
            }
            long s = Banco.saldo(c.getSource().getServer(), g.getId());
            c.getSource().sendSuccess(() -> Component.translatable("banco.miscelanea.cmd.cambio", g.getName(), real, s).withStyle(ChatFormatting.GREEN), true);
            hechos++;
        }
        return hechos;
    }
}
