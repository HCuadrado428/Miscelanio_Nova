package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.base.Canal;
import com.miscelanea.base.CanalPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/** Lo que comparten las pruebas del móvil nuevo y del banco: ver qué manda el servidor y cambiar la configuración un rato. */
public final class MovilDePrueba {

    private MovilDePrueba() {}

    /** Algo que el servidor ha mandado a un jugador por un canal. */
    public record Envio(UUID para, String app, String tipo, FriendlyByteBuf datos, int bytes) {
        public boolean es(ServerPlayer j, String queApp, String queTipo) {
            return para.equals(j.getUUID()) && app.equals(queApp) && tipo.equals(queTipo);
        }
    }

    /** Hace algo y devuelve todo lo que el servidor ha mandado por ese canal mientras tanto. */
    public static List<Envio> capturar(Canal canal, Runnable que) {
        List<Envio> enviado = new ArrayList<>();
        BiConsumer<ServerPlayer, CanalPacket.AlCliente> antes = canal.salida;
        canal.salida = (quien, m) -> enviado.add(new Envio(quien.getUUID(), m.grupo(), m.tipo(),
                new FriendlyByteBuf(Unpooled.wrappedBuffer(m.datos())), m.datos().length));
        try {
            que.run();
        } finally {
            canal.salida = antes;
        }
        return enviado;
    }

    /** Cambia una opción de la configuración mientras dura algo, y la deja como estaba. */
    public static void conOpcion(String clave, int valor, Runnable que) {
        int antes = ConfigServidor.entero(clave);
        comprobar(ConfigServidor.fijar(clave, valor), "la opción " + clave + " no existe o no admite " + valor);
        try {
            que.run();
        } finally {
            ConfigServidor.fijar(clave, antes);
        }
    }

    /** Lo mismo con un interruptor. */
    public static void conOpcion(String clave, boolean valor, Runnable que) {
        boolean antes = ConfigServidor.bool(clave);
        comprobar(ConfigServidor.fijar(clave, valor), "la opción " + clave + " no existe");
        try {
            que.run();
        } finally {
            ConfigServidor.fijar(clave, antes);
        }
    }
}
