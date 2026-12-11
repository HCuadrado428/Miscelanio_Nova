package com.miscelanea.movil.red;

import com.miscelanea.base.Canal;
import com.miscelanea.movil.Apps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * La red del móvil (traída de Nova 3), encima del {@link Canal} {@code movil} de la base: del cliente llega una
 * <b>acción</b> («en la app X, haz Y con estos datos») y al cliente se le manda un <b>estado</b> («de la app X, toma
 * esto»). Antes de entregar una acción a su app se comprueba que la app exista y esté activa, que el jugador lleve un
 * móvil y no lo tenga retenido por un admin, que el paquete no sea enorme y que no pase del tope por segundo. Cada app
 * valida después sus propios datos. Un manejador que falla no tira al jugador: se ignora y se apunta en el registro.
 *
 * <p><b>Ganchos para otros sistemas</b> (los usan la moderación y las llamadas): {@link #bloqueado} (sin móvil por
 * castigo: no se le atiende nada), {@link #retenido} (las apps que funcionan solas no avisan ni se encienden) y
 * {@link #llevaMovil}. Quien los cambie encadena con lo que hubiera.
 */
public final class MovilRed {

    private MovilRed() {}

    /** El canal del móvil. Las pruebas cambian su {@code salida} para ver qué se manda. */
    public static final Canal CANAL = Canal.crear("movil");

    /** Lo máximo que puede ocupar lo que manda un cliente en una acción. */
    public static final int MAX_BYTES = Canal.MAX_BYTES;
    /** Lo máximo que mide el nombre de una app o de una acción. */
    public static final int MAX_NOMBRE = Canal.MAX_NOMBRE;

    /** Grupos del canal que no son apps pero son del móvil (y piden llevarlo encima). */
    private static final Set<String> GRUPOS_PROPIOS = Set.of("caras", "pose");

    /** Quién lleva un móvil encima. Lo rellena el registro del móvil; por defecto, nadie. */
    public static Predicate<ServerPlayer> llevaMovil = j -> false;

    /**
     * Si ese jugador tiene ahora el móvil retenido por un admin, solo la pregunta (sin avisarle de nada): lo miran las
     * apps que funcionan solas, sin que el jugador pida nada (la linterna, los avisos de mensajes nuevos), para no
     * encenderse ni avisar mientras dure. Por defecto, a nadie. Quien lo cambie debe encadenar con el que hubiera.
     */
    public static Predicate<ServerPlayer> retenido = j -> false;

    static {
        CANAL.puede = (j, grupo) -> (Apps.activa(grupo) || GRUPOS_PROPIOS.contains(grupo)) && llevaMovil.test(j);
    }

    /**
     * A quién no se le atiende ninguna acción del móvil aunque lo lleve (un admin se lo ha quitado como castigo). Quien
     * lo cambie debe encadenar con el que hubiera: {@code MovilRed.bloquear(j -> ...)}.
     */
    public static void bloquear(Predicate<ServerPlayer> tambien) {
        CANAL.bloqueado = CANAL.bloqueado.or(tambien);
    }

    /** Lo que hace el servidor cuando un jugador pide esa acción de esa app. Se ejecuta en el hilo del servidor. */
    public static void alRecibir(String app, String accion, BiConsumer<ServerPlayer, FriendlyByteBuf> manejador) {
        CANAL.alRecibir(app, accion, manejador);
    }

    /**
     * Entrega una acción a su app si todo está en orden (lo mismo que cuando llega de un cliente, menos el tope por
     * segundo). Las pruebas lo usan para hacer lo que haría un cliente.
     *
     * @return si se ha entregado y la app la ha atendido sin fallar
     */
    public static boolean despachar(ServerPlayer jugador, String app, String accion, FriendlyByteBuf datos) {
        return CANAL.despachar(jugador, app, accion, datos);
    }

    /** Manda al cliente de ese jugador algo de una app. */
    public static void enviar(ServerPlayer jugador, String app, String tipo, Consumer<FriendlyByteBuf> escribir) {
        CANAL.enviar(jugador, app, tipo, escribir);
    }
}
