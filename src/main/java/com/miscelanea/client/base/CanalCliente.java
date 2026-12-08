package com.miscelanea.client.base;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.CanalPacket;
import com.miscelanea.network.ModNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * El lado del cliente de los {@link com.miscelanea.base.Canal}es: pedir acciones al servidor y atender lo que manda.
 * Las pantallas nunca deciden nada: piden con {@link #accion} y dibujan lo que llega por {@link #alRecibir}.
 */
public final class CanalCliente {

    private CanalCliente() {}

    private static final Map<String, Consumer<FriendlyByteBuf>> MANEJADORES = new HashMap<>();

    /** Lo que hace el cliente cuando llega ese tipo de ese grupo de ese canal (en el hilo del juego). */
    public static void alRecibir(String canal, String grupo, String tipo, Consumer<FriendlyByteBuf> manejador) {
        MANEJADORES.put(canal + "/" + grupo + "/" + tipo, manejador);
    }

    /** Pide al servidor esa acción de ese grupo, con los datos que escriba {@code escribir} (puede ser null). */
    public static void accion(String canal, String grupo, String accion, Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        if (escribir != null) escribir.accept(buf);
        byte[] datos = new byte[buf.readableBytes()];
        buf.readBytes(datos);
        ModNetwork.CHANNEL.sendToServer(new CanalPacket.AlServidor(canal, grupo, accion, datos));
    }

    /** Llega un estado del servidor. */
    public static void recibir(CanalPacket.AlCliente m) {
        Consumer<FriendlyByteBuf> manejador = MANEJADORES.get(m.canal() + "/" + m.grupo() + "/" + m.tipo());
        if (manejador == null) return;
        try {
            manejador.accept(new FriendlyByteBuf(Unpooled.wrappedBuffer(m.datos())));
        } catch (RuntimeException e) {
            Miscelanea.LOGGER.warn("[{}] no se ha podido leer {}/{} del servidor: {}", m.canal(), m.grupo(), m.tipo(), e.toString());
        }
    }
}
