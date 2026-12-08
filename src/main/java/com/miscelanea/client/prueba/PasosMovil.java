package com.miscelanea.client.prueba;

import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Cajero;
import com.miscelanea.client.banco.CajeroScreen;
import com.miscelanea.client.banco.VistaBanco;
import com.miscelanea.client.banco.VistaBizumImporte;
import com.miscelanea.client.banco.VistaObjeto;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.MovilScreen;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.apps.VistaAjustes;
import com.miscelanea.client.movil.apps.VistaLinterna;
import com.miscelanea.client.movil.apps.VistaReloj;
import com.miscelanea.client.movil.chats.ChatsCliente;
import com.miscelanea.client.movil.chats.VistaAgenda;
import com.miscelanea.client.movil.chats.VistaChat;
import com.miscelanea.client.movil.chats.VistaChats;
import com.miscelanea.client.movil.chats.VistaContacto;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.apps.Reloj;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.Contacto;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.chats.Resumen;
import com.miscelanea.movil.linterna.Linterna;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static com.miscelanea.client.prueba.PruebaCI.comprobar;
import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos del móvil nuevo (capturas 100–139): inicio, agenda y ficha de un contacto, chats (entre dos y de grupo),
 * banco (con Bizum y enviar un objeto), cajero (con fichas), ajustes, reloj y linterna. La gente de la agenda son
 * jugadores de mentira del servidor integrado: uno conectado (con su móvil) y dos que salieron con él encima.
 */
final class PasosMovil {

    private PasosMovil() {}

    private static final String CONECTADO = "Dtuoncat", FUERA = "Elena", FUERA2 = "Wemmbu_Fan";
    private static final int COLOR = 0x3B5BC4;

    /** El chat entre dos y el grupo que se crean para las capturas. */
    private static volatile int privado = -1, grupo = -1;
    private static volatile BlockPos cajero;

    private static UUID id(String nombre) {
        return UUID.nameUUIDFromBytes(nombre.getBytes(StandardCharsets.UTF_8));
    }

    private static MovilScreen movil() {
        if (Minecraft.getInstance().screen instanceof MovilScreen m) return m;
        throw new IllegalStateException("el móvil no está abierto: " + Minecraft.getInstance().screen);
    }

    private static void abrir(Vista v) {
        movil().abrir(v);
    }

    /** Abre el móvil desde cero (sin nada encima del inicio) y pone esa vista. */
    private static void enMovil(Vista v) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof MovilScreen)) MovilCliente.abrir(COLOR);
        movil().inicio();
        if (v != null) abrir(v);
    }

    private static Contacto contacto(String nombre) {
        return ChatsCliente.agenda.stream().filter(c -> c.nombre().equals(nombre)).findFirst()
                .orElseGet(() -> new Contacto(id(nombre), nombre, nombre.equals(CONECTADO), true));
    }

    static void definir() {
        preparar();

        paso("100_movil_inicio", 30, () -> {
            Minecraft.getInstance().gui.getChat().clearMessages(false);
            enMovil(null);
            comprobar("el inicio no enseña las apps del servidor", MovilCliente.APPS_ACTIVAS.contains("chats") && MovilCliente.APPS_ACTIVAS.contains("banco"));
        });
        paso("101_movil_agenda", 30, () -> enMovil(new VistaAgenda(VistaAgenda.Modo.AGENDA, -1)));
        paso("102_movil_contacto", 30, () -> {
            comprobar("la agenda no tiene a " + CONECTADO + ": " + ChatsCliente.agenda, ChatsCliente.agenda.stream().anyMatch(c -> c.nombre().equals(CONECTADO)));
            comprobar("en la agenda sale quien no lleva móvil", ChatsCliente.agenda.stream().noneMatch(c -> c.nombre().equals("Sin_Movil")));
            abrir(new VistaContacto(contacto(CONECTADO)));
        });
        paso("103_movil_chats", 30, () -> enMovil(new VistaChats()));
        paso("104_movil_chat", 40, () -> {
            comprobar("no ha llegado el chat entre dos", privado >= 0 && ChatsCliente.CHATS.containsKey(privado));
            abrir(new VistaChat(privado));
        });
        paso("105_movil_grupo", 40, () -> {
            comprobar("no ha llegado el grupo", grupo >= 0 && ChatsCliente.CHATS.containsKey(grupo));
            enMovil(new VistaChats());
            abrir(new VistaChat(grupo));
        });
        // con el móvil guardado, llega un mensaje: el aviso de arriba
        sin("aviso_chat_cerrar", 5, () -> Minecraft.getInstance().setScreen(null));
        paso("106_movil_aviso_chat", 8, () -> enServidor(sp -> {
            Chat c = DatosChats.de(sp.server).chat(privado);
            Chats.escribir(sp.server, c, id(CONECTADO), CONECTADO, "¿Te vienes a la feria? Hay tómbola", null);
        }));
        paso("107_movil_banco", 40, () -> enMovil(new VistaBanco()));
        paso("108_movil_bizum", 30, () -> abrir(new VistaBizumImporte(contacto(CONECTADO))));
        paso("109_movil_objeto", 30, () -> enMovil(new VistaObjeto(contacto(CONECTADO))));
        paso("110_movil_ajustes", 30, () -> enMovil(new VistaAjustes()));
        paso("111_movil_reloj", 30, () -> enMovil(new VistaReloj()));
        sin("linterna_noche", 10, () -> {
            Minecraft.getInstance().setScreen(null);
            enServidor(sp -> {
                sp.serverLevel().setDayTime(18000L);
                Pasos.mirar(sp, 35.0F);
            });
        });
        paso("112_movil_linterna", 30, () -> {
            enMovil(new VistaLinterna());
            enServidor(sp -> Linterna.cambiar(sp, true));
        });
        paso("113_linterna_luz", 30, () -> {
            Minecraft.getInstance().setScreen(null);
            comprobar("la linterna no se ha encendido", VistaLinterna.encendida);
        });
        sin("linterna_fuera", 10, () -> enServidor(sp -> {
            Linterna.cambiar(sp, false);
            sp.serverLevel().setDayTime(6000L);
        }));
        // el cajero: en supervivencia (en creativo no deja), delante del bloque
        sin("cajero_poner", 10, () -> enServidor(sp -> {
            ServerLevel l = sp.serverLevel();
            BlockPos o = Pasos.origen(sp);
            BlockPos pos = o.offset(0, 0, -2);
            l.setBlockAndUpdate(pos, MovilRegistro.CAJERO.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
            cajero = pos;
            sp.setGameMode(GameType.SURVIVAL);
            sp.getInventory().setItem(1, new ItemStack(Items.EMERALD, 23));
            sp.getInventory().setItem(2, new ItemStack(Items.EMERALD_BLOCK, 4));
            Pasos.mirar(sp, 10.0F);
            Cajero.abrir(sp, pos);
        }));
        paso("114_cajero", 20, () -> comprobar("no se abre la pantalla del cajero", Minecraft.getInstance().screen instanceof CajeroScreen));
        sin("cajero_ingresar", 10, () -> {
            if (Minecraft.getInstance().screen instanceof CajeroScreen c) c.ingresar(30L);
        });
        paso("115_cajero_ingresado", 10, () -> {});
        sin("cajero_fichas", 10, () -> {
            if (Minecraft.getInstance().screen instanceof CajeroScreen c) c.comprarFichas(4);
        });
        paso("116_cajero_fichas", 10, () -> enServidor(sp -> comprobar("no se han comprado las fichas",
                sp.getInventory().countItem(com.miscelanea.registry.ModItems.FICHA.get()) == 4)));
        sin("cajero_fuera", 10, () -> {
            Minecraft.getInstance().setScreen(null);
            enServidor(sp -> {
                sp.setGameMode(GameType.CREATIVE);
                sp.serverLevel().setBlockAndUpdate(cajero, Blocks.AIR.defaultBlockState());
                sp.getInventory().clearContent();
                sp.getInventory().setItem(8, new ItemStack(MovilRegistro.MOVIL.get()));
            });
        });
    }

    /** El móvil en la mano, la gente de la agenda, dos chats con mensajes y unos cuantos movimientos en el banco. */
    private static void preparar() {
        sin("movil_preparar", 40, () -> enServidor(sp -> {
            ServerLevel l = sp.serverLevel();
            sp.getInventory().clearContent();
            ItemStack movil = new ItemStack(MovilRegistro.MOVIL.get());
            movil.getOrCreateTag().putInt("Color", COLOR);
            sp.getInventory().setItem(8, movil);
            sp.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 12));
            sp.getInventory().setItem(1, new ItemStack(Items.GOLDEN_APPLE, 3));
            sp.getInventory().setItem(4, new ItemStack(Items.COOKIE, 32));
            Agenda.revisar(sp);

            // uno conectado con su móvil, dos que salieron con él y uno sin móvil (no debe salir)
            ServerPlayer amigo = FakePlayerFactory.get(l, new GameProfile(id(CONECTADO), CONECTADO));
            amigo.getInventory().clearContent();
            amigo.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
            Agenda.revisar(amigo);
            DatosChats d = DatosChats.de(sp.server);
            d.recordar(id(FUERA), FUERA, true);
            d.recordar(id(FUERA2), FUERA2, true);
            d.recordar(id("Sin_Movil"), "Sin_Movil", false);

            // el chat entre dos, con unos mensajes de ida y vuelta
            Chat c = d.nuevoPrivado(sp.getUUID(), amigo.getUUID());
            String yo = Agenda.nombre(sp);
            Chats.escribir(sp.server, c, amigo.getUUID(), CONECTADO, "¡Ey! ¿Has visto el móvil nuevo?", null);
            Chats.escribir(sp.server, c, sp.getUUID(), yo, "Sí, ya tiene agenda, chats y banco", null);
            Chats.escribir(sp.server, c, amigo.getUUID(), CONECTADO, "Te paso lo de la pizza por Bizum, que el otro día pagaste tú las dos y no es plan", null);
            Chats.escribir(sp.server, c, sp.getUUID(), yo, "Vale, gracias", null);
            privado = c.id;

            // un grupo con gente que no está
            Chat g = d.nuevoGrupo("Los del server", sp.getUUID());
            d.meter(g, amigo.getUUID());
            d.meter(g, id(FUERA));
            d.meter(g, id(FUERA2));
            Chats.escribir(sp.server, g, id(FUERA), FUERA, "Esta noche quedada en la feria", null);
            Chats.escribir(sp.server, g, id(FUERA2), FUERA2, "Yo llevo las fichas", null);
            Chats.escribir(sp.server, g, amigo.getUUID(), CONECTADO, "Voy", null);
            Chats.escribir(sp.server, g, sp.getUUID(), yo, "¡Allí nos vemos!", null);
            grupo = g.id;
            d.cambiado();

            // el banco: un ajuste, un Bizum recibido y otro enviado
            Banco.mover(sp.server, sp.getUUID(), 1250, "Regalo de bienvenida");
            Banco.mover(sp.server, amigo.getUUID(), 500, "prueba");
            Banco.transferir(sp.server, amigo.getUUID(), sp.getUUID(), 48, "Pizza");
            Banco.transferir(sp.server, sp.getUUID(), id(FUERA), 15, "Entradas de la noria");

            // los ajustes y la alarma
            Ajustes.ponerFondo(sp, 2);
            Ajustes.ponerTono(sp, 3);
            Ajustes.ponerTonoContacto(sp, amigo.getUUID(), 5);
            Reloj.ponerAlarma(sp, 7 * 60 + 30);
            com.miscelanea.movil.Movil.sincronizar(sp);
        }));
    }
}
