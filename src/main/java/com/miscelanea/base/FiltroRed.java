package com.miscelanea.base;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * El filtro de los paquetes propios del mod que manda un cliente: los de todos los canales de Miscelánea (disparar,
 * el gancho, la ocarina, la tirolina del rifle, los poderes, los juegos de mesa...) pasan por aquí antes de atenderse.
 * Se envuelve cada manejador que puede llegar del cliente: {@code .consumerMainThread(FiltroRed.filtrar(X::handle))}.
 *
 * <p>Hoy lo usa la moderación: a un jugador congelado no se le atiende nada del mod (así no se mueve ni hace nada con
 * un arma, un poder o un aparato, mire lo que mire su cliente). No pasan por aquí el canal de la base
 * ({@link CanalPacket}: el móvil y el panel tienen sus propias reglas) ni el canal viejo del móvil (las llamadas).
 */
public final class FiltroRed {

    private FiltroRed() {}

    /**
     * A quién no se le atiende ningún paquete del mod que llegue de su cliente. Por defecto, a nadie. Quien lo cambie
     * encadena con el que hubiera: {@code FiltroRed.bloqueado = FiltroRed.bloqueado.or(...)}.
     */
    public static Predicate<ServerPlayer> bloqueado = j -> false;

    /** Envuelve un manejador: si el paquete viene de un jugador bloqueado, se tira sin atenderlo. */
    public static <M> BiConsumer<M, Supplier<NetworkEvent.Context>> filtrar(BiConsumer<M, Supplier<NetworkEvent.Context>> manejador) {
        return (mensaje, contexto) -> {
            ServerPlayer j = contexto.get().getSender();
            if (j != null && bloqueado.test(j)) return;
            manejador.accept(mensaje, contexto);
        };
    }
}
