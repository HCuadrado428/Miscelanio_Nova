package com.miscelanea.base;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.network.ModNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Un canal de un sistema grande (el móvil, el panel de admins…), con el patrón de Nova 3: todo pasa por dos sentidos,
 * encima de {@link ModNetwork} ({@link CanalPacket}):
 * <ul>
 *   <li>del cliente al servidor, una <b>acción</b>: «en el grupo X (una app, una sección), haz Y con estos datos»;</li>
 *   <li>del servidor al cliente, un <b>estado</b>: «del grupo X, toma esto (tipo Y)».</li>
 * </ul>
 * Lo que llega del cliente no es de fiar: antes de entregarlo se comprueba que haya manejador, que el jugador
 * {@link #puede} usar ese grupo en ese momento y no esté {@link #bloqueado}, que no sea enorme y que no pase del tope de
 * acciones por segundo ({@link Base#ACCIONES_POR_SEGUNDO}). Cada manejador valida después sus propios datos (rangos,
 * tamaños, textos con {@link Textos#limpiar}). Un manejador que falla no tira al jugador: se ignora la acción y se apunta
 * en el registro, como mucho una vez por jugador y segundo.
 *
 * <p>Uso: {@code static final Canal MOVIL = Canal.crear("movil")}; {@code MOVIL.puede = (j, app) -> ...};
 * {@code MOVIL.alRecibir("banco", "bizum", (j, datos) -> ...)}; {@code MOVIL.enviar(j, "banco", "saldo", b -> ...)}. En el
 * cliente, {@code com.miscelanea.client.base.CanalCliente}.
 */
public final class Canal {

    /** Lo máximo que puede ocupar lo que manda un cliente en una acción (lo que cabe en un paquete de vanilla). */
    public static final int MAX_BYTES = 32000;
    /** Lo máximo que mide el nombre de un canal, de un grupo, de una acción o de un tipo. */
    public static final int MAX_NOMBRE = 32;

    private static final Map<String, Canal> CANALES = new LinkedHashMap<>();

    public final String id;
    private final Map<String, BiConsumer<ServerPlayer, FriendlyByteBuf>> manejadores = new HashMap<>();
    /** Acciones recibidas de cada jugador en este segundo, y a quién ya se le ha apuntado un fallo. Hilo del servidor. */
    private final Map<UUID, Integer> cuenta = new HashMap<>();
    private final Set<UUID> avisados = new HashSet<>();

    /** Si ese jugador puede usar ahora ese grupo (app activa y lleva el móvil; op o rango con esa sección...). Por defecto, nadie. */
    public BiPredicate<ServerPlayer, String> puede = (j, grupo) -> false;

    /**
     * A quién no se le atiende ninguna acción de este canal aunque pueda (un castigo de un admin, por ejemplo). Por
     * defecto, a nadie. Quien lo cambie encadena con el que hubiera: {@code canal.bloqueado = canal.bloqueado.or(...)}.
     */
    public Predicate<ServerPlayer> bloqueado = j -> false;

    /**
     * Si a quien está {@link #bloqueado} se le siguen atendiendo las acciones que solo piden (las que empiezan por
     * «pedir»): el panel lo usa para que un admin congelado pueda mirar, pero no hacer nada.
     */
    public boolean bloqueadoPuedePedir;

    /** Si se apunta en el registro quién hace qué (todas las acciones menos las que empiezan por «pedir»). */
    public boolean apuntar;

    /** Por dónde sale lo que se manda a un cliente. Solo se cambia en las pruebas, para ver qué se envía. */
    public BiConsumer<ServerPlayer, CanalPacket.AlCliente> salida =
            (j, m) -> ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> j), m);

    private Canal(String id) {
        this.id = id;
    }

    /** Crea el canal de un sistema. Cada id, una sola vez. */
    public static Canal crear(String id) {
        nombreValido(id);
        synchronized (CANALES) {
            if (CANALES.containsKey(id)) throw new IllegalStateException("el canal " + id + " ya existe");
            Canal c = new Canal(id);
            CANALES.put(id, c);
            return c;
        }
    }

    /** El canal con ese id, o null. */
    public static Canal de(String id) {
        synchronized (CANALES) {
            return CANALES.get(id);
        }
    }

    private static void nombreValido(String nombre) {
        if (nombre == null || nombre.isEmpty() || nombre.length() > MAX_NOMBRE || !nombre.matches("[a-z0-9_]+"))
            throw new IllegalArgumentException("nombre de canal, grupo, acción o tipo no válido: " + nombre);
    }

    /** Lo que hace el servidor cuando un jugador pide esa acción de ese grupo. Se ejecuta en el hilo del servidor. */
    public void alRecibir(String grupo, String accion, BiConsumer<ServerPlayer, FriendlyByteBuf> manejador) {
        nombreValido(grupo);
        nombreValido(accion);
        manejadores.put(grupo + "/" + accion, manejador);
    }

    /** Cuenta una acción más de ese jugador y dice si todavía está dentro del tope de este segundo. */
    public boolean dentroDelTope(UUID jugador) {
        int n = cuenta.merge(jugador, 1, Integer::sum);
        return n <= ConfigServidor.entero(Base.ACCIONES_POR_SEGUNDO);
    }

    /** Empieza un segundo nuevo en todos los canales: los topes vuelven a cero. */
    public static void nuevoSegundo() {
        synchronized (CANALES) {
            for (Canal c : CANALES.values()) {
                c.cuenta.clear();
                c.avisados.clear();
            }
        }
    }

    /** Al parar el servidor: nada de lo contado pasa al siguiente. */
    static void olvidarTodo() {
        nuevoSegundo();
    }

    /** Llega un paquete de acción (hilo del servidor). */
    static void recibir(ServerPlayer jugador, CanalPacket.AlServidor m) {
        if (jugador == null || m == null || !m.valido()) return;
        Canal c = de(m.canal());
        if (c == null || !c.dentroDelTope(jugador.getUUID())) return;
        c.despachar(jugador, m.grupo(), m.accion(), new FriendlyByteBuf(Unpooled.wrappedBuffer(m.datos())));
    }

    /**
     * Entrega una acción a su manejador si todo está en orden. Las pruebas lo llaman directamente para hacer lo que
     * haría un cliente.
     *
     * @return si se ha entregado y el manejador la ha atendido sin fallar
     */
    public boolean despachar(ServerPlayer jugador, String grupo, String accion, FriendlyByteBuf datos) {
        if (jugador == null || jugador.hasDisconnected() || datos.readableBytes() > MAX_BYTES) return false;
        BiConsumer<ServerPlayer, FriendlyByteBuf> manejador = manejadores.get(grupo + "/" + accion);
        if (manejador == null) return false;
        // aquí está el permiso, en el momento de la acción (no cuando se abrió la pantalla)
        if (!puede.test(jugador, grupo)) return false;
        if (bloqueado.test(jugador) && !(bloqueadoPuedePedir && accion.startsWith("pedir"))) return false;
        try {
            manejador.accept(jugador, datos);
            if (apuntar && !accion.startsWith("pedir"))
                Miscelanea.LOGGER.info("[{}] {} ha usado {}/{}", id, jugador.getGameProfile().getName(), grupo, accion);
            return true;
        } catch (RuntimeException e) {
            // como mucho un aviso por jugador y segundo: un cliente trucado no puede llenar el registro
            if (avisados.add(jugador.getUUID()))
                Miscelanea.LOGGER.warn("[{}] {} ha mandado una acción {}/{} que no se ha podido atender: {}", id,
                        jugador.getGameProfile().getName(), grupo, accion, e.toString());
            return false;
        }
    }

    /** Manda al cliente de ese jugador algo de un grupo de este canal. */
    public void enviar(ServerPlayer jugador, String grupo, String tipo, Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        if (escribir != null) escribir.accept(buf);
        byte[] datos = new byte[buf.readableBytes()];
        buf.readBytes(datos);
        salida.accept(jugador, new CanalPacket.AlCliente(id, grupo, tipo, datos));
    }
}
