package com.miscelanea.movil;

import com.miscelanea.Miscelanea;
import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Cajero;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.apps.Reloj;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.camaras.AppCamaras;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.fotos.Fotos;
import com.miscelanea.movil.llamadas.Llamadas;
import com.miscelanea.movil.mapa.Mapa;
import com.miscelanea.movil.minegram.Minegram;
import com.miscelanea.movil.red.Subidas;
import com.miscelanea.movil.voz.NotasVoz;
import com.miscelanea.movil.linterna.Linterna;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * El móvil (traído de Nova 3): una base con apps enchufables ({@link Apps}) y lo que se manda a cada jugador al
 * entrar. El objeto, su receta de tinte y sus sonidos están en {@link MovilRegistro}.
 *
 * <p>Del móvil de antes ya no queda nada en marcha: sus datos ({@code miscelanea_movil.dat} y la carpeta
 * {@code miscelanea_movil/}) se quedan en el disco y se traen una vez (ajustes, fotos y registro de llamadas).
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class Movil {

    private Movil() {}

    /** La "app" de la propia base, para lo que no es de ninguna app: qué apps hay activas y los datos guardados. */
    public static final String BASE = "base";

    /** Lo que cada app manda a un jugador al entrar, si no quiere que se manden sin más todos sus datos guardados. */
    private static final Map<String, Consumer<ServerPlayer>> AL_ENTRAR = new HashMap<>();

    /**
     * Una app con muchos datos (chats) dice aquí qué manda al entrar: un resumen, y el resto cuando se pida. Con null
     * vuelve a lo normal: se mandan sus datos guardados enteros.
     */
    public static void alEntrar(String app, Consumer<ServerPlayer> que) {
        if (que == null) AL_ENTRAR.remove(app);
        else AL_ENTRAR.put(app, que);
    }

    /**
     * Registra las apps que vienen con el móvil (tocar su clase basta: cada una se apunta en {@link Apps}). Hay que
     * llamarlo antes de construir la configuración, para que cada app tenga su interruptor.
     */
    public static void cargarApps() {
        List.of(Chats.APP, Agenda.APP, Banco.APP, Reloj.APP, Linterna.APP, Ajustes.APP, Fotos.CAMARA, Fotos.APP, Minegram.APP, Mapa.APP,
                AppCamaras.APP, Llamadas.APP, com.miscelanea.admin.reportes.Reportes.APP);
    }

    /** Las claves de la configuración del móvil nuevo (lo llama {@code ConfigServidor} al construir el archivo). */
    public static void definirClaves(ForgeConfigSpec.Builder b) {
        cargarApps();
        Apps.definirClaves(b);
        Linterna.definir(b);
        Chats.definir(b);
        Banco.definir(b);
        Cajero.definir(b);
        Subidas.definir(b);
        Fotos.definir(b);
        NotasVoz.definir(b);
        Minegram.definir(b);
        Mapa.definir(b);
        Llamadas.definir(b);
    }

    /** Lo que atiende cada app (lo llama {@link MovilRegistro#registrar}). */
    public static void registrar() {
        cargarApps();
        MovilRed.llevaMovil = Movil::tieneMovil;
        Reloj.registrar();
        Linterna.registrar();
        Ajustes.registrar();
        Agenda.registrar();
        Chats.registrar();
        Banco.registrar();
        Caras.registrar();
        Fotos.registrar();
        NotasVoz.registrar();
        Minegram.registrar();
        Mapa.registrar();
        Llamadas.registrar();
        PoseMovil.registrar();
        com.miscelanea.movil.marco.Marcos.registrar();
    }

    /** Si el jugador lleva un móvil encima: en el inventario o en la mano secundaria. */
    public static boolean tieneMovil(Player j) {
        for (ItemStack s : j.getInventory().items)
            if (MovilRegistro.esMovil(s)) return true;
        return MovilRegistro.esMovil(j.getOffhandItem());
    }

    @SubscribeEvent
    public static void entra(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) sincronizar(j);
    }

    /** Manda a ese jugador todo lo que su móvil necesita saber: qué apps hay activas y sus datos guardados. */
    public static void sincronizar(ServerPlayer j) {
        List<String> activas = Apps.todas().stream().map(AppMovil::id).filter(Apps::activa).toList();
        MovilRed.enviar(j, BASE, "apps", b -> b.writeCollection(activas, FriendlyByteBuf::writeUtf));
        for (String app : activas) {
            Consumer<ServerPlayer> suya = AL_ENTRAR.get(app);
            if (suya != null) suya.accept(j);
            else enviarDatos(j, app);
        }
    }

    /** Manda a ese jugador sus datos guardados de una app (después de cambiarlos, por ejemplo). */
    public static void enviarDatos(ServerPlayer j, String app) {
        DatosMovil datos = DatosMovil.de(j.server);
        MovilRed.enviar(j, BASE, "datos", b -> {
            b.writeUtf(app);
            b.writeNbt(datos.app(j.getUUID(), app));
        });
    }
}
