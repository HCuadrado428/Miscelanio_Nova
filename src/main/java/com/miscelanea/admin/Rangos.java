package com.miscelanea.admin;

import com.mojang.authlib.GameProfile;
import com.miscelanea.base.Textos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Los rangos de Miscelánea y las dos secciones del panel que los manejan: «Rangos» (crearlos, cambiarlos y borrarlos) y
 * «Jugadores» (dárselos y quitárselos a los conectados). Desde «Rangos» se ve además quién tiene cada uno, esté
 * conectado o no, y se le puede quitar.
 *
 * <p><b>Las dos son solo de op</b>: un rango no puede darlas. Así nadie que no sea op puede repartir permisos ni
 * ampliarse los suyos, por mucho que su rango le abra otras secciones. Entre op no hay jerarquía: cualquiera puede todo.
 */
public final class Rangos {

    private Rangos() {}

    public static final Seccion SECCION = Secciones.registrar(new Seccion(Panel.RANGOS, 20, true));
    public static final Seccion JUGADORES = Secciones.registrar(new Seccion(Panel.JUGADORES, 10, true));

    /** Cuántos rangos puede haber como mucho. */
    public static final int MAX_RANGOS = 32;
    /** Lo máximo que miden el nombre y la etiqueta de un rango. */
    public static final int MAX_NOMBRE = 24, MAX_ETIQUETA = 16;
    /** Los colores que puede tener una etiqueta: los 16 del chat, del 0 (negro) al 15 (blanco). */
    public static final int COLORES = 16, COLOR_BASE = 15;
    /** Cuántos nombres se mandan de una vez al pedir quién tiene un rango. */
    public static final int MIEMBROS_POR_PAGINA = 50;

    /**
     * Deja un texto que viene de un cliente listo para guardarlo ({@link Textos#limpiar}): sin espacios ni nada que no
     * se vea alrededor, sin colores ni saltos de línea y con algo que se vea.
     *
     * @return el texto, o null si no vale
     */
    public static String limpiar(String texto, int maximo, boolean puedeEstarVacio) {
        String t = Textos.limpiar(texto, maximo, puedeEstarVacio);
        // vacío solo vale si de verdad no se escribió nada (o solo espacios normales): una etiqueta hecha de rellenos
        // invisibles («ㅤ», «⠀») no se da por «sin etiqueta», se rechaza
        if (t != null && t.isEmpty() && !texto.strip().isEmpty()) return null;
        return t;
    }

    /** Si esa letra pinta algo en pantalla ({@link Textos#seVe}). */
    public static boolean seVe(int letra) {
        return Textos.seVe(letra);
    }

    /** Si la condición no se cumple, la acción se da por mala: se ignora y queda apuntada en el registro. */
    public static void exigir(boolean condicion, String que) {
        Textos.exigir(condicion, que);
    }

    public static void registrar() {
        PanelRed.alRecibir(Panel.RANGOS, "crear", (j, b) -> {
            String nombre = b.readUtf(MAX_NOMBRE * 2);
            exigir(DatosAdmin.de(j.server).crear(nombre) != null, "no se puede crear ese rango");
            Panel.refrescar(j.server);
        });
        PanelRed.alRecibir(Panel.RANGOS, "editar", (j, b) -> {
            String id = b.readUtf(PanelRed.MAX_NOMBRE), nombre = b.readUtf(MAX_NOMBRE * 2), etiqueta = b.readUtf(MAX_ETIQUETA * 2);
            int color = b.readVarInt();
            int cuantas = b.readVarInt();
            exigir(cuantas >= 0 && cuantas <= 64, "demasiadas secciones");
            String[] secciones = new String[cuantas];
            for (int i = 0; i < cuantas; i++) secciones[i] = b.readUtf(PanelRed.MAX_NOMBRE);
            exigir(DatosAdmin.de(j.server).editar(id, nombre, etiqueta, color, List.of(secciones)), "ese cambio de rango no vale");
            Panel.refrescar(j.server);
        });
        PanelRed.alRecibir(Panel.RANGOS, "borrar", (j, b) -> {
            exigir(DatosAdmin.de(j.server).borrar(b.readUtf(PanelRed.MAX_NOMBRE)), "ese rango no existe");
            Panel.refrescar(j.server);
        });
        PanelRed.alRecibir(Panel.JUGADORES, "rango", (j, b) -> {
            UUID aQuien = b.readUUID();
            String id = b.readUtf(PanelRed.MAX_NOMBRE);
            DatosAdmin datos = DatosAdmin.de(j.server);
            exigir(datos.asignar(aQuien, id), "ese rango no existe");
            // se apunta su nombre: así sale en la lista de quién tiene el rango aunque no esté conectado
            ServerPlayer suyo = j.server.getPlayerList().getPlayer(aQuien);
            if (suyo != null) datos.recordar(aQuien, suyo.getGameProfile().getName());
            Panel.refrescar(j.server);
        });
        // quién tiene un rango, conectado o no: por páginas, y solo cuando el op lo pide
        PanelRed.alRecibir(Panel.RANGOS, "pedir_miembros", (j, b) -> {
            String id = b.readUtf(PanelRed.MAX_NOMBRE);
            int pagina = b.readVarInt();
            DatosAdmin datos = DatosAdmin.de(j.server);
            exigir(datos.rango(id) != null && pagina >= 0 && pagina <= 10000, "ese rango no existe");
            List<Miembro> todos = miembros(j.server, id);
            int desde = Math.min(todos.size(), pagina * MIEMBROS_POR_PAGINA), hasta = Math.min(todos.size(), desde + MIEMBROS_POR_PAGINA);
            PanelRed.enviar(j, Panel.RANGOS, "miembros", o -> {
                o.writeUtf(id);
                o.writeVarInt(pagina);
                o.writeVarInt(todos.size());
                o.writeCollection(todos.subList(desde, hasta), (oo, m) -> {
                    oo.writeUUID(m.id());
                    oo.writeUtf(m.nombre());
                    oo.writeBoolean(m.conectado());
                });
            });
        });
    }

    /** Alguien que tiene un rango: quién es, cómo se llama (o se llamaba la última vez) y si está conectado. */
    public record Miembro(UUID id, String nombre, boolean conectado) {}

    /** Quiénes tienen ese rango, conectados o no, por orden alfabético. */
    public static List<Miembro> miembros(MinecraftServer s, String rango) {
        DatosAdmin datos = DatosAdmin.de(s);
        List<Miembro> l = new ArrayList<>();
        for (UUID id : datos.miembros(rango)) {
            ServerPlayer j = s.getPlayerList().getPlayer(id);
            String nombre = j != null ? j.getGameProfile().getName() : datos.nombreDe(id);
            if (nombre == null && s.getProfileCache() != null)
                nombre = s.getProfileCache().get(id).map(GameProfile::getName).orElse(null);
            // de quien no se sabe el nombre (datos de antes de que se apuntaran) se enseña el principio de su id
            if (nombre == null || nombre.isEmpty()) nombre = id.toString().substring(0, 8);
            l.add(new Miembro(id, nombre, j != null));
        }
        l.sort(Comparator.comparing(Miembro::nombre, String.CASE_INSENSITIVE_ORDER));
        return l;
    }

    /** El rango de ese jugador, o null. */
    public static Rango de(ServerPlayer j) {
        return DatosAdmin.de(j.server).rangoDe(j.getUUID());
    }
}
