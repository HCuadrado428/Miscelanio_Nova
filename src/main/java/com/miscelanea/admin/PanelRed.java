package com.miscelanea.admin;

import com.miscelanea.base.Canal;
import com.miscelanea.base.CanalPacket;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * La red del panel de admins: el {@link Canal} «panel» de la base (aparte del móvil: para el panel no hace falta llevar
 * un móvil). Del cliente al servidor van acciones («en la sección X, haz Y con estos datos») y del servidor al cliente,
 * estados («de la sección X, toma esto»).
 *
 * <p>Lo que llega del cliente no es de fiar: antes de entregarlo, el canal comprueba que la acción exista, que el
 * jugador <b>pueda usar la sección</b> en ese momento ({@link Panel#puede}: es op, o su rango la da, y la sección está
 * activa), que no sea enorme y que no pase del tope de acciones por segundo. Cada sección valida después sus propios
 * datos. Lo que no pasa se ignora sin más; queda en el registro quién hace qué desde el panel (pedir listas no cuenta).
 */
public final class PanelRed {

    private PanelRed() {}

    public static final Canal CANAL = Canal.crear("panel");

    /** Lo máximo que mide el nombre de una sección, de una acción o de un id de rango. */
    public static final int MAX_NOMBRE = Canal.MAX_NOMBRE;

    static void registrar() {
        // el permiso se mira en el momento de cada acción (no al abrir el panel)
        CANAL.puede = Panel::puede;
        CANAL.apuntar = true;
        // a quien está bloqueado (un admin congelado) se le deja mirar: solo las acciones de pedir
        CANAL.bloqueadoPuedePedir = true;
    }

    /** Lo que hace el servidor cuando un jugador pide esa acción de esa sección. Se ejecuta en el hilo del servidor. */
    public static void alRecibir(String seccion, String accion, BiConsumer<ServerPlayer, FriendlyByteBuf> manejador) {
        CANAL.alRecibir(seccion, accion, manejador);
    }

    /**
     * A quién no se le atiende ninguna acción del panel que haga algo aunque pueda usarlo: sí las de pedir, que solo
     * leen (un admin congelado mira, pero no se escapa con «Ir a su lado» ni modera). Encadena con el que hubiera.
     */
    public static void bloquear(Predicate<ServerPlayer> quien) {
        CANAL.bloqueado = CANAL.bloqueado.or(quien);
    }

    /**
     * Entrega una acción a su sección si todo está en orden y el jugador puede usarla. Las pruebas lo llaman para hacer
     * lo que haría un cliente.
     *
     * @return si se ha entregado y la sección la ha atendido sin fallar
     */
    public static boolean despachar(ServerPlayer jugador, String seccion, String accion, FriendlyByteBuf datos) {
        return CANAL.despachar(jugador, seccion, accion, datos);
    }

    /** Manda al cliente de ese jugador algo de una sección. */
    public static void enviar(ServerPlayer jugador, String seccion, String tipo, Consumer<FriendlyByteBuf> escribir) {
        CANAL.enviar(jugador, seccion, tipo, escribir);
    }

    /** Por dónde sale lo que se manda a un cliente (solo se cambia en las pruebas, para ver qué se envía). */
    public static BiConsumer<ServerPlayer, CanalPacket.AlCliente> salida() {
        return CANAL.salida;
    }

    public static void salida(BiConsumer<ServerPlayer, CanalPacket.AlCliente> nueva) {
        CANAL.salida = nueva;
    }
}
