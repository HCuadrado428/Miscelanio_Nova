package com.miscelanea.pociones;

import com.miscelanea.Miscelanea;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;

/**
 * Comandos de las pociones, solo op (nivel 2). Brigadier junta la raíz {@code miscelanea} con la de los demás
 * subcomandos del mod.
 * <ul>
 *   <li>{@code /miscelanea pocion dar <objetivos> <poción> [segundos] [nivel]} y
 *       {@code /miscelanea pocion quitar <objetivos> [poción]}: dar o quitar estos efectos (también los de admin).
 *       Respeta los interruptores: una poción apagada no se da.</li>
 *   <li>{@code /miscelanea espejismo <jugador> <objetivo>} (el de siempre): el jugador pasa a verse como el objetivo (si
 *       no llevaba el efecto, se le pone 3 minutos).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class ComandoPociones {

    private ComandoPociones() {}

    private static final SuggestionProvider<CommandSourceStack> POCIONES = (c, b) ->
            SharedSuggestionProvider.suggest(Pociones.todas().stream().map(p -> p.id), b);

    @SubscribeEvent
    public static void registrar(RegisterCommandsEvent e) {
        registrar(e.getDispatcher());
    }

    static void registrar(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("miscelanea").then(Commands.literal("pocion").requires(s -> s.hasPermission(2))
                .then(Commands.literal("dar").then(Commands.argument("objetivos", EntityArgument.entities())
                        .then(Commands.argument("pocion", StringArgumentType.word()).suggests(POCIONES)
                                .executes(c -> dar(c, 0, 1))
                                .then(Commands.argument("segundos", IntegerArgumentType.integer(1, 86400))
                                        .executes(c -> dar(c, IntegerArgumentType.getInteger(c, "segundos"), 1))
                                        .then(Commands.argument("nivel", IntegerArgumentType.integer(1, Tamanos.MAX_PASOS))
                                                .executes(c -> dar(c, IntegerArgumentType.getInteger(c, "segundos"),
                                                        IntegerArgumentType.getInteger(c, "nivel"))))))))
                .then(Commands.literal("quitar").then(Commands.argument("objetivos", EntityArgument.entities())
                        .executes(c -> quitar(c, null))
                        .then(Commands.argument("pocion", StringArgumentType.word()).suggests(POCIONES)
                                .executes(c -> quitar(c, StringArgumentType.getString(c, "pocion"))))))));
        d.register(Commands.literal("miscelanea")
                .then(Commands.literal("espejismo").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("jugador", EntityArgument.player())
                                .then(Commands.argument("objetivo", EntityArgument.player())
                                        .executes(ComandoPociones::espejismo)))));
    }

    private static Pocion pocion(CommandContext<CommandSourceStack> c, String id) {
        Pocion p = Pociones.porId(id);
        if (p == null) c.getSource().sendFailure(Component.translatable("comando.miscelanea.pocion.no_existe", id));
        return p;
    }

    private static int dar(CommandContext<CommandSourceStack> c, int segundos, int nivel) throws CommandSyntaxException {
        Pocion p = pocion(c, StringArgumentType.getString(c, "pocion"));
        if (p == null) return 0;
        if (!p.activa()) {
            c.getSource().sendFailure(Component.translatable("comando.miscelanea.pocion.apagada", nombre(p)));
            return 0;
        }
        int tics = segundos > 0 ? segundos * 20 : p.corta();
        int hechos = 0;
        for (Entity e : EntityArgument.getEntities(c, "objetivos"))
            if (e instanceof LivingEntity v && v.addEffect(p.instancia(tics, nivel - 1), c.getSource().getEntity())) hechos++;
        int n = hechos;
        c.getSource().sendSuccess(() -> Component.translatable("comando.miscelanea.pocion.dada", nombre(p), n), true);
        return hechos;
    }

    private static int quitar(CommandContext<CommandSourceStack> c, String id) throws CommandSyntaxException {
        Pocion sola = null;
        if (id != null && (sola = pocion(c, id)) == null) return 0;
        Collection<? extends Entity> objetivos = EntityArgument.getEntities(c, "objetivos");
        int hechos = 0;
        for (Entity e : objetivos) {
            if (!(e instanceof LivingEntity v)) continue;
            boolean algo = false;
            for (Pocion p : Pociones.todas())
                if ((sola == null || sola == p) && v.removeEffect(p.efecto())) algo = true;
            if (algo) hechos++;
        }
        int n = hechos;
        c.getSource().sendSuccess(() -> Component.translatable("comando.miscelanea.pocion.quitada", n), true);
        return hechos;
    }

    private static int espejismo(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "jugador");
        ServerPlayer o = EntityArgument.getPlayer(c, "objetivo");
        if (p == o) {
            c.getSource().sendFailure(Component.translatable("miscelanea.pociones.cmd.mismo"));
            return 0;
        }
        if (!Pociones.ESPEJISMO.activa()) {
            c.getSource().sendFailure(Component.translatable("comando.miscelanea.pocion.apagada", nombre(Pociones.ESPEJISMO)));
            return 0;
        }
        Espejismos.fijar(p, o);
        if (!p.hasEffect(Pociones.ESPEJISMO.efecto())) p.addEffect(Pociones.ESPEJISMO.instancia(3600, 0));
        c.getSource().sendSuccess(() -> Component.translatable("miscelanea.pociones.cmd.espejismo", p.getDisplayName(), o.getDisplayName()), true);
        return 1;
    }

    private static Component nombre(Pocion p) {
        return Component.translatable(p.efecto().getDescriptionId());
    }
}
